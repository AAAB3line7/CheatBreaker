package com.cheatbreaker.client.ui.component;

import com.cheatbreaker.client.CheatBreaker;
import com.cheatbreaker.client.animation.ColorAnimation;
import com.cheatbreaker.client.util.TextUtils;

public class TextLabel extends UIElement {
   public boolean flag = false;
   public int intValue;
   public String text;
   public ColorAnimation colorAnimation;

   private String cachedWrapSource;
   private String[] cachedWrapLines;

   @Override
   public void render(float f, float f2, boolean flag) {
      if (this.flag) {
         // Wrapping is O(text) and the label rarely changes; cache the split
         // lines instead of re-wrapping every frame.
         if (this.cachedWrapLines == null || this.text == null || !this.text.equals(this.cachedWrapSource)) {
            this.cachedWrapSource = this.text;
            this.cachedWrapLines = TextUtils.wrapSequence(this.text).setMaxWidth(50).setHyphenate(false).wrapToString().split("\n");
         }

         String[] split = this.cachedWrapLines;
         int n = -3;
         float fontSize = CheatBreaker.getInstance().getFontManager().playRegular14.getFont().getSize();
         int color = this.colorAnimation.getColor(this.containsPoint(f, f2) && flag).getRGB();

         for (String str : split) {
            CheatBreaker.getInstance()
               .getFontManager()
               .playRegular14
               .drawStringWithOutline(str, this.x, this.y - fontSize / 2.0F + n * fontSize / 2.0F, color);
            n++;
         }
      } else {
         double d = this.x;
         double d2 = this.y;
         CheatBreaker.getInstance()
            .getFontManager()
            .playRegular18
            .drawStringWithOutline(this.text, d, d2, this.colorAnimation.getColor(this.containsPoint(f, f2) && flag).getRGB());
      }
   }

   public TextLabel(String str) {
      this.text = str;
      this.colorAnimation = new ColorAnimation(-1879048193, -806424850);
   }

   public TextLabel(String str, int n) {
      this(str);
      this.flag = true;
      this.intValue = n;
   }
}
