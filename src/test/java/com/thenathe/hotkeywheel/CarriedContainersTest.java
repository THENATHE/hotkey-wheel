package com.thenathe.hotkeywheel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thenathe.hotkeywheel.ContainerProtocol.Entry;
import com.thenathe.hotkeywheel.ContainerProtocol.Step;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntPredicate;
import org.junit.jupiter.api.Test;

/** The Carried containers list and its cache, with names standing in for the items the server sends. */
class CarriedContainersTest {
    private static final IntPredicate ALL_KINDS = kind -> true;
    private final Map<Entry, String> names = new IdentityHashMap<>();
    private final Function<Entry, String> name = names::get;

    private Entry box(int container, int index, String boxName) {
        return named(new Entry(ContainerProtocol.KIND_SHULKER_BOX, List.of(new Step(container, index)), null, index * 31L + container), boxName);
    }

    private Entry enderChest(Step... path) {
        return named(new Entry(ContainerProtocol.KIND_ENDER_CHEST, List.of(path), null, path.length), "Ender Chest");
    }

    private Entry named(Entry entry, String entryName) {
        names.put(entry, entryName);
        return entry;
    }

    private static Step inventory(int slot) { return new Step(ContainerProtocol.CONTAINER_INVENTORY, slot); }

    private static List<String> places(List<Entry> entries) {
        List<String> places = new ArrayList<>();
        for (Entry entry : entries) {
            Step first = entry.path().getFirst();
            String kind = entry.kind() == ContainerProtocol.KIND_ENDER_CHEST ? "chest" : "box";
            places.add(kind + " " + first.container() + ":" + first.index() + (entry.path().size() > 1 ? "+" : ""));
        }
        return places;
    }

    /** What a server lists for a player with an ender chest in hotbar slot 8 and another inside the box in slot 0. */
    private List<Entry> serverList() {
        return List.of(
                box(0, 0, "Tools"),
                enderChest(inventory(0), new Step(ContainerProtocol.CONTAINER_SHULKER_BOX, 0)),
                box(0, 2, "apple"),
                enderChest(inventory(8)),
                box(0, 9, "Food"),
                box(0, 3, "Food"),
                box(0, 40, "Banana"),
                box(1, 4, "Zebra"),
                box(1, 0, "Cherries"));
    }

    @Test
    void enderChestFirstThenTheInventorysBoxesAtoZThenBySlot() {
        List<Entry> arranged = CarriedContainers.arrange(serverList(), false, ALL_KINDS, name);
        assertEquals(List.of("chest 0:8", "box 0:2", "box 0:40", "box 0:9", "box 0:3", "box 0:0"), places(arranged));
    }

    @Test
    void theEnderChestCarriedStraightInTheInventoryWinsOverOneInsideABox() {
        Entry chosen = CarriedContainers.arrange(serverList(), false, ALL_KINDS, name).getFirst();
        assertEquals(List.of(inventory(8)), chosen.path());
    }

    @Test
    void anEnderChestInsideABoxIsUsedWhenItIsTheOnlyOne() {
        List<Entry> listed = List.of(box(0, 1, "Tools"), enderChest(inventory(1), new Step(ContainerProtocol.CONTAINER_SHULKER_BOX, 4)));
        List<Entry> arranged = CarriedContainers.arrange(listed, false, ALL_KINDS, name);
        assertEquals(List.of("chest 0:1+", "box 0:1"), places(arranged));
    }

    @Test
    void withoutAnEnderChestOnlyTheBoxesAreListed() {
        List<Entry> listed = List.of(box(0, 5, "b"), box(0, 4, "a"));
        assertEquals(List.of("box 0:4", "box 0:5"), places(CarriedContainers.arrange(listed, true, ALL_KINDS, name)));
    }

    @Test
    void onlyAnEnderChestGivesAOneEntryList() {
        assertEquals(List.of("chest 0:8"), places(CarriedContainers.arrange(List.of(enderChest(inventory(8))), true, ALL_KINDS, name)));
    }

    @Test
    void nothingCarriedGivesAnEmptyList() {
        assertTrue(CarriedContainers.arrange(List.of(), true, ALL_KINDS, name).isEmpty());
    }

    @Test
    void theEnderChestsBoxesComeLastAndOnlyWhenSwitchedOn() {
        List<Entry> on = CarriedContainers.arrange(serverList(), true, ALL_KINDS, name);
        assertEquals(List.of("chest 0:8", "box 0:2", "box 0:40", "box 0:9", "box 0:3", "box 0:0", "box 1:0", "box 1:4"), places(on));
        List<Entry> off = CarriedContainers.arrange(serverList(), false, ALL_KINDS, name);
        assertTrue(off.stream().noneMatch(entry -> entry.path().getFirst().container() == ContainerProtocol.CONTAINER_ENDER_CHEST));
    }

    @Test
    void theEnderChestsBoxesNeedAnEnderChestCarried() {
        List<Entry> listed = List.of(box(0, 2, "apple"), box(1, 0, "Cherries"));
        assertEquals(List.of("box 0:2"), places(CarriedContainers.arrange(listed, true, ALL_KINDS, name)));
    }

    @Test
    void kindsTheServerSwitchedOffAreLeftOut() {
        IntPredicate boxesOnly = kind -> kind == ContainerProtocol.KIND_SHULKER_BOX;
        assertEquals(List.of("box 0:2", "box 0:40", "box 0:9", "box 0:3", "box 0:0", "box 1:0", "box 1:4"),
                places(CarriedContainers.arrange(serverList(), true, boxesOnly, name)),
                "With ender chests switched off the chest is not offered, but it still lets the ender chest's boxes be listed");
        IntPredicate chestsOnly = kind -> kind == ContainerProtocol.KIND_ENDER_CHEST;
        assertEquals(List.of("chest 0:8"), places(CarriedContainers.arrange(serverList(), true, chestsOnly, name)));
    }

    @Test
    void namesSortWithoutRegardToCase() {
        List<Entry> listed = List.of(box(0, 1, "banana"), box(0, 2, "Apple"), box(0, 3, "apple pie"));
        assertEquals(List.of("box 0:2", "box 0:3", "box 0:1"), places(CarriedContainers.arrange(listed, false, ALL_KINDS, name)));
    }

    @Test
    void aChoiceIsConfirmedOnlyByTheSameContainerUnchanged() {
        Entry picked = box(1, 4, "Zebra");
        Entry same = box(1, 4, "Zebra");
        assertSame(same, CarriedContainers.confirm(picked, List.of(box(0, 1, "a"), same)));
        Entry changed = named(new Entry(ContainerProtocol.KIND_SHULKER_BOX, picked.path(), null, picked.fingerprint() + 1), "Zebra");
        assertNull(CarriedContainers.confirm(picked, List.of(changed)), "A different box in the same slot is not taken for it");
        assertNull(CarriedContainers.confirm(picked, List.of(box(1, 5, "Zebra"))), "A box moved to another slot is not opened from the old list");
        assertNull(CarriedContainers.confirm(picked, List.of()), "A box that is gone is not opened");
    }

    @Test
    void listsCompareByContainerNotByDrawing() {
        assertTrue(CarriedContainers.sameEntries(serverList(), serverList()));
        List<Entry> fewer = new ArrayList<>(serverList());
        fewer.removeLast();
        assertFalse(CarriedContainers.sameEntries(serverList(), fewer));
    }

    @Test
    void theCacheIsOfferedWhileTheInventoryIsUnchanged() {
        CarriedContainers.Cache<List<String>> cache = new CarriedContainers.Cache<>(List::equals);
        assertNull(cache.entriesFor(List.of("box", "ender chest"), true), "Nothing is remembered at first");
        List<Entry> listed = serverList();
        cache.remember(listed, List.of("box", "ender chest"), true);
        assertTrue(CarriedContainers.sameEntries(listed, cache.entriesFor(List.of("box", "ender chest"), true)));
    }

    @Test
    void theCacheIsNotOfferedOnceTheInventoryChanges() {
        CarriedContainers.Cache<List<String>> cache = new CarriedContainers.Cache<>(List::equals);
        cache.remember(serverList(), List.of("box", "ender chest"), true);
        assertNull(cache.entriesFor(List.of("box"), true));
        assertNull(cache.entriesFor(List.of("ender chest", "box"), true));
    }

    @Test
    void aNewAnswerReplacesTheRememberedList() {
        CarriedContainers.Cache<List<String>> cache = new CarriedContainers.Cache<>(List::equals);
        cache.remember(serverList(), List.of("box"), true);
        List<Entry> fresh = List.of(box(0, 2, "apple"));
        cache.remember(fresh, List.of("box"), true);
        assertTrue(CarriedContainers.sameEntries(fresh, cache.entriesFor(List.of("box"), true)));
    }

    @Test
    void theCacheIsDroppedOnClear() {
        CarriedContainers.Cache<List<String>> cache = new CarriedContainers.Cache<>(List::equals);
        cache.remember(serverList(), List.of("box"), true);
        cache.clear();
        assertNull(cache.entriesFor(List.of("box"), true));
    }

    @Test
    void nothingIsKeptOrOfferedWhileTheSettingIsOff() {
        CarriedContainers.Cache<List<String>> cache = new CarriedContainers.Cache<>(List::equals);
        cache.remember(serverList(), List.of("box"), false);
        assertNull(cache.entriesFor(List.of("box"), true), "An answer while the setting is off is not remembered");
        cache.remember(serverList(), List.of("box"), true);
        assertNull(cache.entriesFor(List.of("box"), false), "Switched off, the remembered list is not offered");
        assertNull(cache.entriesFor(List.of("box"), true), "and it was dropped, not only hidden");
    }

    @Test
    void theRememberedListCannotBeChangedFromOutside() {
        CarriedContainers.Cache<List<String>> cache = new CarriedContainers.Cache<>(List::equals);
        List<Entry> listed = new ArrayList<>(serverList());
        cache.remember(listed, List.of("box"), true);
        listed.clear();
        assertEquals(serverList().size(), cache.entriesFor(List.of("box"), true).size());
    }
}
