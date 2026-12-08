package net.minecraft.util;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import org.apache.logging.log4j.Logger;

public class Util {
   /**
    * Whether the game runs on Android. Launchers such as Zalith/Pojav run a regular OpenJDK
    * and set os.version to something like "Android-17"; on Android the SDL window rarely
    * reports itself as active, so desktop focus checks must not be trusted.
    */
   // Called many times per frame; cache once instead of allocating a lowercased String each time.
   private static final boolean IS_ANDROID = System.getProperty("os.version", "")
      .toLowerCase(java.util.Locale.ROOT)
      .contains("android");

   public static boolean isAndroid() {
      return IS_ANDROID;
   }

   public static Util.EnumOS getOSType() {
      String toLowerCase = System.getProperty("os.name").toLowerCase();
      return toLowerCase.contains("win")
         ? Util.EnumOS.WINDOWS
         : (
            toLowerCase.contains("mac")
               ? Util.EnumOS.OSX
               : (
                  toLowerCase.contains("solaris")
                     ? Util.EnumOS.SOLARIS
                     : (
                        toLowerCase.contains("sunos")
                           ? Util.EnumOS.SOLARIS
                           : (toLowerCase.contains("linux") ? Util.EnumOS.LINUX : (toLowerCase.contains("unix") ? Util.EnumOS.LINUX : Util.EnumOS.UNKNOWN))
                     )
               )
         );
   }

   public static <V> V runTask(FutureTask<V> task, Logger logger) {
      try {
         task.run();
         return (V)task.get();
      } catch (ExecutionException e) {
         logger.fatal("Error executing task", e);
         if (e.getCause() instanceof OutOfMemoryError) {
            OutOfMemoryError cause = (OutOfMemoryError)e.getCause();
            throw cause;
         }
      } catch (InterruptedException e) {
         logger.fatal("Error executing task", e);
      }

      return null;
   }

   public enum EnumOS {
      LINUX,
      SOLARIS,
      WINDOWS,
      OSX,
      UNKNOWN;
   }
}
