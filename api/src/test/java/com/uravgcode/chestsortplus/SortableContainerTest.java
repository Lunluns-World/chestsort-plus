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
import org.bukkit.inventory.AbstractHorseInventory;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.LlamaInventory;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

@NullMarked
public final class SortableContainerTest {
    private static Player viewer;

    @BeforeAll
    public static void setUp() {
        MockBukkit.mock();
        viewer = player();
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

    /**
     * Interface stub: answers are constants, or a {@link Function} of the call arguments.
     */
    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, Map<String, Object> answers) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (answers.containsKey(method.getName())) {
                final var answer = answers.get(method.getName());
                return answer instanceof Function<?, ?> function ? ((Function<Object[], Object>) function).apply(args) : answer;
            }
            return switch (method.getName()) {
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                case "toString" -> type.getSimpleName() + " stub";
                default -> throw new UnsupportedOperationException(method.getName());
            };
        });
    }

    /** An inventory whose holder is created from the inventory itself, so the holder can point back to it. */
    private static Inventory inventory(InventoryType type, int size, Function<Inventory, @Nullable InventoryHolder> holderOf) {
        return inventory(Inventory.class, type, size, holderOf, Map.of());
    }

    private static <T extends Inventory> T inventory(Class<T> inventoryType, InventoryType type, int size,
                                                     Function<Inventory, @Nullable InventoryHolder> holderOf,
                                                     Map<String, Object> extra) {
        final var answers = new HashMap<String, Object>(extra);
        final var self = new ArrayList<Inventory>(1);
        answers.put("getType", type);
        answers.put("getSize", size);
        answers.put("getHolder", (Function<Object[], Object>) _ -> holderOf.apply(self.getFirst()));
        final var inventory = stub(inventoryType, answers);
        self.add(inventory);
        return inventory;
    }

    /** A holder that owns the given inventory as its live storage. */
    private static <T> T owning(Class<T> type, Inventory inventory, Map<String, Object> extra) {
        final var answers = new HashMap<String, Object>(extra);
        answers.put("getInventory", inventory);
        return stub(type, answers);
    }

    private static <T> T owning(Class<T> type, Inventory inventory) {
        return owning(type, inventory, Map.of());
    }

    private static Player player() {
        final var enderChest = new ArrayList<Inventory>(1);
        final var player = stub(Player.class, Map.of("getEnderChest", (Function<Object[], Object>) _ -> enderChest.getFirst()));
        enderChest.add(inventory(InventoryType.ENDER_CHEST, 27, _ -> player));
        return player;
    }

    @Test
    public void pluginMenusAreSkipped() {
        for (final var type : List.of(InventoryType.CHEST, InventoryType.HOPPER, InventoryType.DISPENSER,
            InventoryType.DROPPER, InventoryType.ENDER_CHEST, InventoryType.SHULKER_BOX, InventoryType.BARREL)) {
            assertNull(SortableContainer.storageOf(inventory(type, 27, _ -> new MenuHolder()), viewer), type.name());
        }
    }

    @Test
    public void inventoriesWithoutHolderAreSkipped() {
        assertNull(SortableContainer.storageOf(inventory(InventoryType.CHEST, 27, _ -> null), viewer));
    }

    @Test
    public void menusOwnedByThePlayerAreSkipped() {
        // some plugins pass the viewing player as the holder of their menu
        assertNull(SortableContainer.storageOf(inventory(InventoryType.CHEST, 54, _ -> viewer), viewer));
        assertNull(SortableContainer.storageOf(inventory(InventoryType.ENDER_CHEST, 27, _ -> viewer), viewer));
    }

    @Test
    public void menusWithBorrowedContainerHoldersAreSkipped() {
        // a virtual menu that names a real block or entity as holder, but is not that holder's storage
        final var otherStorage = inventory(InventoryType.CHEST, 27, _ -> null);
        assertNull(SortableContainer.storageOf(inventory(InventoryType.CHEST, 27,
            _ -> owning(Chest.class, otherStorage, Map.of("getBlockInventory", otherStorage))), viewer));
        assertNull(SortableContainer.storageOf(inventory(InventoryType.HOPPER, 5, _ -> owning(Hopper.class, otherStorage)), viewer));
        assertNull(SortableContainer.storageOf(inventory(InventoryType.CHEST, 27, _ -> owning(StorageMinecart.class, otherStorage)), viewer));
        assertNull(SortableContainer.storageOf(inventory(InventoryType.CHEST, 54, _ -> new DoubleChest(null)), viewer));
    }

    @Test
    public void anotherPlayersEnderChestIsSkipped() {
        assertNull(SortableContainer.storageOf(player().getEnderChest(), viewer));
    }

    @Test
    public void blockContainersAreSorted() {
        final var chest = inventory(InventoryType.CHEST, 27, self -> owning(Chest.class, self, Map.of("getBlockInventory", self)));
        assertSame(chest, SortableContainer.storageOf(chest, viewer));

        final var barrel = inventory(InventoryType.BARREL, 27, self -> owning(Barrel.class, self));
        assertSame(barrel, SortableContainer.storageOf(barrel, viewer));

        final var shulker = inventory(InventoryType.SHULKER_BOX, 27, self -> owning(ShulkerBox.class, self));
        assertSame(shulker, SortableContainer.storageOf(shulker, viewer));

        final var hopper = inventory(InventoryType.HOPPER, 5, self -> owning(Hopper.class, self));
        assertSame(hopper, SortableContainer.storageOf(hopper, viewer));
    }

    @Test
    public void halfOfDoubleChestOpenedAloneIsSorted() {
        final var doubleInventory = inventory(InventoryType.CHEST, 54, _ -> null);
        final var half = inventory(InventoryType.CHEST, 27,
            self -> owning(Chest.class, doubleInventory, Map.of("getBlockInventory", self)));
        assertSame(half, SortableContainer.storageOf(half, viewer));
    }

    @Test
    public void doubleChestIsSorted() {
        final var doubleChest = inventory(DoubleChestInventory.class, InventoryType.CHEST, 54,
            self -> new DoubleChest((DoubleChestInventory) self), Map.of());
        assertSame(doubleChest, SortableContainer.storageOf(doubleChest, viewer));
    }

    @Test
    public void ownEnderChestIsSorted() {
        assertSame(viewer.getEnderChest(), SortableContainer.storageOf(viewer.getEnderChest(), viewer));
    }

    @Test
    public void storageEntitiesAreSorted() {
        final var minecart = inventory(InventoryType.CHEST, 27, self -> owning(StorageMinecart.class, self));
        assertSame(minecart, SortableContainer.storageOf(minecart, viewer));

        final var boat = inventory(InventoryType.CHEST, 27, self -> owning(ChestBoat.class, self));
        assertSame(boat, SortableContainer.storageOf(boat, viewer));

        final var hopperMinecart = inventory(InventoryType.HOPPER, 5, self -> owning(HopperMinecart.class, self));
        assertSame(hopperMinecart, SortableContainer.storageOf(hopperMinecart, viewer));
    }

    /** A chest-type inventory that records which of its slots are read. */
    private static Inventory slotRecordingInventory(Class<? extends Inventory> inventoryType, int size, List<Integer> readSlots,
                                                    Function<Inventory, InventoryHolder> holderOf) {
        return inventory(inventoryType, InventoryType.CHEST, size, holderOf::apply, Map.of(
            "getItem", (Function<Object[], Object>) args -> {
                readSlots.add((Integer) args[0]);
                return ItemStack.empty();
            }));
    }

    @Test
    public void llamaOnlySortsItsChestSlots() {
        // strength 3 llama: 2 equipment slots + 9 chest slots
        final var read = new ArrayList<Integer>();
        final var inventory = slotRecordingInventory(LlamaInventory.class, 11, read, self -> owning(Llama.class, self,
            Map.of("isCarryingChest", true, "getStrength", 3)));
        final var storage = assertInstanceOf(InventorySection.class, SortableContainer.storageOf(inventory, viewer));

        assertEquals(9, storage.getSize());
        for (int index = 0; index < storage.getSize(); index++) storage.getItem(index);
        assertEquals(List.of(2, 3, 4, 5, 6, 7, 8, 9, 10), read);
    }

    @Test
    public void donkeyOnlySortsItsChestSlots() {
        final var read = new ArrayList<Integer>();
        final var inventory = slotRecordingInventory(AbstractHorseInventory.class, 17, read, self -> owning(Donkey.class, self, Map.of("isCarryingChest", true)));
        final var storage = assertInstanceOf(InventorySection.class, SortableContainer.storageOf(inventory, viewer));

        assertEquals(15, storage.getSize());
        for (int index = 0; index < storage.getSize(); index++) storage.getItem(index);
        assertEquals(List.of(2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16), read);
    }

    @Test
    public void animalsWithoutChestAreSkipped() {
        final var donkey = inventory(AbstractHorseInventory.class, InventoryType.CHEST, 2, self -> owning(Donkey.class, self, Map.of("isCarryingChest", false)), Map.of());
        assertNull(SortableContainer.storageOf(donkey, viewer));

        final var horse = inventory(InventoryType.CHEST, 2, self -> owning(Horse.class, self));
        assertNull(SortableContainer.storageOf(horse, viewer));
    }
}
