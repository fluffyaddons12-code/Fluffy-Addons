# Fluffy-Addons - Music Display helper.
# Reads what's playing from Windows' media controls (the same info as the volume / media flyout),
# so it works with Spotify, browsers (YouTube, SoundCloud...), Apple Music, Windows Media Player, etc.
# Prints one JSON line about every half second. Exits on its own when Minecraft closes.
param([int]$ParentPid = 0)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false)
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
$null = [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime]
$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
   $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'
})[0]

function Await($op, [Type]$type) {
   $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op))
   if (-not $t.Wait(3000)) { return $null }
   return $t.Result
}

function Emit([string]$line) {
   [Console]::Out.WriteLine($line)
   [Console]::Out.Flush()
}

$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])
$lastKey = $null
$tick = 0
$artOk = $false

while ($true) {
   if ($ParentPid -gt 0 -and -not (Get-Process -Id $ParentPid -ErrorAction SilentlyContinue)) { exit }
   try {
      $session = $null
      foreach ($s in $mgr.GetSessions()) {
         if ($s.GetPlaybackInfo().PlaybackStatus -eq 'Playing') { $session = $s; break }
      }
      if ($session -eq $null) { $session = $mgr.GetCurrentSession() }
      if ($session -eq $null) {
         Emit '{"ok":false}'
      } else {
         $p = Await ($session.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
         $tl = $session.GetTimelineProperties()
         $pb = $session.GetPlaybackInfo()
         $key = "$($session.SourceAppUserModelId)|$($p.Title)|$($p.Artist)|$($p.AlbumTitle)"
         if ($key -ne $lastKey) { $lastKey = $key; $tick = 0; $artOk = $false } else { $tick++ }
         $o = [ordered]@{
            ok      = $true
            app     = [string]$session.SourceAppUserModelId
            title   = [string]$p.Title
            artist  = [string]$p.Artist
            album   = [string]$p.AlbumTitle
            playing = ($pb.PlaybackStatus -eq 'Playing')
            pos     = [long]$tl.Position.TotalMilliseconds
            dur     = [long]($tl.EndTime - $tl.StartTime).TotalMilliseconds
            upd     = [long]$tl.LastUpdatedTime.ToUnixTimeMilliseconds()
            now     = [long][DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
         }
         # Cover art: sent on a track change, again 2s later (some apps set it late), and retried until it works.
         if ($p.Thumbnail -ne $null -and ($tick -eq 0 -or $tick -eq 4 -or (-not $artOk -and $tick -lt 20))) {
            try {
               $st = Await ($p.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
               if ($st -ne $null) {
                  $ns = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($st)
                  $ms = New-Object System.IO.MemoryStream
                  $ns.CopyTo($ms)
                  $ns.Dispose()
                  if ($ms.Length -gt 0) { $o.art = [Convert]::ToBase64String($ms.ToArray()); $artOk = $true }
               }
            } catch { [Console]::Error.WriteLine("art: " + $_.ToString()) }
         }
         Emit ($o | ConvertTo-Json -Compress)
      }
   } catch {
      [Console]::Error.WriteLine($_.ToString())
   }
   Start-Sleep -Milliseconds 500
}
