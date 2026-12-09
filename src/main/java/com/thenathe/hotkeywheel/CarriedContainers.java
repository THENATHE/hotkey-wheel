package com.thenathe.hotkeywheel;

import com.thenathe.hotkeywheel.ContainerProtocol.Entry;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.IntPredicate;

/**
 * What the Carried containers wheel lists: the ender chest the player carries, then the shulker boxes in the
 * inventory and, when the setting is on, the boxes inside the ender chest. It is built from the same list
 * Vanilla+ Features sends the shulker box wheels, so it works with every server of protocol 1.
 */
final class CarriedContainers {
    static final String TITLE = "Carried containers";
    static final String NOTHING_LISTED = "No ender chest or shulker boxes in the inventory.";
    static final String ORDER = "Ender chest first, then boxes A to Z";

    private CarriedContainers() {}

    /**
     * The wheel's entries from the server's list: the ender chest Open ender chest would open, the inventory's boxes
     * in the order of the Shulker boxes in the inventory wheel, then the ender chest's boxes in the order of theirs.
     * The server only lists the ender chest's contents while an ender chest is carried; they are left out here too
     * unless one is.
     */
    static List<Entry> arrange(List<Entry> listed, boolean enderChestBoxes, IntPredicate kindAllowed, Function<Entry, String> name) {
        List<Entry> arranged = new ArrayList<>();
        Entry enderChest = ContainerRequests.closestEnderChest(listed);
        if (enderChest != null && kindAllowed.test(ContainerProtocol.KIND_ENDER_CHEST)) arranged.add(enderChest);
        if (!kindAllowed.test(ContainerProtocol.KIND_SHULKER_BOX)) return arranged;
        arranged.addAll(boxes(listed, ContainerRequests.Scope.INVENTORY, name));
        if (enderChestBoxes && enderChest != null) arranged.addAll(boxes(listed, ContainerRequests.Scope.ENDER_CHEST, name));
        return arranged;
    }

    private static List<Entry> boxes(List<Entry> listed, ContainerRequests.Scope scope, Function<Entry, String> name) {
        List<Entry> boxes = new ArrayList<>();
        for (Entry entry : listed) {
            if (entry.kind() == ContainerProtocol.KIND_SHULKER_BOX && scope.includes(entry)) boxes.add(entry);
        }
        boxes.sort(ContainerRequests.boxOrder(name));
        return boxes;
    }

    /** Whether two entries name the same container in the same state: kind, place and the server's fingerprint. */
    static boolean sameContainer(Entry first, Entry second) {
        return first.kind() == second.kind() && first.path().equals(second.path()) && first.fingerprint() == second.fingerprint();
    }

    static boolean sameEntries(List<Entry> first, List<Entry> second) {
        if (first.size() != second.size()) return false;
        for (int index = 0; index < first.size(); index++) {
            if (!sameContainer(first.get(index), second.get(index))) return false;
        }
        return true;
    }

    /**
     * The entry of a fresh list that is the very container picked from an older one, or null when the fresh list no
     * longer holds it unchanged in the same place.
     */
    static Entry confirm(Entry picked, List<Entry> fresh) {
        for (Entry entry : fresh) {
            if (sameContainer(entry, picked)) return entry;
        }
        return null;
    }

    /**
     * The last list the server sent for this wheel and the inventory as it was then, so the wheel can be drawn at
     * once while a new list is asked for. It lives in memory for one connection only. It is offered again only
     * while the inventory is unchanged, which keeps its inventory entries right; the ender chest's, which the
     * client cannot see, are confirmed by the server's answer before anything is opened. Nothing is kept while the
     * ender chest's boxes are switched off.
     *
     * @param <S> the inventory's state, compared with {@code sameInventory}
     */
    static final class Cache<S> {
        private final BiPredicate<S, S> sameInventory;
        private List<Entry> entries;
        private S inventory;

        Cache(BiPredicate<S, S> sameInventory) {
            this.sameInventory = sameInventory;
        }

        void remember(List<Entry> listed, S inventoryWhenListed, boolean enderChestBoxes) {
            if (!enderChestBoxes) {
                clear();
                return;
            }
            entries = List.copyOf(listed);
            inventory = inventoryWhenListed;
        }

        /** The remembered list, or null when there is none, the inventory has changed since or the setting is off. */
        List<Entry> entriesFor(S inventoryNow, boolean enderChestBoxes) {
            if (!enderChestBoxes) clear();
            return entries != null && sameInventory.test(inventory, inventoryNow) ? entries : null;
        }

        void clear() {
            entries = null;
            inventory = null;
        }
    }
}
