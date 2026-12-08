package net.minecraft.util;

import com.sun.jna.Library;
import com.sun.jna.Native;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;

public class MouseHelper {
   /**
    * libc calls used to temporarily mute the native "Grab: true/false" line that Zalith
    * prints from Mouse.setGrabbed. JNA is already on the classpath (OSHI uses it).
    */
   public interface LibC extends Library {
      int dup(int fd);

      int dup2(int oldfd, int newfd);

      int close(int fd);

      int open(String pathname, int flags);
   }

   private static LibC libc;
   private static boolean libcResolved;

   public int deltaX;
   public int deltaY;

   private static LibC getLibC() {
      if (!libcResolved) {
         libcResolved = true;
         for (String name : new String[]{"c", "libc.so", "libc.so.6"}) {
            try {
               libc = Native.load(name, LibC.class);
               if (libc != null) {
                  break;
               }
            } catch (Throwable ignored) {
            }
         }
      }
      return libc;
   }

   /** Run a cursor grab/ungrab with native stdout/stderr muted for a few milliseconds. */
   private static void setGrabbedQuietly(boolean grabbed) {
      LibC c = getLibC();
      int out = -1;
      int err = -1;
      int devnull = -1;
      if (c != null) {
         try {
            out = c.dup(1);
            err = c.dup(2);
            devnull = c.open("/dev/null", 1);
            if (devnull >= 0) {
               c.dup2(devnull, 1);
               c.dup2(devnull, 2);
            }
         } catch (Throwable ignored) {
         }
      }

      try {
         if (grabbed && !Mouse.isGrabbed()) {
            Mouse.setGrabbed(true);
         } else if (!grabbed && Mouse.isGrabbed()) {
            Mouse.setCursorPosition(Display.getWidth() / 2, Display.getHeight() / 2);
            Mouse.setGrabbed(false);
         }
         if (c != null) {
            try {
               Thread.sleep(5L);
            } catch (InterruptedException ignored) {
            }
         }
      } finally {
         if (c != null) {
            try {
               if (out >= 0) {
                  c.dup2(out, 1);
                  c.close(out);
               }
               if (err >= 0) {
                  c.dup2(err, 2);
                  c.close(err);
               }
               if (devnull >= 0) {
                  c.close(devnull);
               }
            } catch (Throwable ignored) {
            }
         }
      }
   }

   public void grabMouseCursor() {
      setGrabbedQuietly(true);
      this.deltaX = 0;
      this.deltaY = 0;
   }

   public void ungrabMouseCursor() {
      setGrabbedQuietly(false);
   }

   public void mouseXYChange() {
      this.deltaX = Mouse.getDX();
      this.deltaY = Mouse.getDY();
   }
}
