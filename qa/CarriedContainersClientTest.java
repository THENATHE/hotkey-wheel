package com.thenathe.hotkeywheel.qa;

import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.InputConstants;
import com.thenathe.hotkeywheel.ContainerProtocol;
import com.thenathe.hotkeywheel.ContainerRadialScreen;
import com.thenathe.hotkeywheel.ContainerRequests;
import com.thenathe.hotkeywheel.HotkeyWheelClient;
import com.thenathe.hotkeywheel.RadialGeometry;
import com.thenathe.hotkeywheel.WheelActions;
import com.thenathe.hotkeywheel.WheelBindings;
import com.thenathe.hotkeywheel.WheelConfig;
import com.thenathe.hotkeywheel.WheelScreen;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Carried containers against real dedicated servers: one with Vanilla+ Features (wheel.qa.server) and one without
 * it (wheel.qa.plain_server). Wheel 1 on G holds Carried containers and the inventory. Each box has its own name,
 * so the screen that opens shows which box it is; the two named Food differ by a diamond in the ender chest's.
 */
public final class CarriedContainersClientTest implements FabricClientGameTest {
    private static final int CARRIED_SLOT = 0;
    private static final String NEEDS_SERVER = "needs Vanilla+ Features on the server";
    private static final String TITLE = "Carried containers";
    private static final String NOTHING = "No ender chest or shulker boxes in the inventory.";
    private static final String STALE = "That container moved or changed. Open the chooser again.";
    private static final int ENDER_CHEST_HOTBAR = 8;

    private final List<String> checks = new ArrayList<>();
    private final Map<String, Object> report = new LinkedHashMap<>();

    private void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks.add(description);
    }

    private static ContainerProtocol.Step step(int container, int index) {
        return new ContainerProtocol.Step(container, index);
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        report.put("checks", checks);
        report.put("vanilla_plus_features_on_client", FabricLoader.getInstance().isModLoaded("vanilla_plus_features"));
        report.put("vanilla_plus_features_server_version", System.getProperty("wheel.qa.vanilla_plus.version", ""));
        WheelConfig[] original = {null};
        try {
            context.runOnClient(client -> {
                original[0] = WheelConfig.get().copy();
                client.options.guiScale().set(2);
                client.options.pauseOnLostFocus = false;
                // The fixture's commands answer in chat; hidden, the pictures show only the wheels.
                client.options.chatVisibility().set(ChatVisiblity.HIDDEN);
                fixture(client, false);
            });
            String plain = System.getProperty("wheel.qa.plain_server", "");
            String vanillaPlus = System.getProperty("wheel.qa.server", "");
            report.put("servers", Map.of("plain", plain, "vanilla_plus_features", vanillaPlus));
            check(!plain.isBlank() || !vanillaPlus.isBlank(), "A QA server is given");
            if (!plain.isBlank()) withoutVanillaPlus(context, plain);
            if (!vanillaPlus.isBlank()) withVanillaPlus(context, vanillaPlus);
            report.put("passed", true);
        } catch (Throwable failure) {
            report.put("passed", false);
            report.put("failure", failure.toString());
            throw new AssertionError("Hotkey Wheel Carried containers QA", failure);
        } finally {
            try {
                context.runOnClient(client -> {
                    if (client.level != null) leaveNow(client);
                    if (original[0] != null && !WheelConfig.save(original[0])) throw new AssertionError("Cannot restore the configuration");
                });
            } finally {
                try {
                    Files.writeString(Path.of(System.getProperty("wheel.qa.root"), "carried-containers-results.json"),
                            new GsonBuilder().setPrettyPrinting().create().toJson(report));
                } catch (IOException failure) { throw new RuntimeException(failure); }
            }
        }
    }

    /** Wheel 1 on G: Carried containers, then the inventory. */
    private void fixture(Minecraft client, boolean enderChestBoxes) {
        WheelConfig configuration = new WheelConfig();
        configuration.wheelCount = 1;
        configuration.setEnderChestBoxesInCarriedWheel(enderChestBoxes);
        List<WheelConfig.Entry> entries = configuration.wheels.get(0).entries;
        entries.clear();
        entries.add(slot(WheelActions.CARRIED_CONTAINERS, "minecraft:ender_chest"));
        entries.add(slot("key.inventory", "minecraft:chest"));
        InputConstants.Key[] keys = {key(InputConstants.KEY_G), InputConstants.UNKNOWN, InputConstants.UNKNOWN,
                key(InputConstants.KEY_TAB), InputConstants.UNKNOWN, key(InputConstants.KEY_U)};
        for (KeyMapping mapping : client.options.keyMappings) {
            if (!mapping.getName().startsWith("key.hotkey_wheel.") && mapping.matches(keys[0])) mapping.setKey(InputConstants.UNKNOWN);
        }
        KeyMapping.resetMapping();
        String error = WheelBindings.save(configuration, keys);
        check(error.isEmpty(), "The Carried containers fixture saves" + (error.isEmpty() ? "" : ": " + error));
        check(WheelConfig.get().enderChestBoxesInCarriedWheel() == enderChestBoxes,
                "Ender chest boxes in Carried containers is " + (enderChestBoxes ? "on" : "off"));
    }

    private static WheelConfig.Entry slot(String control, String icon) {
        WheelConfig.Entry entry = new WheelConfig.Entry();
        entry.control = control;
        entry.icon = icon;
        return entry;
    }

    private static InputConstants.Key key(int code) { return InputConstants.Type.KEYBOARD.getOrCreate(code); }

    private void withoutVanillaPlus(ClientGameTestContext context, String address) {
        join(context, address);
        context.waitTicks(40);
        context.runOnClient(client -> {
            check(NEEDS_SERVER.equals(ContainerRequests.carriedUnavailable()), "Without Vanilla+ Features on the server Carried containers is unavailable");
            check(HotkeyWheelClient.controlLabel(WheelActions.CARRIED_CONTAINERS).equals(TITLE + " (" + NEEDS_SERVER + ")"),
                    "Its slot is labelled with the reason: " + HotkeyWheelClient.controlLabel(WheelActions.CARRIED_CONTAINERS));
            check(!HotkeyWheelClient.controlAvailable(WheelActions.CARRIED_CONTAINERS), "Its slot shows as unavailable");
            WheelActions.Choice choice = WheelActions.choices().stream()
                    .filter(candidate -> candidate.control().equals(WheelActions.CARRIED_CONTAINERS)).findFirst().orElseThrow();
            check(choice.name().equals(TITLE) && choice.note().equals(NEEDS_SERVER), "The control chooser lists it with the reason");
        });
        openWheel(context);
        pointAtSlot(context, CARRIED_SLOT);
        picture(context, "carried-unavailable-wheel");
        context.runOnClient(CarriedContainersClientTest::clearOverlay);
        context.getInput().releaseKey(InputConstants.KEY_G);
        context.waitFor(client -> !overlay(client).isEmpty(), 100);
        context.waitTicks(5);
        context.runOnClient(client -> {
            check(client.gui.screen() == null, "Choosing it on that server opens nothing");
            check(overlay(client).equals(TITLE + ": " + NEEDS_SERVER + "."), "It says why above the hotbar: " + overlay(client));
        });
        leave(context);
    }

    private void withVanillaPlus(ClientGameTestContext context, String address) {
        join(context, address);
        context.waitFor(client -> ContainerRequests.carriedUnavailable() == null, 200);
        context.runOnClient(client -> {
            check(ContainerRequests.carriedUnavailable() == null, "With Vanilla+ Features on the server Carried containers becomes available");
            check(HotkeyWheelClient.controlLabel(WheelActions.CARRIED_CONTAINERS).equals(TITLE), "Its slot drops the reason");
            check(WheelActions.opensWheel(WheelActions.CARRIED_CONTAINERS), "It opens a wheel of its own, so it is marked like a folder");
            WheelActions.Choice choice = WheelActions.choices().stream()
                    .filter(candidate -> candidate.control().equals(WheelActions.CARRIED_CONTAINERS)).findFirst().orElseThrow();
            check(choice.note().equals("opens a wheel of them"), "The control chooser notes that it opens a wheel of them");
        });
        enderChestAndThreeBoxes(context);
        boxesOnly(context);
        enderChestOnly(context);
        nothingCarried(context);
        enderChestBoxesSwitchedOn(context);
        // Leaving with a remembered list: nothing about the ender chest stays behind.
        context.runOnClient(client -> fixture(client, true));
        context.waitTicks(5);
        ContainerRadialScreen last = openCarried(context);
        context.runOnClient(client -> {
            check(cachedEntries() != null, "Before leaving, a list is remembered");
            last.onClose();
        });
        command(context, "clear @s");
        leave(context);
        context.runOnClient(client -> check(cachedEntries() == null, "Leaving the server drops the remembered list"));
    }

    /**
     * Three boxes in the inventory, an ender chest in the hotbar and two boxes inside the ender chest: Cherries,
     * and a Food box holding a diamond, unlike the offhand's empty Food box.
     */
    private void setUp(ClientGameTestContext context, boolean enderChest, boolean boxes) {
        List<String> commands = new ArrayList<>(List.of("gamemode survival @s", "clear @s"));
        for (int slot = 0; slot < 27; slot++) commands.add("item replace entity @s enderchest." + slot + " with minecraft:air");
        commands.add("item replace entity @s enderchest.0 with minecraft:red_shulker_box[minecraft:custom_name=\"Food\","
                + "minecraft:container=[{slot:0,item:{id:\"minecraft:diamond\",count:1}}]]");
        commands.add("item replace entity @s enderchest.5 with minecraft:green_shulker_box[minecraft:custom_name=\"Cherries\"]");
        if (boxes) {
            commands.add("item replace entity @s inventory.0 with minecraft:yellow_shulker_box[minecraft:custom_name=\"Zebra\"]");
            commands.add("item replace entity @s hotbar.2 with minecraft:orange_shulker_box[minecraft:custom_name=\"apple\"]");
            commands.add("item replace entity @s weapon.offhand with minecraft:gray_shulker_box[minecraft:custom_name=\"Food\"]");
        }
        if (enderChest) commands.add("item replace entity @s hotbar." + ENDER_CHEST_HOTBAR + " with minecraft:ender_chest");
        for (String text : commands) {
            command(context, text);
            context.waitTick();
        }
        context.waitFor(client -> client.player.getInventory().getItem(ENDER_CHEST_HOTBAR).is(Items.ENDER_CHEST) == enderChest
                && itemId(client.player.getInventory().getItem(2).getItem()).equals("orange_shulker_box") == boxes, 100);
        context.waitTicks(25);
    }

    private static final List<List<ContainerProtocol.Step>> FOUR = List.of(
            List.of(step(0, ENDER_CHEST_HOTBAR)), List.of(step(0, 2)), List.of(step(0, 40)), List.of(step(0, 9)));
    private static final List<String> FOUR_NAMES = List.of("Ender Chest", "apple", "Food", "Zebra");

    private void enderChestAndThreeBoxes(ClientGameTestContext context) {
        setUp(context, true, true);
        openWheel(context);
        pointAtSlot(context, CARRIED_SLOT);
        picture(context, "carried-main-wheel-hover");
        context.getInput().releaseKey(InputConstants.KEY_G);
        ContainerRadialScreen radial = awaitRadial(context);
        picture(context, "carried-wheel-four");
        context.runOnClient(client -> {
            List<ContainerProtocol.Entry> entries = entries(radial);
            report.put("four", describe(entries));
            check(radial.getTitle().getString().equals(TITLE), "The wheel is titled Carried containers");
            check(paths(entries).equals(FOUR), "It lists the ender chest first, then the three boxes A to Z: " + report.get("four"));
            check(entries.getFirst().kind() == ContainerProtocol.KIND_ENDER_CHEST
                            && entries.stream().skip(1).allMatch(entry -> entry.kind() == ContainerProtocol.KIND_SHULKER_BOX),
                    "One ender chest, then shulker boxes");
            check(entries.stream().map(entry -> entry.display().getHoverName().getString()).toList().equals(FOUR_NAMES),
                    "Each entry is drawn with its own item and name");
            check(entries.stream().noneMatch(entry -> entry.path().getFirst().container() == ContainerProtocol.CONTAINER_ENDER_CHEST),
                    "With the setting off the ender chest's boxes are not listed");
            check(cachedEntries() == null, "With the setting off nothing is remembered");
        });
        pointAt(context, radial, 3);
        picture(context, "carried-wheel-hover-zebra");
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitFor(client -> client.gui.screen() == null, 40);
        context.waitTicks(25);
        for (int index = 0; index < FOUR.size(); index++) openFromWheel(context, index, FOUR.get(index), FOUR_NAMES.get(index), false);
        closesOnChange(context);
    }

    /** Opens the entry at {@code index} through the wheel, as a player clicks it, and checks the screen that opens. */
    private void openFromWheel(ClientGameTestContext context, int index, List<ContainerProtocol.Step> expected, String name, boolean withDiamond) {
        ContainerRadialScreen radial = openCarried(context);
        check(context.computeOnClient(client -> paths(entries(radial)).get(index).equals(expected)), "Entry " + index + " is " + expected);
        pointAt(context, radial, index);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitFor(client -> client.gui.screen() instanceof ShulkerBoxScreen || client.gui.screen() instanceof ContainerScreen, 100);
        context.runOnClient(client -> {
            String title = client.gui.screen().getTitle().getString();
            if (name.equals("Ender Chest")) {
                check(client.gui.screen() instanceof ContainerScreen
                                && title.equals(Component.translatable("container.enderchest").getString())
                                && itemId(client.player.containerMenu.getSlot(5).getItem().getItem()).equals("green_shulker_box"),
                        "Choosing the ender chest opens the ender chest: " + title);
            } else {
                check(client.gui.screen() instanceof ShulkerBoxScreen && title.equals(name), "Choosing " + name + " at " + expected + " opens that box: " + title);
                check(client.player.containerMenu.getSlot(0).getItem().is(Items.DIAMOND) == withDiamond,
                        withDiamond ? "It is the ender chest's Food box, with its diamond" : "It is the box from the inventory");
            }
            client.player.closeContainer();
        });
        context.waitTicks(15);
    }

    /** The wheel closes as soon as the inventory changes, like the shulker box wheels. */
    private void closesOnChange(ClientGameTestContext context) {
        openCarried(context);
        command(context, "give @s minecraft:stone 1");
        context.waitFor(client -> !(client.gui.screen() instanceof ContainerRadialScreen), 100);
        context.runOnClient(client -> check(client.gui.screen() == null, "The wheel closes when the inventory changes"));
        command(context, "clear @s minecraft:stone");
        context.waitTicks(25);
    }

    private void boxesOnly(ClientGameTestContext context) {
        command(context, "item replace entity @s hotbar." + ENDER_CHEST_HOTBAR + " with minecraft:air");
        context.waitFor(client -> client.player.getInventory().getItem(ENDER_CHEST_HOTBAR).isEmpty(), 100);
        context.waitTicks(25);
        ContainerRadialScreen radial = openCarried(context);
        picture(context, "carried-wheel-boxes-only");
        context.runOnClient(client -> {
            check(paths(entries(radial)).equals(FOUR.subList(1, 4)), "Without an ender chest it lists only the three boxes: " + describe(entries(radial)));
            radial.onClose();
        });
        context.waitTicks(25);
    }

    private void enderChestOnly(ClientGameTestContext context) {
        setUp(context, true, false);
        ContainerRadialScreen radial = openCarried(context);
        picture(context, "carried-wheel-ender-chest-only");
        context.runOnClient(client -> {
            check(paths(entries(radial)).equals(FOUR.subList(0, 1)),
                    "With only an ender chest carried it opens a wheel of that one entry, as the box wheels do for one box: " + describe(entries(radial)));
            radial.onClose();
        });
        context.waitTicks(25);
        openFromWheel(context, 0, FOUR.getFirst(), "Ender Chest", false);
    }

    private void nothingCarried(ClientGameTestContext context) {
        command(context, "clear @s");
        context.waitFor(client -> client.player.getInventory().isEmpty(), 100);
        context.waitTicks(25);
        context.runOnClient(CarriedContainersClientTest::clearOverlay);
        selectSlot(context, CARRIED_SLOT);
        context.waitFor(client -> !overlay(client).isEmpty(), 100);
        context.runOnClient(client -> check(client.gui.screen() == null && overlay(client).equals(NOTHING),
                "With nothing carried it says so above the hotbar: " + overlay(client)));
        context.waitTicks(25);
    }

    private static final List<List<ContainerProtocol.Step>> SIX = List.of(
            List.of(step(0, ENDER_CHEST_HOTBAR)), List.of(step(0, 2)), List.of(step(0, 40)), List.of(step(0, 9)),
            List.of(step(1, 5)), List.of(step(1, 0)));

    /** The setting on: the ender chest's two boxes come last, the list is remembered, and a stale one never opens. */
    private void enderChestBoxesSwitchedOn(ClientGameTestContext context) {
        context.runOnClient(client -> fixture(client, true));
        setUp(context, true, true);
        boolean[] drawnBeforeAnswer = {false};
        ContainerRadialScreen first = openCarried(context, drawnBeforeAnswer);
        picture(context, "carried-wheel-with-ender-chest-boxes");
        context.runOnClient(client -> {
            report.put("six", describe(entries(first)));
            check(!drawnBeforeAnswer[0], "The first time, the wheel waits for the server's list");
            check(paths(entries(first)).equals(SIX),
                    "The ender chest's boxes follow the inventory's, A to Z: " + report.get("six"));
            check(cachedEntries() != null, "The list is remembered for this connection");
        });
        pointAt(context, first, 4);
        picture(context, "carried-wheel-hover-ender-chest-box");
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitFor(client -> client.gui.screen() == null, 40);
        context.waitTicks(25);

        ContainerRadialScreen second = openCarriedFromMemory(context);
        context.runOnClient(client -> {
            check(paths(entries(second)).equals(SIX) && client.gui.screen() == second, "The answer, being the same, leaves that wheel as it is");
            second.onClose();
        });
        context.waitTicks(25);
        openFromWheel(context, 4, SIX.get(4), "Cherries", false);
        openFromWheel(context, 5, SIX.get(5), "Food", true);
        openFromWheel(context, 2, SIX.get(2), "Food", false);

        // Cherries is taken out of the ender chest where this client cannot see it.
        command(context, "item replace entity @s enderchest.5 with minecraft:air");
        context.waitTicks(25);
        ContainerRadialScreen refreshed = openCarriedFromMemory(context);
        context.waitTicks(10);
        context.runOnClient(client -> {
            check(client.gui.screen() == refreshed && paths(entries(refreshed)).equals(List.of(SIX.get(0), SIX.get(1), SIX.get(2), SIX.get(3), SIX.get(5))),
                    "The server's answer replaces the remembered list in the open wheel: " + describe(entries(refreshed)));
            refreshed.onClose();
        });
        context.waitTicks(25);

        // Chosen from the remembered list before the answer comes: a box that is gone is not opened, nor anything else.
        command(context, "item replace entity @s enderchest.7 from entity @s enderchest.0");
        command(context, "item replace entity @s enderchest.0 with minecraft:air");
        context.waitTicks(25);
        context.runOnClient(CarriedContainersClientTest::clearOverlay);
        context.runOnClient(client -> pickBeforeAnswer(client, List.of(step(1, 0))));
        context.waitFor(client -> !overlay(client).isEmpty(), 100);
        context.waitTicks(10);
        context.runOnClient(client -> {
            report.put("picked_stale_message", overlay(client));
            check(client.gui.screen() == null, "A box moved inside the ender chest, chosen from the remembered list, opens nothing");
            check(overlay(client).equals(STALE), "and the player is told it moved: " + overlay(client));
        });
        context.waitTicks(25);
        context.runOnClient(client -> pickBeforeAnswer(client, List.of(step(0, 9))));
        context.waitFor(client -> client.gui.screen() instanceof ShulkerBoxScreen, 100);
        context.runOnClient(client -> {
            check(client.gui.screen() instanceof ShulkerBoxScreen box && box.getTitle().getString().equals("Zebra"),
                    "A box still in place, chosen before the answer, opens once the answer confirms it");
            client.player.closeContainer();
        });
        context.waitTicks(25);
        ContainerRadialScreen moved = openCarried(context);
        context.runOnClient(client -> {
            check(paths(entries(moved)).equals(List.of(SIX.get(0), SIX.get(1), SIX.get(2), SIX.get(3), List.of(step(1, 7)))),
                    "A new wheel lists the moved box at its new place: " + describe(entries(moved)));
            moved.onClose();
        });
        context.waitTicks(25);

        // No ender chest carried: the server leaves its contents out, and so does the wheel.
        command(context, "item replace entity @s hotbar." + ENDER_CHEST_HOTBAR + " with minecraft:air");
        context.waitFor(client -> client.player.getInventory().getItem(ENDER_CHEST_HOTBAR).isEmpty(), 100);
        context.waitTicks(25);
        ContainerRadialScreen noChest = openCarried(context);
        context.runOnClient(client -> {
            check(paths(entries(noChest)).equals(FOUR.subList(1, 4)), "Without an ender chest carried, the ender chest's boxes are not listed: "
                    + describe(entries(noChest)));
            noChest.onClose();
        });
        context.waitTicks(25);

        // Switched off again: not listed, and the remembered list is dropped.
        command(context, "item replace entity @s hotbar." + ENDER_CHEST_HOTBAR + " with minecraft:ender_chest");
        context.waitFor(client -> client.player.getInventory().getItem(ENDER_CHEST_HOTBAR).is(Items.ENDER_CHEST), 100);
        context.runOnClient(client -> fixture(client, false));
        context.waitTicks(25);
        ContainerRadialScreen off = openCarried(context);
        context.runOnClient(client -> {
            check(paths(entries(off)).equals(FOUR), "Switched off, the ender chest's boxes are not listed: " + describe(entries(off)));
            check(cachedEntries() == null, "and nothing is remembered");
            off.onClose();
        });
        context.waitTicks(25);
    }

    /**
     * Opens Carried containers and, in the same client task, chooses the entry at {@code path} from the wheel drawn
     * from the remembered list, before any packet from the server can be handled. This is what a click made faster
     * than the server's answer does.
     */
    private void pickBeforeAnswer(Minecraft client, List<ContainerProtocol.Step> path) {
        WheelActions.activate(client, WheelActions.CARRIED_CONTAINERS);
        check(client.gui.screen() instanceof ContainerRadialScreen, "The remembered wheel is drawn at once");
        ContainerRadialScreen radial = (ContainerRadialScreen) client.gui.screen();
        ContainerProtocol.Entry entry = entries(radial).stream().filter(candidate -> candidate.path().equals(path)).findFirst().orElseThrow();
        radial.onClose();
        try {
            Method open = ContainerRequests.class.getDeclaredMethod("open", Minecraft.class, ContainerProtocol.Entry.class);
            open.setAccessible(true);
            open.invoke(null, client, entry);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot choose an entry", failure);
        }
        check(pendingPurpose() != null, "The choice waits for the server's list");
    }

    /**
     * Chooses Carried containers and, in the same client task, before any packet from the server can be handled,
     * checks that the remembered wheel is already drawn and the list is still being asked for.
     */
    private ContainerRadialScreen openCarriedFromMemory(ClientGameTestContext context) {
        ContainerRadialScreen drawn = context.computeOnClient(client -> {
            report.put("remembered_before_open", cachedEntries() != null);
            WheelActions.activate(client, WheelActions.CARRIED_CONTAINERS);
            report.put("screen_right_after_open", String.valueOf(client.gui.screen()));
            check(client.gui.screen() instanceof ContainerRadialScreen && "CARRIED".equals(pendingPurpose()),
                    "With the inventory unchanged the remembered wheel is drawn before the server answers");
            return (ContainerRadialScreen) client.gui.screen();
        });
        context.waitFor(client -> pendingPurpose() == null, 100);
        context.waitTicks(2);
        return drawn;
    }

    private ContainerRadialScreen openCarried(ClientGameTestContext context) {
        return openCarried(context, new boolean[1]);
    }

    /** Chooses Carried containers on wheel 1; {@code drawnBeforeAnswer} says whether the wheel came before the list did. */
    private ContainerRadialScreen openCarried(ClientGameTestContext context, boolean[] drawnBeforeAnswer) {
        selectSlotWithoutWaiting(context, CARRIED_SLOT);
        context.waitFor(client -> {
            if (!(client.gui.screen() instanceof ContainerRadialScreen)) return false;
            drawnBeforeAnswer[0] = "CARRIED".equals(pendingPurpose());
            return true;
        }, 100);
        return awaitRadial(context);
    }

    private static ContainerRadialScreen awaitRadial(ClientGameTestContext context) {
        context.waitFor(client -> client.gui.screen() instanceof ContainerRadialScreen && pendingPurpose() == null, 100);
        context.waitTicks(2);
        return context.computeOnClient(client -> (ContainerRadialScreen) client.gui.screen());
    }

    private static String pendingPurpose() {
        try {
            Field field = ContainerRequests.class.getDeclaredField("pending");
            field.setAccessible(true);
            Object pending = field.get(null);
            if (pending == null) return null;
            Method purpose = pending.getClass().getDeclaredMethod("purpose");
            purpose.setAccessible(true);
            return purpose.invoke(pending).toString();
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot read the pending request", failure);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<ContainerProtocol.Entry> cachedEntries() {
        try {
            Field cacheField = ContainerRequests.class.getDeclaredField("carriedCache");
            cacheField.setAccessible(true);
            Object cache = cacheField.get(null);
            Field entries = cache.getClass().getDeclaredField("entries");
            entries.setAccessible(true);
            return (List<ContainerProtocol.Entry>) entries.get(cache);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot read the remembered list", failure);
        }
    }

    private static List<List<ContainerProtocol.Step>> paths(List<ContainerProtocol.Entry> entries) {
        return entries.stream().map(ContainerProtocol.Entry::path).toList();
    }

    private static List<String> describe(List<ContainerProtocol.Entry> entries) {
        return entries.stream().map(entry -> entry.display().getHoverName().getString() + " " + entry.path()).toList();
    }

    /** A screenshot without the join notices the game shows in the corner. */
    private static void picture(ClientGameTestContext context, String name) {
        context.runOnClient(client -> client.gui.toastManager().clear());
        context.waitTick();
        context.takeScreenshot(name);
    }

    private static void command(ClientGameTestContext context, String text) {
        context.runOnClient(client -> client.player.connection.sendCommand(text));
    }

    private static void openWheel(ClientGameTestContext context) {
        context.getInput().holdKey(InputConstants.KEY_G);
        context.waitFor(client -> client.gui.screen() instanceof WheelScreen, 40);
        context.waitTicks(2);
    }

    private static void pointAtSlot(ClientGameTestContext context, int slot) {
        double[] position = context.computeOnClient(client -> {
            WheelScreen screen = (WheelScreen) client.gui.screen();
            double angle = RadialGeometry.angle(slot, screen.slotCount());
            double x = screen.centerX() + Math.cos(angle) * screen.radius() * 0.76;
            double y = screen.centerY() + Math.sin(angle) * screen.radius() * 0.76;
            return new double[] {x * client.getWindow().getScreenWidth() / screen.width, y * client.getWindow().getScreenHeight() / screen.height};
        });
        context.getInput().setCursorPos(position[0], position[1]);
        context.waitTicks(2);
    }

    /** Holds G, points at a slot of wheel 1 and releases, as a player does in Hold mode. */
    private static void selectSlot(ClientGameTestContext context, int slot) {
        selectSlotWithoutWaiting(context, slot);
        context.waitTicks(3);
    }

    private static void selectSlotWithoutWaiting(ClientGameTestContext context, int slot) {
        openWheel(context);
        pointAtSlot(context, slot);
        context.getInput().releaseKey(InputConstants.KEY_G);
    }

    private static void pointAt(ClientGameTestContext context, ContainerRadialScreen radial, int sector) {
        double[] position = context.computeOnClient(client -> {
            int radius = intField(radial, "radius");
            int count = Math.min(12, entries(radial).size() - intField(radial, "page") * 12);
            double angle = RadialGeometry.angle(sector, count);
            double x = radial.centerX() + Math.cos(angle) * radius * 0.75;
            double y = radial.centerY() + Math.sin(angle) * radius * 0.75;
            return new double[] {x * client.getWindow().getScreenWidth() / radial.width, y * client.getWindow().getScreenHeight() / radial.height};
        });
        context.getInput().setCursorPos(position[0], position[1]);
        context.waitTicks(2);
    }

    private static void join(ClientGameTestContext context, String address) {
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
                new ServerData("Hotkey Wheel QA", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.level != null && client.player != null && client.gui.screen() == null, 1200);
        context.waitTicks(20);
    }

    private static void leave(ClientGameTestContext context) {
        context.runOnClient(CarriedContainersClientTest::leaveNow);
        context.waitFor(client -> client.level == null, 600);
        context.waitTicks(10);
        context.setScreen(TitleScreen::new);
    }

    private static void leaveNow(Minecraft client) {
        client.level.disconnect(Component.literal("Hotkey Wheel QA finished"));
        client.disconnectWithSavingScreen();
    }

    @SuppressWarnings("unchecked")
    private static List<ContainerProtocol.Entry> entries(ContainerRadialScreen radial) {
        try {
            Field field = ContainerRadialScreen.class.getDeclaredField("entries");
            field.setAccessible(true);
            return (List<ContainerProtocol.Entry>) field.get(radial);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot read the wheel's entries", failure);
        }
    }

    private static String itemId(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).getPath();
    }

    private static int intField(Object owner, String name) {
        try {
            Field field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.getInt(owner);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot read " + name, failure);
        }
    }

    private static String overlay(Minecraft client) {
        try {
            Field field = Hud.class.getDeclaredField("overlayMessageString");
            field.setAccessible(true);
            Component message = (Component) field.get(client.gui.hud);
            return message == null ? "" : message.getString();
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot read the overlay message", failure);
        }
    }

    private static void clearOverlay(Minecraft client) {
        try {
            Field field = Hud.class.getDeclaredField("overlayMessageString");
            field.setAccessible(true);
            field.set(client.gui.hud, null);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot clear the overlay message", failure);
        }
    }
}
