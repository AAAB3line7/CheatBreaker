package net.minecraft.client.renderer;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.client.renderer.vertex.VertexFormatElement;
import net.minecraft.client.renderer.vertex.VertexFormatElement.EnumUsage;
import net.optifine.Config;
import net.optifine.reflect.Reflector;
import net.optifine.shaders.SVertexBuilder;
import org.lwjgl.opengl.GL11;

public class WorldVertexBufferUploader {
   // Per-VertexFormat, precomputed element data. Formats are almost always
   // constant instances (DefaultVertexFormats), so this removes the list lookups,
   // enum switches and virtual calls from every immediate-mode draw.
   private static final class ElementPlan {
      int elementCount;
      int nextOffset;
      int[] usage;        // EnumUsage ordinal
      int[] glType;       // GL type constant
      int[] count;        // element count
      int[] index;        // UV index
      int[] offset;       // byte offset in the vertex
      int[] clientState;  // GL client state to enable, 0 if none
   }

   private final Map<VertexFormat, ElementPlan> plans = new IdentityHashMap<>();

   private static final int ST_POSITION = 0;
   private static final int ST_UV = 1;
   private static final int ST_COLOR = 2;
   private static final int ST_NORMAL = 3;
   private static final int ST_OTHER = 4;

   private ElementPlan getPlan(VertexFormat format) {
      ElementPlan plan = this.plans.get(format);
      List elements = format.getElements();
      int size = elements.size();
      int nextOffset = format.getNextOffset();
      if (plan != null && plan.elementCount == size && plan.nextOffset == nextOffset) {
         return plan;
      }

      plan = new ElementPlan();
      plan.elementCount = size;
      plan.nextOffset = nextOffset;
      plan.usage = new int[size];
      plan.glType = new int[size];
      plan.count = new int[size];
      plan.index = new int[size];
      plan.offset = new int[size];
      plan.clientState = new int[size];

      for (int i = 0; i < size; i++) {
         VertexFormatElement element = (VertexFormatElement)elements.get(i);
         int usage;
         switch (element.getUsage()) {
            case POSITION:
               usage = ST_POSITION;
               break;
            case UV:
               usage = ST_UV;
               break;
            case COLOR:
               usage = ST_COLOR;
               break;
            case NORMAL:
               usage = ST_NORMAL;
               break;
            default:
               usage = ST_OTHER;
         }

         plan.usage[i] = usage;
         plan.glType[i] = element.getType().getGlConstant();
         plan.count[i] = element.getElementCount();
         plan.index[i] = element.getIndex();
         plan.offset[i] = format.getOffset(i);
         switch (usage) {
            case ST_POSITION:
               plan.clientState[i] = 32884;
               break;
            case ST_UV:
               plan.clientState[i] = 32888;
               break;
            case ST_COLOR:
               plan.clientState[i] = 32886;
               break;
            case ST_NORMAL:
               plan.clientState[i] = 32885;
               break;
            default:
               plan.clientState[i] = 0;
         }
      }

      this.plans.put(format, plan);
      return plan;
   }

   public void draw(WorldRenderer worldRenderer) {
      if (worldRenderer.getVertexCount() > 0) {
         if (worldRenderer.getDrawMode() == 7 && Config.isQuadsToTriangles()) {
            worldRenderer.quadsToTriangles();
         }

         VertexFormat vertexFormat = worldRenderer.getVertexFormat();
         ByteBuffer byteBuffer = worldRenderer.getByteBuffer();
         boolean exists = Reflector.ForgeVertexFormatElementEnumUseage_preDraw.exists();
         boolean exists2 = Reflector.ForgeVertexFormatElementEnumUseage_postDraw.exists();

         if (exists || exists2) {
            this.drawWithReflector(worldRenderer, vertexFormat, byteBuffer, exists, exists2);
         } else {
            ElementPlan plan = this.getPlan(vertexFormat);
            int nextOffset = plan.nextOffset;
            int size = plan.elementCount;

            for (int i = 0; i < size; i++) {
               ((Buffer)byteBuffer).position(plan.offset[i]);
               switch (plan.usage[i]) {
                  case ST_POSITION:
                     GL11.glVertexPointer(plan.count[i], plan.glType[i], nextOffset, byteBuffer);
                     GL11.glEnableClientState(32884);
                     break;
                  case ST_UV:
                     OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit + plan.index[i]);
                     GL11.glTexCoordPointer(plan.count[i], plan.glType[i], nextOffset, byteBuffer);
                     GL11.glEnableClientState(32888);
                     OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
                     break;
                  case ST_COLOR:
                     GL11.glColorPointer(plan.count[i], plan.glType[i], nextOffset, byteBuffer);
                     GL11.glEnableClientState(32886);
                     break;
                  case ST_NORMAL:
                     GL11.glNormalPointer(plan.glType[i], nextOffset, byteBuffer);
                     GL11.glEnableClientState(32885);
               }
            }
         }

         if (worldRenderer.isMultiTexture()) {
            worldRenderer.drawMultiTexture();
         } else if (Config.isShaders()) {
            SVertexBuilder.drawArrays(worldRenderer.getDrawMode(), 0, worldRenderer.getVertexCount(), worldRenderer);
         } else {
            GL11.glDrawArrays(worldRenderer.getDrawMode(), 0, worldRenderer.getVertexCount());
         }

         if (exists || exists2) {
            this.postDrawWithReflector(worldRenderer, vertexFormat, byteBuffer, exists2);
         } else {
            ElementPlan plan = this.plans.get(vertexFormat);
            for (int i = 0; i < plan.elementCount; i++) {
               switch (plan.usage[i]) {
                  case ST_POSITION:
                     GL11.glDisableClientState(32884);
                     break;
                  case ST_UV:
                     OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit + plan.index[i]);
                     GL11.glDisableClientState(32888);
                     OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
                     break;
                  case ST_COLOR:
                     GL11.glDisableClientState(32886);
                     GlStateManager.resetColor();
                     break;
                  case ST_NORMAL:
                     GL11.glDisableClientState(32885);
               }
            }
         }
      }

      worldRenderer.reset();
   }

   // Forge hook path (unchanged logic, kept for modded environments).
   private void drawWithReflector(WorldRenderer worldRenderer, VertexFormat vertexFormat, ByteBuffer byteBuffer, boolean pre, boolean post) {
      List elements = vertexFormat.getElements();
      int nextOffset = vertexFormat.getNextOffset();
      for (int i = 0; i < elements.size(); i++) {
         VertexFormatElement vertexFormatElement = (VertexFormatElement)elements.get(i);
         EnumUsage usage = vertexFormatElement.getUsage();
         if (pre) {
            Reflector.callVoid(usage, Reflector.ForgeVertexFormatElementEnumUseage_preDraw, vertexFormat, i, nextOffset, byteBuffer);
         } else {
            int glConstant = vertexFormatElement.getType().getGlConstant();
            int index = vertexFormatElement.getIndex();
            ((Buffer)byteBuffer).position(vertexFormat.getOffset(i));
            switch (usage) {
               case POSITION:
                  GL11.glVertexPointer(vertexFormatElement.getElementCount(), glConstant, nextOffset, byteBuffer);
                  GL11.glEnableClientState(32884);
                  break;
               case UV:
                  OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit + index);
                  GL11.glTexCoordPointer(vertexFormatElement.getElementCount(), glConstant, nextOffset, byteBuffer);
                  GL11.glEnableClientState(32888);
                  OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
                  break;
               case COLOR:
                  GL11.glColorPointer(vertexFormatElement.getElementCount(), glConstant, nextOffset, byteBuffer);
                  GL11.glEnableClientState(32886);
                  break;
               case NORMAL:
                  GL11.glNormalPointer(glConstant, nextOffset, byteBuffer);
                  GL11.glEnableClientState(32885);
            }
         }
      }
   }

   private void postDrawWithReflector(WorldRenderer worldRenderer, VertexFormat vertexFormat, ByteBuffer byteBuffer, boolean post) {
      List elements = vertexFormat.getElements();
      int nextOffset = vertexFormat.getNextOffset();
      for (int i = 0; i < elements.size(); i++) {
         VertexFormatElement vertexFormatElement = (VertexFormatElement)elements.get(i);
         EnumUsage usage = vertexFormatElement.getUsage();
         if (post) {
            Reflector.callVoid(usage, Reflector.ForgeVertexFormatElementEnumUseage_postDraw, vertexFormat, i, nextOffset, byteBuffer);
         } else {
            int index = vertexFormatElement.getIndex();
            switch (usage) {
               case POSITION:
                  GL11.glDisableClientState(32884);
                  break;
               case UV:
                  OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit + index);
                  GL11.glDisableClientState(32888);
                  OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
                  break;
               case COLOR:
                  GL11.glDisableClientState(32886);
                  GlStateManager.resetColor();
                  break;
               case NORMAL:
                  GL11.glDisableClientState(32885);
            }
         }
      }
   }
}
