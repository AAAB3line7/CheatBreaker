package net.minecraft.client.renderer;

import java.nio.Buffer;
import java.nio.FloatBuffer;
import net.minecraft.util.Vec3;
import org.lwjgl.opengl.GL11;

public class RenderHelper {
   public static FloatBuffer colorBuffer = GLAllocation.createDirectFloatBuffer(16);
   public static Vec3 LIGHT0_POS = new Vec3(0.2F, 1.0, -0.7F).normalize();
   public static Vec3 LIGHT1_POS = new Vec3(-0.2F, 1.0, 0.7F).normalize();

   public static void disableStandardItemLighting() {
      GlStateManager.disableLighting();
      GlStateManager.disableLight(0);
      GlStateManager.disableLight(1);
      GlStateManager.disableColorMaterial();
   }

   // The light parameters are transformed by the modelview at glLight time.
   // Re-upload them only when the matrix changed in a way that matters for a
   // directional light (rotation/scale), never while a display list is being
   // compiled (the commands would be baked into the list).
   private static long lightModelviewToken = Long.MIN_VALUE;
   private static boolean lightingScope;
   private static boolean lightingScopeSet;
   private static long lightingScopeToken;

   /**
    * Starts a scope in which the light parameters are uploaded at most once.
    * Used around the block entity render loop, where the matrix only differs by
    * translations (which do not affect a directional light), so every repeated
    * upload would set exactly the same state.
    */
   public static void beginLightingScope() {
      lightingScope = true;
      lightingScopeSet = false;
   }

   public static void endLightingScope() {
      lightingScope = false;
      lightModelviewToken = Long.MIN_VALUE;
   }

   public static void enableStandardItemLighting() {
      GlStateManager.enableLighting();
      GlStateManager.enableLight(0);
      GlStateManager.enableLight(1);
      GlStateManager.enableColorMaterial();
      GlStateManager.colorMaterial(1032, 5634);
      GlStateManager.shadeModel(7424);
      if (!GlStateManager.creatingDisplayList) {
         if (lightingScope) {
            // The token is restored exactly by popMatrix, so balanced model
            // transforms do not force a re-upload; anything unbalanced does.
            if (lightingScopeSet && lightingScopeToken == GlStateManager.modelviewToken) {
               return;
            }

            lightingScopeSet = true;
            lightingScopeToken = GlStateManager.modelviewToken;
         } else if (lightModelviewToken == GlStateManager.modelviewToken) {
            return;
         }
      }

      lightModelviewToken = GlStateManager.modelviewToken;
      float f = 0.4F;
      float f2 = 0.6F;
      float f3 = 0.0F;
      GL11.glLight(16384, 4611, setColorBuffer(LIGHT0_POS.xCoord, LIGHT0_POS.yCoord, LIGHT0_POS.zCoord, 0.0));
      GL11.glLight(16384, 4609, setColorBuffer(f2, f2, f2, 1.0F));
      GL11.glLight(16384, 4608, setColorBuffer(0.0F, 0.0F, 0.0F, 1.0F));
      GL11.glLight(16384, 4610, setColorBuffer(f3, f3, f3, 1.0F));
      GL11.glLight(16385, 4611, setColorBuffer(LIGHT1_POS.xCoord, LIGHT1_POS.yCoord, LIGHT1_POS.zCoord, 0.0));
      GL11.glLight(16385, 4609, setColorBuffer(f2, f2, f2, 1.0F));
      GL11.glLight(16385, 4608, setColorBuffer(0.0F, 0.0F, 0.0F, 1.0F));
      GL11.glLight(16385, 4610, setColorBuffer(f3, f3, f3, 1.0F));
      GL11.glLightModel(2899, setColorBuffer(f, f, f, 1.0F));
   }

   public static FloatBuffer setColorBuffer(double d, double d2, double d3, double d4) {
      return setColorBuffer((float)d, (float)d2, (float)d3, (float)d4);
   }

   public static FloatBuffer setColorBuffer(float f, float f2, float f3, float f4) {
      ((Buffer)colorBuffer).clear();
      colorBuffer.put(f).put(f2).put(f3).put(f4);
      ((Buffer)colorBuffer).flip();
      return colorBuffer;
   }

   public static void enableGUIStandardItemLighting() {
      GlStateManager.pushMatrix();
      GlStateManager.rotate(-30.0F, 0.0F, 1.0F, 0.0F);
      GlStateManager.rotate(165.0F, 1.0F, 0.0F, 0.0F);
      enableStandardItemLighting();
      GlStateManager.popMatrix();
   }
}
