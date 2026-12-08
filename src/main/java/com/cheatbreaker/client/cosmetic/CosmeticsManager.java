package com.cheatbreaker.client.cosmetic;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;

public class CosmeticsManager {
   public List<Cosmetic> cosmeticList = new ArrayList<>();
   public List<Cosmetic> cosmeticList2 = new ArrayList<>();
   public List<Cosmetic> cosmeticList3 = new ArrayList<>();
   public LocalCosmetics localCosmetics;

   public CosmeticsManager() {
      this.localCosmetics = new LocalCosmetics(
         new File(Minecraft.getMinecraft().mcDataDir, "config/cheatbreaker-local-cosmetics.properties")
      );

      for (Cosmetic cosmetic : this.localCosmetics.getCosmetics()) {
         switch (cosmetic.getCosmeticType()) {
            case CAPE:
               this.cosmeticList.add(cosmetic);
               break;
            case WINGS:
               this.cosmeticList2.add(cosmetic);
               break;
            case HAT:
               this.cosmeticList3.add(cosmetic);
         }
      }
   }

   public LocalCosmetics getLocalCosmetics() {
      return this.localCosmetics;
   }

   public void saveLocalCosmetics() {
      if (this.localCosmetics != null) {
         this.localCosmetics.save();
      }
   }

   public Cosmetic findCosmetic(List<Cosmetic> list, UUID uuid) {
      // The launcher supplies the session UUID without dashes, while GameProfile.getId()
      // renders it with dashes. Normalize both sides so locally equipped cosmetics are found
      // when AbstractClientPlayer is created on joining a world.
      String id = uuid.toString().replace("-", "");
      return list.stream()
         .filter(cosmetic -> cosmetic.isEquipped() && cosmetic.getPlayerId().replace("-", "").equals(id))
         .findFirst()
         .orElse(null);
   }

   public List<Cosmetic> getCosmeticList2() {
      return this.cosmeticList2;
   }

   public void handleString(String str) {
      String id = str == null ? "" : str.replace("-", "");
      this.cosmeticList.removeIf(cosmetic -> !cosmetic.local && cosmetic.getPlayerId().replace("-", "").equals(id));
      this.cosmeticList2.removeIf(cosmetic -> !cosmetic.local && cosmetic.getPlayerId().replace("-", "").equals(id));
      this.cosmeticList3.removeIf(cosmetic -> !cosmetic.local && cosmetic.getPlayerId().replace("-", "").equals(id));
   }

   public Cosmetic findCosmetic(UUID uuid) {
      return this.findCosmetic(this.cosmeticList3, uuid);
   }

   public Cosmetic findCosmetic2(UUID uuid) {
      return this.findCosmetic(this.cosmeticList2, uuid);
   }

   public Cosmetic findCosmetic3(UUID uuid) {
      return this.findCosmetic(this.cosmeticList, uuid);
   }

   public List<Cosmetic> getList() {
      String replace = Minecraft.getMinecraft().getSession().getPlayerID().replace("-", "");
      return Stream.concat(Stream.concat(this.cosmeticList2.stream(), this.cosmeticList.stream()), this.cosmeticList3.stream())
         .filter(cosmetic -> cosmetic.getPlayerId().replace("-", "").equals(replace))
         .collect(Collectors.toList());
   }

   /** Cheap O(1) check for the cosmetics screen; getList() streams and allocates every call. */
   public boolean hasCosmetics() {
      return !this.cosmeticList.isEmpty() || !this.cosmeticList2.isEmpty() || !this.cosmeticList3.isEmpty();
   }

   public List<Cosmetic> getCosmeticList3() {
      return this.cosmeticList3;
   }

   public List<Cosmetic> getCosmeticList() {
      return this.cosmeticList;
   }
}
