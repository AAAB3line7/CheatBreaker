package net.minecraft.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.util.MathHelper;

public class ScaledResolution {
   public int scaledWidth;
   public int scaledHeight;
   public int scaleFactor;
   public double scaledWidthD;
   public double scaledHeightD;
   // Several HUD mods ask for a ScaledResolution every frame; the result only
   // changes when the window, GUI scale or unicode flag changes.
   private static ScaledResolution cached;
   private static int cachedWidth = -1;
   private static int cachedHeight = -1;
   private static int cachedGuiScale = -1;
   private static boolean cachedUnicode;

   public static ScaledResolution get(Minecraft mc) {
      if (cached == null
         || cachedWidth != mc.displayWidth
         || cachedHeight != mc.displayHeight
         || cachedGuiScale != mc.gameSettings.guiScale
         || cachedUnicode != mc.isUnicode()) {
         cached = new ScaledResolution(mc);
         cachedWidth = mc.displayWidth;
         cachedHeight = mc.displayHeight;
         cachedGuiScale = mc.gameSettings.guiScale;
         cachedUnicode = mc.isUnicode();
      }

      return cached;
   }

   public ScaledResolution(Minecraft mc) {
      this.scaledWidth = mc.displayWidth;
      this.scaledHeight = mc.displayHeight;
      this.scaleFactor = 1;
      boolean isUnicode = mc.isUnicode();
      int guiScale = mc.gameSettings.guiScale;
      if (guiScale == 0) {
         guiScale = 1000;
      }

      while (this.scaleFactor < guiScale && this.scaledWidth / (this.scaleFactor + 1) >= 320 && this.scaledHeight / (this.scaleFactor + 1) >= 240) {
         this.scaleFactor++;
      }

      if (isUnicode && this.scaleFactor % 2 != 0 && this.scaleFactor != 1) {
         this.scaleFactor--;
      }

      this.scaledWidthD = (double)this.scaledWidth / this.scaleFactor;
      this.scaledHeightD = (double)this.scaledHeight / this.scaleFactor;
      this.scaledWidth = MathHelper.ceiling_double_int(this.scaledWidthD);
      this.scaledHeight = MathHelper.ceiling_double_int(this.scaledHeightD);
   }

   public int getScaledWidth() {
      return this.scaledWidth;
   }

   public int getScaledHeight() {
      return this.scaledHeight;
   }

   public double getScaledWidth_double() {
      return this.scaledWidthD;
   }

   public double getScaledHeight_double() {
      return this.scaledHeightD;
   }

   public int getScaleFactor() {
      return this.scaleFactor;
   }
}
