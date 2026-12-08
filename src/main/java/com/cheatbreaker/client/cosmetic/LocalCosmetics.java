package com.cheatbreaker.client.cosmetic;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.JarURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import net.minecraft.client.Minecraft;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Cosmetics that ship with the client and can be equipped without the CheatBreaker
 * backend (the server is not reachable in offline mode). The selection is stored in
 * config/cheatbreaker-local-cosmetics.properties, one entry per cosmetic type.
 */
public class LocalCosmetics {
   private static final Logger logger = LogManager.getLogger("Local Cosmetics");
   private static final String ASSET_ROOT = "assets/minecraft/";

   private final File configFile;
   private final List<Cosmetic> cosmetics = new ArrayList<>();

   public LocalCosmetics(File configFile) {
      this.configFile = configFile;
      Properties selected = new Properties();
      if (configFile.isFile()) {
         try (InputStream input = Files.newInputStream(configFile.toPath())) {
            selected.load(input);
         } catch (IOException e) {
            logger.warn("Could not load local cosmetics", e);
         }
      }

      String playerId = Minecraft.getMinecraft().getSession().getPlayerID();
      String capes = "client/cosmetics/capes";
      String wings = "client/cosmetics/wings";
      String hats = "client/cosmetics/hats";
      Map<String, List<String>> found = new HashMap<>();
      found.put(capes, new ArrayList<>());
      found.put(wings, new ArrayList<>());
      found.put(hats, new ArrayList<>());
      scanResources(found);

      this.addAll(CosmeticType.CAPE, capes, 1.0F, selected, playerId, found.get(capes));
      this.addAll(CosmeticType.WINGS, wings, 0.125F, selected, playerId, found.get(wings));
      this.addAll(CosmeticType.HAT, hats, 1.0F, selected, playerId, found.get(hats));
      logger.info("Loaded {} local cosmetics", this.cosmetics.size());
   }

   private void addAll(CosmeticType type, String directory, float scale, Properties selected, String playerId, List<String> paths) {
      String equippedPath = selected.getProperty(type.name());
      for (String path : paths) {
         String name = path.substring(directory.length() + 1, path.length() - 4).replace('/', '_');
         Cosmetic cosmetic = new Cosmetic(playerId, name, type, scale, path.equals(equippedPath), path);
         cosmetic.local = true;
         this.cosmetics.add(cosmetic);
      }
   }

   /**
    * Scans the cosmetic jars once instead of once per type: previously every directory
    * opened the same jar and iterated all of its entries, which was the slowest part of
    * the "Cosmetics" startup phase.
    */
   private static void scanResources(Map<String, List<String>> found) {
      String root = ASSET_ROOT + "client/cosmetics";
      try {
         Enumeration<URL> urls = LocalCosmetics.class.getClassLoader().getResources(root);
         Map<String, JarFile> jars = new HashMap<>();
         while (urls.hasMoreElements()) {
            URL url = urls.nextElement();
            if (!"jar".equals(url.getProtocol())) {
               continue;
            }

            String urlKey = url.toExternalForm();
            JarFile jar = jars.get(urlKey);
            if (jar == null) {
               jar = ((JarURLConnection) url.openConnection()).getJarFile();
               jars.put(urlKey, jar);
            }

            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
               JarEntry entry = entries.nextElement();
               String entryName = entry.getName();
               if (entry.isDirectory()
                  || !entryName.startsWith(root + "/")
                  || !entryName.endsWith(".png")
                  || entryName.endsWith("_thumbnail.png")
                  || entryName.contains("/thumbnail/")) {
                  continue;
               }

               String relative = entryName.substring(ASSET_ROOT.length());
               for (Map.Entry<String, List<String>> target : found.entrySet()) {
                  if (relative.startsWith(target.getKey() + "/")) {
                     target.getValue().add(relative);
                  }
               }
            }
         }
      } catch (IOException e) {
         logger.warn("Could not list local cosmetics", e);
      }

      for (List<String> paths : found.values()) {
         Collections.sort(paths);
      }
   }

   public List<Cosmetic> getCosmetics() {
      return Collections.unmodifiableList(this.cosmetics);
   }

   public void save() {
      Properties saved = new Properties();
      for (Cosmetic cosmetic : this.cosmetics) {
         if (cosmetic.isEquipped()) {
            saved.setProperty(cosmetic.getCosmeticType().name(), cosmetic.getTexture().getResourcePath());
         }
      }

      try {
         File parent = this.configFile.getAbsoluteFile().getParentFile();
         if (parent != null) {
            parent.mkdirs();
         }

         File tmp = new File(this.configFile.getPath() + ".tmp");
         try (OutputStream output = Files.newOutputStream(tmp.toPath())) {
            saved.store(output, "Local cosmetic selection");
         }

         Files.move(tmp.toPath(), this.configFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
      } catch (IOException e) {
         logger.warn("Could not save local cosmetics", e);
      }
   }
}
