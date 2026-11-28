package com.uravgcode.chestsortplus.inventory;

import org.bukkit.block.Container;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.ChestBoat;
import org.bukkit.entity.ChestedHorse;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Llama;
import org.bukkit.entity.minecart.HopperMinecart;
import org.bukkit.entity.minecart.StorageMinecart;
import org.bukkit.inventory.Inventory;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Decides whether an open inventory is a real storage container that may be sorted or used for quick transfer.
 * <p>
 * Plugin menus (GUIs) are usually chest inventories with a custom {@link org.bukkit.inventory.InventoryHolder}.
 * Sorting them moves the menu buttons around and quick transfer could move items in or out of them, so only
 * inventories that belong to an actual block or entity container are accepted here.
 */
@NullMarked
public final class SortableContainer {
    private SortableContainer() {
    }

    /**
     * Returns the storage part of the inventory that may be sorted, or {@code null} if it must not be touched.
     */
    public static @Nullable Inventory storageOf(Inventory inventory) {
        final var holder = inventory.getHolder(false);
        if (holder == null) return null;

        return switch (inventory.getType()) {
            // a player's own ender chest has the player as its holder
            case ENDER_CHEST -> holder instanceof HumanEntity ? inventory : null;
            case SHULKER_BOX, BARREL, DROPPER, DISPENSER -> holder instanceof Container ? inventory : null;
            case HOPPER -> holder instanceof Container || holder instanceof HopperMinecart ? inventory : null;
            case CHEST -> switch (holder) {
                case Container _, DoubleChest _, StorageMinecart _, ChestBoat _ -> inventory;
                case Llama llama when llama.isCarryingChest() -> new InventorySection(inventory, 2, llama.getStrength() * 3 + 1);
                case ChestedHorse horse when horse.isCarryingChest() -> new InventorySection(inventory, 2, 16);
                // horses and nautiluses without chests, plugin menus and anything unknown
                default -> null;
            };
            default -> null;
        };
    }
}
