package com.uravgcode.chestsortplus;

import com.uravgcode.chestsortplus.inventory.InventorySection;
import com.uravgcode.chestsortplus.inventory.SortableContainer;
import org.bukkit.block.Barrel;
import org.bukkit.block.Chest;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.Hopper;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.ChestBoat;
import org.bukkit.entity.Donkey;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Llama;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.HopperMinecart;
import org.bukkit.entity.minecart.StorageMinecart;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.lang.reflect.Proxy;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

@NullMarked
public final class SortableContainerTest {

    @BeforeAll
    public static void setUp() {
        MockBukkit.mock();
    }

    @AfterAll
    public static void tearDown() {
        MockBukkit.unmock();
    }

    /** A holder like the ones plugins use for their menus. */
    private static final class MenuHolder implements InventoryHolder {
        @Override
        public Inventory getInventory() {
            throw new UnsupportedOperationException();
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, Map<String, Object> answers) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (answers.containsKey(method.getName())) return answers.get(method.getName());
            return switch (method.getName()) {
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString" -> type.getSimpleName() + " stub";
                default -> throw new UnsupportedOperationException(method.getName());
            };
        });
    }

    private static <T> T stub(Class<T> type) {
        return stub(type, Map.of());
    }

    private static Inventory inventory(InventoryType type, int size, @Nullable InventoryHolder holder) {
        final var answers = new java.util.HashMap<String, Object>();
        answers.put("getType", type);
        answers.put("getSize", size);
        answers.put("getHolder", holder);
        return stub(Inventory.class, answers);
    }

    @Test
    public void pluginMenusAreSkipped() {
        assertNull(SortableContainer.storageOf(inventory(InventoryType.CHEST, 54, new MenuHolder())));
        assertNull(SortableContainer.storageOf(inventory(InventoryType.HOPPER, 5, new MenuHolder())));
        assertNull(SortableContainer.storageOf(inventory(InventoryType.DISPENSER, 9, new MenuHolder())));
        assertNull(SortableContainer.storageOf(inventory(InventoryType.ENDER_CHEST, 27, new MenuHolder())));
        assertNull(SortableContainer.storageOf(inventory(InventoryType.SHULKER_BOX, 27, new MenuHolder())));
    }

    @Test
    public void menusOwnedByThePlayerAreSkipped() {
        // some plugins pass the viewing player as the holder of their menu
        assertNull(SortableContainer.storageOf(inventory(InventoryType.CHEST, 54, stub(Player.class))));
    }

    @Test
    public void inventoriesWithoutHolderAreSkipped() {
        assertNull(SortableContainer.storageOf(inventory(InventoryType.CHEST, 27, null)));
    }

    @Test
    public void blockContainersAreSorted() {
        final var chest = inventory(InventoryType.CHEST, 27, stub(Chest.class));
        assertSame(chest, SortableContainer.storageOf(chest));

        final var doubleChest = inventory(InventoryType.CHEST, 54, new DoubleChest(null));
        assertSame(doubleChest, SortableContainer.storageOf(doubleChest));

        final var barrel = inventory(InventoryType.BARREL, 27, stub(Barrel.class));
        assertSame(barrel, SortableContainer.storageOf(barrel));

        final var shulker = inventory(InventoryType.SHULKER_BOX, 27, stub(ShulkerBox.class));
        assertSame(shulker, SortableContainer.storageOf(shulker));

        final var hopper = inventory(InventoryType.HOPPER, 5, stub(Hopper.class));
        assertSame(hopper, SortableContainer.storageOf(hopper));
    }

    @Test
    public void enderChestOfPlayerIsSorted() {
        final var enderChest = inventory(InventoryType.ENDER_CHEST, 27, stub(Player.class));
        assertSame(enderChest, SortableContainer.storageOf(enderChest));
    }

    @Test
    public void storageEntitiesAreSorted() {
        final var minecart = inventory(InventoryType.CHEST, 27, stub(StorageMinecart.class));
        assertSame(minecart, SortableContainer.storageOf(minecart));

        final var boat = inventory(InventoryType.CHEST, 27, stub(ChestBoat.class));
        assertSame(boat, SortableContainer.storageOf(boat));

        final var hopperMinecart = inventory(InventoryType.HOPPER, 5, stub(HopperMinecart.class));
        assertSame(hopperMinecart, SortableContainer.storageOf(hopperMinecart));
    }

    @Test
    public void chestedAnimalsOnlySortTheirChestSlots() {
        final var llama = stub(Llama.class, Map.of("isCarryingChest", true, "getStrength", 3));
        assertInstanceOf(InventorySection.class, SortableContainer.storageOf(inventory(InventoryType.CHEST, 17, llama)));

        final var donkey = stub(Donkey.class, Map.of("isCarryingChest", true));
        assertInstanceOf(InventorySection.class, SortableContainer.storageOf(inventory(InventoryType.CHEST, 17, donkey)));

        final var noChest = stub(Donkey.class, Map.of("isCarryingChest", false));
        assertNull(SortableContainer.storageOf(inventory(InventoryType.CHEST, 2, noChest)));

        assertNull(SortableContainer.storageOf(inventory(InventoryType.CHEST, 2, stub(Horse.class))));
    }
}
