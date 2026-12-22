package com.fluffyaddons.features.playerdisplay;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Reads health, mana, defense and vitality from Hypixel's action bar. Ported from Odin (odtheking), BSD-3-Clause. */
public final class ActionBar {
   private static final Pattern HEALTH = Pattern.compile("([\\d|,]+)/([\\d|,]+)[\\uE010❤]");
   private static final Pattern MANA = Pattern.compile("([\\d|,]+)/([\\d|,]+)[\\uE003✎]");
   private static final Pattern OVERFLOW = Pattern.compile("([\\d|,]+)[\\uE017ʬ]");
   private static final Pattern DEFENSE = Pattern.compile("([\\d|,]+)(?:§.)?[\\uE008❈]( Defense)?");
   private static final Pattern VITALITY = Pattern.compile("([\\d.,]+)/([\\d.,]+)(?:§.)?[\\uE028♨]");

   public static int health;
   public static int maxHealth;
   public static int mana;
   public static int maxMana;
   public static int overflowMana;
   public static int defense;
   public static int speed;
   public static int effectiveHealth;
   public static int vitality;
   public static int maxVitality;
   public static boolean vitalityShown;

   private ActionBar() {
   }

   private static int num(String s, int fallback) {
      try {
         return (int)Double.parseDouble(s.replace(",", ""));
      } catch (NumberFormatException e) {
         return fallback;
      }
   }

   public static void tick() {
      LocalPlayer p = Minecraft.getInstance().player;
      if (p == null) {
         health = 0;
         speed = 0;
         return;
      }
      health = p.getMaxHealth() <= 0.0F ? 0 : (int)(maxHealth * p.getHealth() / p.getMaxHealth());
      AttributeInstance a = p.getAttribute(Attributes.MOVEMENT_SPEED);
      speed = a == null ? 0 : (int)Math.floor(a.getBaseValue() * 1000.0);
   }

   public static void parse(String message) {
      Matcher m = HEALTH.matcher(message);
      if (m.find()) {
         maxHealth = num(m.group(2), maxHealth);
      }
      m = MANA.matcher(message);
      if (m.find()) {
         mana = num(m.group(1), mana);
         maxMana = num(m.group(2), maxMana);
      }
      m = OVERFLOW.matcher(message);
      if (m.find()) {
         overflowMana = num(m.group(1), overflowMana);
      }
      m = DEFENSE.matcher(message);
      if (m.find()) {
         defense = num(m.group(1), defense);
      }
      m = VITALITY.matcher(message);
      vitalityShown = m.find();
      if (vitalityShown) {
         vitality = num(m.group(1), vitality);
         maxVitality = num(m.group(2), maxVitality);
      }
      effectiveHealth = (int)(health * (1.0 + defense / 100.0));
   }
}
