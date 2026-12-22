# Fluffy-Addons - Music Display audio helper (Auto sync).
# Listens to what the PC is playing (WASAPI loopback of the default output device; nothing is recorded or saved)
# and prints, every half second, how loud four parts of the voice range are in 20 ms steps:
#   {"t":<epoch ms of the first step>,"v":[centre,side, centre,side, ... (8 numbers per step, dB * 10)]}
# Exits on its own when Minecraft closes or another speaker / headset becomes the default (it is then started again).
param([int]$ParentPid = 0)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false)

Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;

namespace FluffyAudio {
   [ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")] class MMDeviceEnumeratorCom {}

   [ComImport, Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
   interface IMMDeviceEnumerator {
      int EnumAudioEndpoints(int dataFlow, int mask, out IntPtr devices);
      int GetDefaultAudioEndpoint(int dataFlow, int role, out IMMDevice device);
   }

   [ComImport, Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
   interface IMMDevice {
      int Activate(ref Guid iid, int clsCtx, IntPtr activationParams, [MarshalAs(UnmanagedType.IUnknown)] out object iface);
      int OpenPropertyStore(int access, out IntPtr store);
      int GetId([MarshalAs(UnmanagedType.LPWStr)] out string id);
   }

   [ComImport, Guid("1CB9AD4C-DBFA-4c32-B178-C2F568A703B2"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
   interface IAudioClient {
      int Initialize(int shareMode, int streamFlags, long bufferDuration, long periodicity, IntPtr format, IntPtr sessionGuid);
      int GetBufferSize(out uint frames);
      int GetStreamLatency(out long latency);
      int GetCurrentPadding(out uint padding);
      int IsFormatSupported(int shareMode, IntPtr format, out IntPtr closest);
      int GetMixFormat(out IntPtr format);
      int GetDevicePeriod(out long def, out long min);
      int Start();
      int Stop();
      int Reset();
      int SetEventHandle(IntPtr h);
      int GetService(ref Guid iid, [MarshalAs(UnmanagedType.IUnknown)] out object service);
   }

   [ComImport, Guid("C8ADBD64-E71E-48a0-A4DE-185C395CD317"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
   interface IAudioCaptureClient {
      int GetBuffer(out IntPtr data, out uint frames, out uint flags, out ulong devicePos, out ulong qpcPos);
      int ReleaseBuffer(uint frames);
      int GetNextPacketSize(out uint frames);
   }

   public class Capture {
      const int BANDS = 4;
      static readonly double[] Centre = { 400, 800, 1600, 3000 };
      IMMDeviceEnumerator en;
      string deviceId;
      IAudioClient client;
      IAudioCaptureClient cap;
      int rate;
      int channels;
      bool isFloat;
      int bits;
      // One band-pass filter per band for the centre (left + right) and the sides (left - right).
      double[] b0 = new double[BANDS], a1 = new double[BANDS], a2 = new double[BANDS];
      double[] z1 = new double[BANDS * 2], z2 = new double[BANDS * 2], sum = new double[BANDS * 2];
      int count;
      int binFrames;
      float[] buf = new float[0];
      System.Collections.Generic.List<int> steps = new System.Collections.Generic.List<int>();
      // When the first step in the list was heard (epoch ms), or below 0 when the next packet decides it.
      double firstAt = -1;

      static double Now() { return (DateTime.UtcNow - new DateTime(1970, 1, 1)).TotalMilliseconds; }

      static string DefaultId(IMMDeviceEnumerator en, out IMMDevice dev) {
         Marshal.ThrowExceptionForHR(en.GetDefaultAudioEndpoint(0, 0, out dev));
         string id;
         Marshal.ThrowExceptionForHR(dev.GetId(out id));
         return id;
      }

      public Capture() {
         en = (IMMDeviceEnumerator)new MMDeviceEnumeratorCom();
         IMMDevice dev;
         deviceId = DefaultId(en, out dev);
         Guid iidClient = typeof(IAudioClient).GUID;
         object o;
         Marshal.ThrowExceptionForHR(dev.Activate(ref iidClient, 23, IntPtr.Zero, out o));
         client = (IAudioClient)o;
         IntPtr fmt;
         Marshal.ThrowExceptionForHR(client.GetMixFormat(out fmt));
         ushort tag = (ushort)Marshal.ReadInt16(fmt, 0);
         channels = Marshal.ReadInt16(fmt, 2);
         rate = Marshal.ReadInt32(fmt, 4);
         bits = Marshal.ReadInt16(fmt, 14);
         isFloat = tag == 3 || (tag == 0xFFFE && bits == 32);
         // AUDCLNT_STREAMFLAGS_LOOPBACK, 1 s buffer.
         Marshal.ThrowExceptionForHR(client.Initialize(0, 0x20000, 10000000, 0, fmt, IntPtr.Zero));
         Guid iidCap = typeof(IAudioCaptureClient).GUID;
         Marshal.ThrowExceptionForHR(client.GetService(ref iidCap, out o));
         cap = (IAudioCaptureClient)o;
         Setup(rate);
         Marshal.ThrowExceptionForHR(client.Start());
      }

      void Setup(int r) {
         rate = r;
         for (int b = 0; b < BANDS; b++) {
            double w = 2 * Math.PI * Centre[b] / rate, alpha = Math.Sin(w) / (2 * 1.4), a0 = 1 + alpha;
            b0[b] = alpha / a0;
            a1[b] = -2 * Math.Cos(w) / a0;
            a2[b] = (1 - alpha) / a0;
         }
         binFrames = rate / 50;
      }

      /** True when another speaker or headset has become the one Windows plays on. */
      public bool DeviceChanged() {
         IMMDevice dev;
         string id = DefaultId(en, out dev);
         Marshal.ReleaseComObject(dev);
         return id != deviceId;
      }

      void Push(double l, double r) {
         double mid = (l + r) * 0.5, side = (l - r) * 0.5;
         for (int k = 0; k < BANDS * 2; k++) {
            int b = k >> 1;
            double x = ((k & 1) == 0 ? mid : side) + 1e-15;
            double y = b0[b] * x + z1[k];
            z1[k] = z2[k] - a1[b] * y;
            z2[k] = -b0[b] * x - a2[b] * y;
            sum[k] += y * y;
         }
         if (++count >= binFrames) {
            for (int k = 0; k < BANDS * 2; k++) {
               steps.Add((int)Math.Round(100 * Math.Log10(sum[k] / count + 1e-10)));
               sum[k] = 0;
            }
            count = 0;
         }
      }

      void Read(IntPtr data, int frames) {
         int n = frames * channels;
         if (buf.Length < n) buf = new float[n];
         if (isFloat) {
            Marshal.Copy(data, buf, 0, n);
         } else {
            for (int i = 0; i < n; i++) {
               buf[i] = bits == 16 ? Marshal.ReadInt16(data, i * 2) / 32768f : bits == 32 ? Marshal.ReadInt32(data, i * 4) / 2147483648f : 0f;
            }
         }
      }

      public void Poll() {
         uint next;
         Marshal.ThrowExceptionForHR(cap.GetNextPacketSize(out next));
         while (next > 0) {
            IntPtr data; uint frames, flags; ulong dp, qp;
            Marshal.ThrowExceptionForHR(cap.GetBuffer(out data, out frames, out flags, out dp, out qp));
            // Windows says exactly when each packet was heard (in 100 ns units of its precise clock).
            double at = Now();
            double ago = System.Diagnostics.Stopwatch.GetTimestamp() * 1000.0 / System.Diagnostics.Stopwatch.Frequency - qp / 10000.0;
            at -= (flags & 4) == 0 && qp != 0 && ago > -500 && ago < 2000 ? ago : frames * 1000.0 / rate;
            Place(at);
            if ((flags & 2) != 0) {
               for (uint f = 0; f < frames; f++) Push(0, 0);
            } else {
               Read(data, (int)frames);
               for (int f = 0; f < frames; f++) {
                  float l = buf[f * channels];
                  Push(l, channels > 1 ? buf[f * channels + 1] : l);
               }
            }
            cap.ReleaseBuffer(frames);
            Marshal.ThrowExceptionForHR(cap.GetNextPacketSize(out next));
         }
      }

      /** Lines the steps up with the clock. Nothing arrives while the PC is silent, so short gaps are filled in. */
      void Place(double at) {
         if (firstAt >= 0) {
            double gap = at - (firstAt + steps.Count / (BANDS * 2) * 20.0 + count * 1000.0 / rate);
            if (gap > 30 && gap < 1500) {
               for (int f = (int)(gap * rate / 1000); f > 0; f--) Push(0, 0);
            } else if (gap >= 1500) {
               steps.Clear();
               firstAt = -1;
            }
         }
         if (firstAt < 0) firstAt = at - count * 1000.0 / rate;
      }

      /** Hands over the finished steps; the next packet sets the clock again, so small errors can't add up. */
      public string Take() {
         if (steps.Count == 0) return null;
         var sb = new System.Text.StringBuilder();
         sb.Append("{\"t\":").Append((long)Math.Round(firstAt)).Append(",\"v\":[");
         for (int i = 0; i < steps.Count; i++) {
            if (i > 0) sb.Append(',');
            sb.Append(steps[i]);
         }
         sb.Append("]}");
         steps.Clear();
         firstAt = -1;
         return sb.ToString();
      }
   }
}
'@

$cap = New-Object FluffyAudio.Capture
$sw = [Diagnostics.Stopwatch]::StartNew()
$lastOut = 0
$lastCheck = 0
while ($true) {
   $cap.Poll()
   $ms = $sw.ElapsedMilliseconds
   if ($ms - $lastOut -ge 500) {
      $lastOut = $ms
      $line = $cap.Take()
      if ($line) {
         [Console]::Out.WriteLine($line)
         [Console]::Out.Flush()
      }
   }
   if ($ms - $lastCheck -ge 2000) {
      $lastCheck = $ms
      if ($cap.DeviceChanged()) { exit }
      if ($ParentPid -gt 0 -and -not (Get-Process -Id $ParentPid -ErrorAction SilentlyContinue)) { exit }
   }
   Start-Sleep -Milliseconds 10
}
