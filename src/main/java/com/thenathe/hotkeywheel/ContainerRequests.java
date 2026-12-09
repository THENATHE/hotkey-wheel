package com.thenathe.hotkeywheel;

import java.text.Collator;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import org.slf4j.LoggerFactory;

/**
 * Asks a Vanilla+ Features server which shulker boxes and ender chests the player can reach, and to open one.
 * Nothing is sent before the server's hello on this connection. One request is out at a time, at most four go out
 * in any second (the server allows five), replies are matched by request ID, and an open request carries exactly
 * the path and fingerprint the server listed.
 *
 * <p>The list is only asked for when a container action is chosen, never ahead of time or on a timer: the server
 * walks the inventory and the ender chest once per request, and the client only filters and sorts at most 128
 * entries. Only the server can see the ender chest's contents and give the fingerprints an open needs.
 *
 * <p>Carried containers may keep the last list in memory and draw it at once while it asks again; a choice made
 * before the new list arrives is held until the list confirms it.
 */
public final class ContainerRequests {
    private static final long ANSWER_TIMEOUT_MILLIS = 5000;
    private static final int REQUESTS_PER_SECOND = 4;
    // Vanilla+ Features' own client numbers its requests from 1 on the same connection and sees every list too;
    // starting far above keeps either mod from taking the other's answer for its own.
    private static final int FIRST_REQUEST_ID = 1 << 20;
    private static final ArrayDeque<Long> recentSends = new ArrayDeque<>();
    private static ContainerProtocol.Hello hello;
    private static Pending pending;
    private static int nextRequestId = FIRST_REQUEST_ID;
    private static final CarriedContainers.Cache<ItemStack[]> carriedCache = new CarriedContainers.Cache<>(ContainerRequests::sameInventory);
    // A container chosen from a wheel drawn from the cache, waiting for the fresh list to confirm it.
    private static ContainerProtocol.Entry pickedBeforeAnswer;

    private static final Collator NAME_ORDER = Collator.getInstance();
    private static final String STALE = "That container moved or changed. Open the chooser again.";

    private enum Purpose { CHOOSE, ENDER_CHEST, CARRIED, OPEN }

    /** Where the shulker boxes in a chooser come from. */
    public enum Scope {
        EVERYWHERE("Shulker boxes", "No shulker boxes within reach."),
        INVENTORY("Shulker boxes in the inventory", "No shulker boxes in the inventory."),
        ENDER_CHEST("Shulker boxes in the ender chest", "No shulker boxes in the ender chest.");

        private final String title;
        private final String nothingListed;

        Scope(String title, String nothingListed) {
            this.title = title;
            this.nothingListed = nothingListed;
        }

        public String title() { return title; }

        boolean includes(ContainerProtocol.Entry entry) {
            boolean inEnderChest = entry.path().getFirst().container() == ContainerProtocol.CONTAINER_ENDER_CHEST;
            return switch (this) {
                case EVERYWHERE -> true;
                case INVENTORY -> !inEnderChest;
                case ENDER_CHEST -> inEnderChest;
            };
        }
    }

    /** {@code cachedWheel} is the Carried containers wheel drawn from the cache while this list was asked for. */
    private record Pending(Purpose purpose, Scope scope, int requestId, long sentAt, ContainerRadialScreen cachedWheel) {}

    private ContainerRequests() {}

    static void initialize() {
        ContainerProtocol.initialize(ContainerRequests::onHello, ContainerRequests::onList, ContainerRequests::onOpenResult);
        // INIT comes before the connection handles any message, so a hello sent on join is never wiped.
        ClientPlayConnectionEvents.INIT.register((handler, client) -> reset());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        ClientTickEvents.END_CLIENT_TICK.register(ContainerRequests::tick);
    }

    private static void reset() {
        hello = null;
        pending = null;
        pickedBeforeAnswer = null;
        carriedCache.clear();
        recentSends.clear();
        nextRequestId = FIRST_REQUEST_ID;
    }

    /** Why a shulker box chooser cannot be used right now, or null when it can. */
    public static String chooserUnavailable(Scope scope) {
        String reason = protocolUnavailable();
        if (reason != null) return reason;
        if ((hello.flags() & ContainerProtocol.FLAG_OPEN_SHULKER) == 0) return "the server has switched off opening shulker boxes";
        // The server only looks inside the ender chest while nested opening is on.
        if (scope == Scope.ENDER_CHEST && (hello.flags() & ContainerProtocol.FLAG_NESTED_OPEN) == 0) {
            return "the server has switched off opening boxes inside the ender chest";
        }
        return null;
    }

    /** Why Open ender chest cannot be used right now, or null when it can. */
    public static String enderChestUnavailable() {
        String reason = protocolUnavailable();
        if (reason != null) return reason;
        if ((hello.flags() & ContainerProtocol.FLAG_OPEN_ENDER_CHEST) == 0) return "the server has switched off opening ender chests";
        return null;
    }

    /** Why Carried containers cannot be used right now, or null when it can. */
    public static String carriedUnavailable() {
        String reason = protocolUnavailable();
        if (reason != null) return reason;
        if ((hello.flags() & (ContainerProtocol.FLAG_OPEN_SHULKER | ContainerProtocol.FLAG_OPEN_ENDER_CHEST)) == 0) {
            return "the server has switched off opening shulker boxes and ender chests";
        }
        return null;
    }

    private static String protocolUnavailable() {
        if (!ContainerProtocol.usable()) return "another mod on this client handles Vanilla+ Features' messages; see the game log";
        if (hello == null) return "needs Vanilla+ Features on the server";
        if (hello.protocolVersion() != ContainerProtocol.VERSION) {
            return "the server's Vanilla+ Features speaks protocol " + hello.protocolVersion() + ", this Hotkey Wheel speaks "
                    + ContainerProtocol.VERSION;
        }
        if (!ContainerProtocol.serverListens()) return "the server does not take container requests";
        return null;
    }

    static void chooseShulkerBox(Minecraft client, Scope scope) {
        String reason = chooserUnavailable(scope);
        if (reason != null) {
            notice(client, scope.title() + ": " + reason + ".");
            return;
        }
        requestList(client, Purpose.CHOOSE, scope);
    }

    static void openEnderChest(Minecraft client) {
        String reason = enderChestUnavailable();
        if (reason != null) {
            notice(client, "Open ender chest: " + reason + ".");
            return;
        }
        requestList(client, Purpose.ENDER_CHEST, null);
    }

    /**
     * Asks for the list and opens the Carried containers wheel with the answer. With the ender chest's boxes
     * switched on, a list remembered from this connection is drawn at once while the inventory is unchanged since,
     * and the answer replaces it if anything differs.
     */
    static void openCarried(Minecraft client) {
        String reason = carriedUnavailable();
        if (reason != null) {
            notice(client, CarriedContainers.TITLE + ": " + reason + ".");
            return;
        }
        boolean enderChestBoxes = WheelConfig.get().enderChestBoxesInCarriedWheel();
        if (!readyToSend(client)) return;
        int requestId = sendListRequest(client);
        if (requestId == 0) return;
        ContainerRadialScreen cachedWheel = null;
        List<ContainerProtocol.Entry> cached = client.player != null ? carriedCache.entriesFor(inventoryState(client.player), enderChestBoxes) : null;
        if (cached != null && client.gui.screen() == null) {
            List<ContainerProtocol.Entry> entries = carriedEntries(cached, true);
            if (!entries.isEmpty()) {
                cachedWheel = new ContainerRadialScreen(entries, CarriedContainers.TITLE, CarriedContainers.ORDER);
                client.gui.setScreen(cachedWheel);
            }
        }
        sent(Purpose.CARRIED, null, requestId, cachedWheel);
    }

    private static void requestList(Minecraft client, Purpose purpose, Scope scope) {
        if (!readyToSend(client)) return;
        int requestId = sendListRequest(client);
        if (requestId != 0) sent(purpose, scope, requestId, null);
    }

    /** Sends a list request and returns its ID, or 0 when it could not be sent. */
    private static int sendListRequest(Minecraft client) {
        int requestId = nextRequestId++;
        if (!ContainerProtocol.send(new ContainerProtocol.ListRequest(requestId))) {
            notice(client, "Hotkey Wheel: the request could not be sent.");
            return 0;
        }
        return requestId;
    }

    /** Opens a container the server listed, from the chooser. */
    static void open(Minecraft client, ContainerProtocol.Entry entry) {
        if (pending != null && pending.purpose() == Purpose.CARRIED && pending.cachedWheel() != null) {
            // Chosen from the remembered list before the fresh one came: it opens only if the fresh list confirms it.
            pickedBeforeAnswer = entry;
            return;
        }
        if (protocolUnavailable() != null || !kindAllowed(entry.kind()) || !readyToSend(client)) return;
        if (!ContainerProtocol.send(new ContainerProtocol.Open(entry.kind(), entry.path(), entry.fingerprint()))) {
            notice(client, "Hotkey Wheel: the request could not be sent.");
            return;
        }
        sent(Purpose.OPEN, null, 0, null);
    }

    private static boolean readyToSend(Minecraft client) {
        long now = Util.getMillis();
        if (pending != null) {
            notice(client, "Hotkey Wheel: still waiting for the server's answer.");
            return false;
        }
        while (!recentSends.isEmpty() && now - recentSends.peekFirst() >= 1000) recentSends.removeFirst();
        if (recentSends.size() >= REQUESTS_PER_SECOND) {
            notice(client, "Hotkey Wheel: wait a moment before asking again.");
            return false;
        }
        return true;
    }

    private static void sent(Purpose purpose, Scope scope, int requestId, ContainerRadialScreen cachedWheel) {
        long now = Util.getMillis();
        recentSends.addLast(now);
        pending = new Pending(purpose, scope, requestId, now, cachedWheel);
    }

    private static void onHello(ContainerProtocol.Hello received) {
        hello = received;
        carriedCache.clear();
        // Settings changed on the server; a chooser listing the old answer closes.
        if (Minecraft.getInstance().gui.screen() instanceof ContainerRadialScreen radial) radial.onClose();
    }

    private static void onList(ContainerProtocol.ListReply reply) {
        Minecraft client = Minecraft.getInstance();
        if (pending == null || pending.purpose() == Purpose.OPEN || pending.requestId() != reply.requestId()) return;
        Pending answered = pending;
        pending = null;
        if (reply.count() > ContainerProtocol.MAX_ENTRIES) {
            LoggerFactory.getLogger("hotkey-wheel").warn("Ignoring a container list of {} entries; the protocol allows {}",
                    reply.count(), ContainerProtocol.MAX_ENTRIES);
            return;
        }
        List<ContainerProtocol.Entry> valid = new ArrayList<>();
        List<ContainerProtocol.Entry> usable = new ArrayList<>();
        for (ContainerProtocol.Entry entry : reply.entries()) {
            if (!entry.valid()) continue;
            valid.add(entry);
            if (kindAllowed(entry.kind())) usable.add(entry);
        }
        if (client.player == null) return;
        if (answered.purpose() == Purpose.CARRIED) {
            answerCarried(client, answered, valid);
            return;
        }
        if (answered.purpose() == Purpose.ENDER_CHEST) {
            ContainerProtocol.Entry enderChest = closestEnderChest(usable);
            if (enderChest == null) notice(client, "No ender chest within reach.");
            else open(client, enderChest);
            return;
        }
        // The answer came after the player opened something else; that screen stays.
        if (client.gui.screen() != null) return;
        Scope scope = answered.scope();
        List<ContainerProtocol.Entry> boxes = new ArrayList<>();
        for (ContainerProtocol.Entry entry : usable) {
            if (entry.kind() == ContainerProtocol.KIND_SHULKER_BOX && scope.includes(entry)) boxes.add(entry);
        }
        if (boxes.isEmpty()) {
            // The server leaves the ender chest's contents out unless an ender chest is carried.
            boolean enderChestOutOfReach = scope != Scope.INVENTORY && kindAllowed(ContainerProtocol.KIND_ENDER_CHEST)
                    && closestEnderChest(usable) == null;
            notice(client, enderChestOutOfReach ? scope.nothingListed + " Carry an ender chest to reach the boxes inside it." : scope.nothingListed);
            return;
        }
        boxes.sort(boxOrder(ContainerRequests::hoverName));
        client.gui.setScreen(new ContainerRadialScreen(boxes, scope.title()));
    }

    private static void answerCarried(Minecraft client, Pending answered, List<ContainerProtocol.Entry> valid) {
        boolean enderChestBoxes = WheelConfig.get().enderChestBoxesInCarriedWheel();
        carriedCache.remember(valid, inventoryState(client.player), enderChestBoxes);
        List<ContainerProtocol.Entry> entries = carriedEntries(valid, enderChestBoxes);
        ContainerProtocol.Entry picked = pickedBeforeAnswer;
        pickedBeforeAnswer = null;
        if (picked != null) {
            ContainerProtocol.Entry confirmed = CarriedContainers.confirm(picked, entries);
            if (confirmed != null) open(client, confirmed);
            else notice(client, STALE);
            return;
        }
        ContainerRadialScreen cachedWheel = answered.cachedWheel();
        if (cachedWheel != null) {
            // The player closed the remembered wheel, or opened something else, before the answer came.
            if (client.gui.screen() != cachedWheel) return;
            if (entries.isEmpty()) {
                cachedWheel.onClose();
                notice(client, CarriedContainers.NOTHING_LISTED);
            } else if (!CarriedContainers.sameEntries(cachedWheel.entries(), entries)) {
                cachedWheel.replaceEntries(entries);
            }
            return;
        }
        if (client.gui.screen() != null) return;
        if (entries.isEmpty()) notice(client, CarriedContainers.NOTHING_LISTED);
        else client.gui.setScreen(new ContainerRadialScreen(entries, CarriedContainers.TITLE, CarriedContainers.ORDER));
    }

    private static List<ContainerProtocol.Entry> carriedEntries(List<ContainerProtocol.Entry> valid, boolean enderChestBoxes) {
        return CarriedContainers.arrange(valid, enderChestBoxes, ContainerRequests::kindAllowed, ContainerRequests::hoverName);
    }

    /** A to Z by name without regard to case, then by place; see {@link #position}. */
    static Comparator<ContainerProtocol.Entry> boxOrder(Function<ContainerProtocol.Entry, String> name) {
        return Comparator.comparing(name, NAME_ORDER).thenComparingInt(ContainerRequests::position);
    }

    private static String hoverName(ContainerProtocol.Entry entry) {
        return entry.display().getHoverName().getString();
    }

    /** A copy of every inventory slot, so the remembered list can be matched with the inventory later. */
    private static ItemStack[] inventoryState(LocalPlayer player) {
        ItemStack[] stacks = new ItemStack[player.getInventory().getContainerSize()];
        for (int slot = 0; slot < stacks.length; slot++) stacks[slot] = player.getInventory().getItem(slot).copy();
        return stacks;
    }

    private static boolean sameInventory(ItemStack[] first, ItemStack[] second) {
        if (first.length != second.length) return false;
        for (int slot = 0; slot < first.length; slot++) {
            if (!ItemStack.matches(first[slot], second[slot])) return false;
        }
        return true;
    }

    /** The carried ender chest with the shortest path, so one in the inventory wins over one inside a box. */
    static ContainerProtocol.Entry closestEnderChest(List<ContainerProtocol.Entry> entries) {
        return entries.stream()
                .filter(entry -> entry.kind() == ContainerProtocol.KIND_ENDER_CHEST)
                .filter(entry -> entry.path().getFirst().container() == ContainerProtocol.CONTAINER_INVENTORY)
                .min(Comparator.comparingInt(entry -> entry.path().size()))
                .orElse(null);
    }

    /**
     * A shulker box's place in reading order: the inventory's three rows as the inventory screen shows them, then
     * the hotbar, the offhand and the ender chest. Boxes are always one step from their holder.
     */
    static int position(ContainerProtocol.Entry entry) {
        ContainerProtocol.Step step = entry.path().getFirst();
        if (step.container() == ContainerProtocol.CONTAINER_ENDER_CHEST) return 100 + step.index();
        int slot = step.index();
        if (slot >= 9 && slot < 36) return slot - 9;
        if (slot < 9) return 27 + slot;
        return 36;
    }

    private static void onOpenResult(ContainerProtocol.OpenResult result) {
        if (pending == null || pending.purpose() != Purpose.OPEN) return;
        pending = null;
        Minecraft client = Minecraft.getInstance();
        String fallback = switch (result.status()) {
            case ContainerProtocol.OpenResult.OPENED -> "";
            case ContainerProtocol.OpenResult.UNSUPPORTED -> "The server does not open that here.";
            case ContainerProtocol.OpenResult.STALE -> STALE;
            case ContainerProtocol.OpenResult.NOT_ALLOWED -> "The server does not allow opening that.";
            default -> "The server refused the request.";
        };
        Component message = result.message().getString().isBlank() ? Component.literal(fallback) : result.message();
        if (client.player != null && !message.getString().isEmpty()) client.player.sendOverlayMessage(message);
    }

    private static boolean kindAllowed(int kind) {
        if (hello == null) return false;
        int flag = kind == ContainerProtocol.KIND_ENDER_CHEST ? ContainerProtocol.FLAG_OPEN_ENDER_CHEST : ContainerProtocol.FLAG_OPEN_SHULKER;
        return (hello.flags() & flag) != 0;
    }

    private static void tick(Minecraft client) {
        if (pending != null && Util.getMillis() - pending.sentAt() > ANSWER_TIMEOUT_MILLIS) {
            ContainerRadialScreen cachedWheel = pending.cachedWheel();
            pending = null;
            pickedBeforeAnswer = null;
            // A remembered list is never used without the server's answer.
            if (cachedWheel != null && client.gui.screen() == cachedWheel) cachedWheel.onClose();
            notice(client, "Hotkey Wheel: the server did not answer.");
        }
    }

    private static void notice(Minecraft client, String text) {
        if (client.player != null) client.player.sendOverlayMessage(Component.literal(text));
    }
}
