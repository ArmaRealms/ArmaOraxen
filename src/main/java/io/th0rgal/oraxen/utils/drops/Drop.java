package io.th0rgal.oraxen.utils.drops;

import io.th0rgal.oraxen.api.OraxenItems;
import io.th0rgal.oraxen.api.OraxenFurniture;
import io.th0rgal.oraxen.mechanics.provided.gameplay.furniture.FurnitureMechanic;
import io.th0rgal.oraxen.mechanics.provided.misc.itemtype.ItemTypeMechanic;
import io.th0rgal.oraxen.mechanics.provided.misc.itemtype.ItemTypeMechanicFactory;
import io.th0rgal.oraxen.utils.BlockHelpers;
import io.th0rgal.oraxen.utils.ItemUtils;
import io.th0rgal.oraxen.utils.logs.Logs;
import io.th0rgal.oraxen.utils.wrappers.EnchantmentWrapper;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class Drop {

    private static final int MAX_DROP_LEVEL_FORTUNE_MULTIPLIER = 3;

    private List<String> hierarchy;
    private final List<Loot> loots;
    final boolean silktouch;
    final boolean fortune;
    String minimalType;
    private final List<String> bestTools;
    final String sourceID;

    @SuppressWarnings("unchecked")
    public static Drop createDrop(final List<String> toolTypes, @NotNull final ConfigurationSection dropSection, final String sourceID) {
        final List<Loot> loots = ((List<LinkedHashMap<String, Object>>) dropSection.getList("loots", new ArrayList<>())).stream().map(c -> new Loot(c, sourceID)).toList();
        String minimalType = dropSection.getString("minimal-type", dropSection.getString("minimal_type", ""));
        List<String> bestTools = dropSection.isList("best-tools")
                ? dropSection.getStringList("best-tools")
                : dropSection.getStringList("best_tools");
        boolean fortune = dropSection.getBoolean("fortune");
        if (fortune && loots.stream().anyMatch(Loot::hasFortuneBonus)) {
            double maxLootFortuneBonus = loots.stream()
                    .mapToDouble(Loot::getFortuneBonus)
                    .max()
                    .orElse(0.0D);
            double maxFortuneMultiplier = MAX_DROP_LEVEL_FORTUNE_MULTIPLIER * (1.0D + maxLootFortuneBonus * 3.0D);
            Logs.logWarning("Drop config for " + sourceID + " uses both drop-level fortune and loot-level fortune; both bonuses will apply. With Fortune III this can multiply a loot amount by up to " + maxFortuneMultiplier + "x.");
        }
        return new Drop(toolTypes, loots, dropSection.getBoolean("silktouch"),
                fortune, sourceID,
                minimalType, bestTools);
    }

    public Drop(final List<String> hierarchy, final List<Loot> loots, final boolean silktouch, final boolean fortune, final String sourceID,
                final String minimalType, final List<String> bestTools) {
        this.hierarchy = hierarchy;
        this.loots = loots;
        this.silktouch = silktouch;
        this.fortune = fortune;
        this.sourceID = sourceID;
        this.minimalType = minimalType;
        this.bestTools = bestTools;
    }

    public Drop(final List<Loot> loots, final boolean silktouch, final boolean fortune, final String sourceID) {
        this.loots = loots;
        this.silktouch = silktouch;
        this.fortune = fortune;
        this.sourceID = sourceID;
        this.bestTools = new ArrayList<>();
    }

    public static Drop emptyDrop() {
        return new Drop(new ArrayList<>(), false, false, "");
    }

    public static Drop emptyDrop(final List<Loot> loots) {
        return new Drop(loots, false, false, "");
    }

    public static Drop clone(final Drop drop, final List<Loot> newLoots) {
        return new Drop(drop.hierarchy, newLoots, drop.silktouch, drop.fortune, drop.sourceID, drop.minimalType, drop.bestTools);
    }

    public String getItemType(final ItemStack itemInHand) {
        final String itemID = OraxenItems.getIdByItem(itemInHand);
        final ItemTypeMechanicFactory factory = ItemTypeMechanicFactory.get();
        if (factory == null || factory.isNotImplementedIn(itemID)) {
            final String[] content = itemInHand.getType().toString().split("_");
            return content.length >= 2 ? content[0] : "";
        } else {
            final ItemTypeMechanic mechanic = (ItemTypeMechanic) factory.getMechanic(itemID);
            return mechanic.itemType;
        }
    }

    public boolean canDrop(final ItemStack itemInHand) {
        return minimalType == null || minimalType.isEmpty() || isToolEnough(itemInHand) && isTypeEnough(itemInHand);
    }

    public boolean isTypeEnough(final ItemStack itemInHand) {
        if (minimalType != null && !minimalType.isEmpty()) {
            final String itemType = itemInHand == null ? "" : getItemType(itemInHand);
            return !itemType.isEmpty() && hierarchy.contains(itemType)
                    && (hierarchy.indexOf(itemType) >= hierarchy.indexOf(minimalType));
        } else return true;
    }

    public boolean isToolEnough(final ItemStack itemInHand) {
        if (!bestTools.isEmpty()) {
            final String itemID = OraxenItems.getIdByItem(itemInHand);
            final String type = (itemInHand == null ? Material.AIR : itemInHand.getType()).toString().toUpperCase();
            if (itemID != null && bestTools.stream().anyMatch(itemID::equalsIgnoreCase)) return true;
            else if (bestTools.contains(type)) return true;
            else return bestTools.stream().anyMatch(toolName -> type.endsWith(toolName.toUpperCase()));
        } else return true;
    }

    public int getDiff(final ItemStack item) {
        return (minimalType == null) ? 0 : hierarchy.indexOf(getItemType(item)) - hierarchy.indexOf(minimalType);
    }

    public boolean isSilktouch() {
        return silktouch;
    }

    public boolean isFortune() {
        return fortune;
    }

    public String getSourceID() {
        return sourceID;
    }

    public String getMinimalType() {
        return minimalType;
    }

    public boolean isEmpty() {
        return (sourceID == null || sourceID.isEmpty()) && loots.isEmpty() && bestTools.isEmpty()
                && (minimalType == null || minimalType.isEmpty());
    }

    public List<String> getBestTools() {
        return bestTools;
    }

    public List<String> getHierarchy() {
        return hierarchy;
    }

    public List<Loot> getLoots() {
        return loots;
    }

    public Drop setLoots(final List<Loot> loots) {
        this.loots.clear();
        this.loots.addAll(loots);
        return this;
    }

    public void spawns(final Location location, final ItemStack itemInHand) {
        if (!canDrop(itemInHand) || !location.isWorldLoaded() || !location.isChunkLoaded()) return;

        if (sourceID != null && silktouch
                && itemInHand.hasItemMeta()
                && itemInHand.getItemMeta().hasEnchant(EnchantmentWrapper.SILK_TOUCH)) {
            final ItemStack baseItem = OraxenItems.getItemById(sourceID).build();
            location.getWorld().dropItemNaturally(BlockHelpers.toCenterBlockLocation(location), baseItem);
        } else dropLoot(loots, location, getFortuneMultiplier(itemInHand), itemInHand);
    }

    public void furnitureSpawns(Entity baseEntity, ItemStack itemInHand) {
        if (sourceID == null || sourceID.isEmpty()) return;

        ItemStack baseItem = OraxenItems.getItemById(sourceID).build();
        Location location = baseEntity.getLocation().toBlockLocation();
        ItemStack placedItem = FurnitureMechanic.getFurnitureItem(baseEntity);
        ItemStack furnitureItem = sourceID.equals(OraxenItems.getIdByItem(placedItem)) ? placedItem : baseItem;
        FurnitureMechanic mechanic = OraxenFurniture.getFurnitureMechanic(baseEntity);
        boolean placementModel = furnitureItem == placedItem && mechanic != null && mechanic.getPlacementModel(baseEntity) != null;
        ItemUtils.editItemMeta(furnitureItem, (itemMeta) -> {
            ItemMeta baseMeta = baseItem.getItemMeta();
            // Clear the placement's empty custom name too, so it cannot hide the item name.
            if (baseMeta != null)
                ItemUtils.setDisplayName(itemMeta, ItemUtils.getDisplayName(baseMeta));
            if (placementModel) itemMeta.setItemModel(baseMeta != null && baseMeta.hasItemModel() ? baseMeta.getItemModel() : null);
        });

        if (!canDrop(itemInHand) || !location.isWorldLoaded()) return;
        assert location.getWorld() != null;

        if (silktouch && itemInHand.hasItemMeta() && itemInHand.getItemMeta().hasEnchant(EnchantmentWrapper.SILK_TOUCH)) {
            location.getWorld().dropItemNaturally(BlockHelpers.toCenterBlockLocation(location), baseItem);
        } else {
            // Drop all the items that aren't the furniture item
            dropLoot(loots.stream().filter(loot -> {
                ItemStack lootItem = loot.getItemStack();
                if (lootItem == null) return false;
                String lootItemId = OraxenItems.getIdByItem(lootItem);
                return !lootItem.isSimilar(baseItem) && !sourceID.equals(lootItemId);
            }).toList(), location, getFortuneMultiplier(itemInHand), itemInHand);
            // Filter loots down to only the furniture item and drop the item in the actual Furniture to preseve color etc.
            dropLoot(loots.stream()
                    .filter(loot -> {
                        ItemStack lootItem = loot.getItemStack();
                        if (lootItem == null) return false;
                        String lootItemId = OraxenItems.getIdByItem(lootItem);
                        return lootItem.isSimilar(baseItem) || sourceID.equals(lootItemId);
                    })
                    .map(loot -> loot.withItem(sourceID, furnitureItem))
                    .toList(), location, getFortuneMultiplier(itemInHand), itemInHand);
        }
    }

    private int getFortuneMultiplier(final ItemStack itemInHand) {
        int fortuneMultiplier = 1;
        if (itemInHand != null) {
            final ItemMeta itemMeta = itemInHand.getItemMeta();
            if (itemMeta != null && fortune && itemMeta.hasEnchant(EnchantmentWrapper.FORTUNE)) {
                fortuneMultiplier += ThreadLocalRandom.current().nextInt(itemMeta.getEnchantLevel(EnchantmentWrapper.FORTUNE));
            }
        }
        return fortuneMultiplier;
    }

    private void dropLoot(final List<Loot> loots, final Location location, final int fortuneMultiplier, ItemStack itemInHand) {
        for (final Loot loot : loots) loot.dropNaturally(location, fortuneMultiplier, itemInHand);
    }

    /**
     * Get the loots that will drop based on a given Player
     *
     * @param player the player that triggered this drop
     * @return the loots that will drop
     */
    public List<Loot> getLootToDrop(Player player) {
        ItemStack itemInHand = player.getInventory().getItemInMainHand();
        int fortuneMultiplier = getFortuneMultiplier(itemInHand);
        List<Loot> droppedLoots = new ArrayList<>();
        if (!canDrop(itemInHand)) return droppedLoots;
        for (Loot loot : loots) {
            if (!loot.canDropWith(itemInHand)) continue;

            ItemStack item = loot.getItem(fortuneMultiplier, itemInHand);
            if (item == null) continue;
            if (Math.random() > loot.getProbability()) continue;

            droppedLoots.add(loot);
        }
        return droppedLoots;
    }
}
