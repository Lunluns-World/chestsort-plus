package com.uravgcode.chestsortplus.listener;

import com.uravgcode.chestsortplus.inventory.InventorySorter;
import com.uravgcode.chestsortplus.inventory.SortableContainer;
import com.uravgcode.chestsortplus.settings.Keybind;
import com.uravgcode.chestsortplus.settings.SettingsKeys;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.persistence.PersistentDataType;
import org.jspecify.annotations.NullMarked;

@NullMarked
public final class InventoryListener implements Listener {
    private InventorySorter inventorySorter;

    public InventoryListener() {
        this.inventorySorter = new InventorySorter();
    }

    public void setInventorySorter(InventorySorter inventorySorter) {
        this.inventorySorter = inventorySorter;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        final var player = event.getWhoClicked();
        if (!player.hasPermission("chestsort.use")) return;

        final var dataContainer = player.getPersistentDataContainer();
        if (!dataContainer.getOrDefault(SettingsKeys.ENABLED, PersistentDataType.BOOLEAN, false)) return;

        final var keybind = dataContainer.getOrDefault(SettingsKeys.KEYBIND, Keybind.DATA_TYPE, Keybind.DISABLED);
        if (!keybind.matches(event.getClick())) return;

        final var clickedItem = event.getCurrentItem();
        if (clickedItem != null && !clickedItem.isEmpty()) return;
        if (!event.getCursor().isEmpty()) return;

        final var inventory = event.getClickedInventory();
        if (inventory == null) return;

        final var holder = inventory.getHolder();
        if (holder == null) return;

        switch (inventory.getType()) {
            case PLAYER -> {
                // only the clicking player's own inventory, not menus that use a player-type inventory
                if (!inventory.equals(player.getInventory())) return;

                switch (event.getSlotType()) {
                    case CONTAINER -> {
                        inventorySorter.sortInventory(inventory, 9, 35);
                        event.setCancelled(true);
                    }
                    case QUICKBAR -> {
                        inventorySorter.sortInventory(inventory, 0, 8);
                        event.setCancelled(true);
                    }
                }
            }
            default -> {
                final var storage = SortableContainer.storageOf(inventory, player);
                if (storage == null) return;

                inventorySorter.sortInventory(storage);
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        final var player = event.getPlayer();
        if (!player.hasPermission("chestsort.use")) return;

        final var inventory = event.getInventory();

        final var dataContainer = player.getPersistentDataContainer();
        if (!dataContainer.getOrDefault(SettingsKeys.ENABLED, PersistentDataType.BOOLEAN, false)) return;
        if (!dataContainer.getOrDefault(SettingsKeys.AUTO_CHEST, PersistentDataType.BOOLEAN, false)) return;

        final var storage = SortableContainer.storageOf(inventory, player);
        if (storage == null) return;

        inventorySorter.sortInventory(storage);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryClose(InventoryCloseEvent event) {
        final var player = event.getPlayer();
        if (!player.hasPermission("chestsort.use")) return;

        final var inventory = event.getInventory();
        final var holder = inventory.getHolder();
        if (inventory.getType() != InventoryType.CRAFTING || holder != player) return;

        final var dataContainer = player.getPersistentDataContainer();
        if (!dataContainer.getOrDefault(SettingsKeys.ENABLED, PersistentDataType.BOOLEAN, false)) return;
        if (!dataContainer.getOrDefault(SettingsKeys.AUTO_INVENTORY, PersistentDataType.BOOLEAN, false)) return;

        inventorySorter.sortInventory(player.getInventory(), 9, 35);
    }
}
