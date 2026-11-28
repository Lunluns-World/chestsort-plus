package com.uravgcode.chestsortplus.inventory;

import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.block.DoubleChest;
import org.bukkit.entity.ChestBoat;
import org.bukkit.entity.ChestedHorse;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Llama;
import org.bukkit.entity.minecart.HopperMinecart;
import org.bukkit.entity.minecart.StorageMinecart;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.Inventory;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Decides whether an open inventory is a real storage container that may be sorted or used for quick transfer.
 * <p>
 * Plugin menus (GUIs) are usually chest inventories with a custom {@link org.bukkit.inventory.InventoryHolder}.
 * Sorting them moves the menu buttons around and quick transfer could move items in or out of them. Plugins can also
 * pass a real block, entity or the player as the holder of a virtual menu, so an inventory is only accepted when it
 * is the live storage of that holder.
 */
@NullMarked
public final class SortableContainer {
    private SortableContainer() {
    }

    /**
     * Returns the storage part of the inventory that may be sorted, or {@code null} if it must not be touched.
     *
     * @param inventory the open container inventory (not the player's own inventory)
     * @param viewer    the player looking at it
     */
    public static @Nullable Inventory storageOf(Inventory inventory, HumanEntity viewer) {
        final var holder = inventory.getHolder(false);
        if (holder == null) return null;

        return switch (inventory.getType()) {
            // only the viewer's own ender chest, not menus or other players' ender chests opened by plugins
            case ENDER_CHEST -> holder == viewer && inventory.equals(viewer.getEnderChest()) ? inventory : null;
            case SHULKER_BOX, BARREL, DROPPER, DISPENSER -> isBlockStorage(inventory, holder) ? inventory : null;
            case HOPPER -> switch (holder) {
                case HopperMinecart minecart when inventory.equals(minecart.getInventory()) -> inventory;
                default -> isBlockStorage(inventory, holder) ? inventory : null;
            };
            case CHEST -> switch (holder) {
                case DoubleChest doubleChest when inventory instanceof DoubleChestInventory
                    && inventory.equals(doubleChest.getInventory()) -> inventory;
                case StorageMinecart minecart when inventory.equals(minecart.getInventory()) -> inventory;
                case ChestBoat boat when inventory.equals(boat.getInventory()) -> inventory;
                case Llama llama when llama.isCarryingChest() && inventory.equals(llama.getInventory()) ->
                    new InventorySection(inventory, 2, llama.getStrength() * 3 + 1);
                case ChestedHorse horse when horse.isCarryingChest() && inventory.equals(horse.getInventory()) ->
                    new InventorySection(inventory, 2, 16);
                // horses and nautiluses without chests, plugin menus and anything unknown
                default -> isBlockStorage(inventory, holder) ? inventory : null;
            };
            default -> null;
        };
    }

    /**
     * Whether the holder is a container block whose own storage is this inventory.
     */
    private static boolean isBlockStorage(Inventory inventory, Object holder) {
        if (!(holder instanceof Container container)) return false;
        if (inventory.equals(container.getInventory())) return true;
        // a single chest that is part of a double chest reports the double chest inventory as its inventory
        return container instanceof Chest chest && inventory.equals(chest.getBlockInventory());
    }
}
