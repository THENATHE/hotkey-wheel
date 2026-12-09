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
import io.netty.buffer.Unpooled;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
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
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * Open ender chest and the three shulker box wheels against real dedicated servers in separate processes: one
 * with Vanilla+ Features (wheel.qa.server) and one without it (wheel.qa.plain_server), joined in separate passes.
 * The profile decides whether Vanilla+ Features is also on this client, which makes the two mods share the
 * protocol's payload types.
 */
public final class ContainerActionsTest implements FabricClientGameTest {
    private static final int SHULKER_SLOT = 0;
    private static final int ENDER_CHEST_SLOT = 1;
    private static final int INVENTORY_SHULKER_SLOT = 2;
    private static final int ENDER_CHEST_SHULKER_SLOT = 3;
    private static final int INVENTORY_SLOT = 4;
    private static final int MARKER_GOLD = 0xF1C56C;
    private static final int LABEL_TEXT = 0xE6E8EA;
    private static final String NEEDS_SERVER = "needs Vanilla+ Features on the server";
    private static final String CARRY_HINT = " Carry an ender chest to reach the boxes inside it.";
    // A box's place, its colour and the name it is given; a null name keeps the item's own name.
    private record Box(int container, int index, String color, String name) {
        ContainerProtocol.Step step() { return new ContainerProtocol.Step(container, index); }

        String target() {
            if (container == ContainerProtocol.CONTAINER_ENDER_CHEST) return "enderchest." + index;
            if (index == 40) return "weapon.offhand";
            return index < 9 ? "hotbar." + index : "inventory." + (index - 9);
        }
    }

    // Names that sort differently from the slots they are in, and "Food" in the main inventory, the hotbar, the
    // offhand and the ender chest. The Tools box holds an ender chest.
    private static final List<Box> BOXES = List.of(
            new Box(0, 0, "purple", "Tools"),
            new Box(0, 1, "white", "Zebra"),
            new Box(0, 2, "orange", "apple"),
            new Box(0, 3, "magenta", "Food"),
            new Box(0, 5, "light_blue", "Food"),
            new Box(0, 9, "yellow", "Food"),
            new Box(0, 14, "cyan", null),
            new Box(0, 22, "lime", "Banana"),
            new Box(0, 35, "pink", "Food"),
            new Box(0, 40, "gray", "Food"),
            new Box(1, 0, "red", "Food"),
            new Box(1, 1, "green", "Cherries"),
            new Box(1, 3, "brown", "Food"),
            new Box(1, 5, "blue", null),
            new Box(1, 26, "black", "Zebra"));
    private static final String TOOLS_CONTENTS = "minecraft:container=[{slot:0,item:{id:\"minecraft:ender_chest\",count:1}}]";
    private static final int BUNDLE_SLOT = 4;
    private static final int DIRECT_ENDER_CHEST_SLOT = 8;
    // A to Z without regard to case, then the inventory screen's reading order: the three main rows, the hotbar,
    // the offhand, then the ender chest.
    private static final List<List<Integer>> SORTED = List.of(
            List.of(0, 2), List.of(0, 22), List.of(1, 5), List.of(1, 1), List.of(0, 14),
            List.of(0, 9), List.of(0, 35), List.of(0, 3), List.of(0, 5), List.of(0, 40), List.of(1, 0), List.of(1, 3),
            List.of(0, 0), List.of(0, 1), List.of(1, 26));
    private static final String UPGRADED_RELEASE = "1.2.1+26.3";

    private final List<String> checks = new ArrayList<>();
    private final Map<String, Object> report = new LinkedHashMap<>();
    // Sets the fixture up: typed by the player on a dedicated server, run by the integrated server in singleplayer.
    private Consumer<String> command;

    private void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks.add(description);
    }

    private static ContainerProtocol.Step step(int container, int index) {
        return new ContainerProtocol.Step(container, index);
    }

    private static List<List<ContainerProtocol.Step>> paths(List<List<Integer>> places) {
        return places.stream().map(place -> List.of(step(place.get(0), place.get(1)))).toList();
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        report.put("checks", checks);
        boolean sharedTypes = FabricLoader.getInstance().isModLoaded("vanilla_plus_features");
        report.put("vanilla_plus_features_on_client", sharedTypes);
        report.put("sorted_on_client", FabricLoader.getInstance().isModLoaded("sorted"));
        report.put("vanilla_plus_features_server_version", System.getProperty("wheel.qa.vanilla_plus.version", ""));
        WheelConfig[] original = {null};
        try {
            context.getInput().resizeWindow(1280, 800);
            context.runOnClient(client -> {
                original[0] = WheelConfig.get().copy();
                client.options.guiScale().set(2);
                client.options.pauseOnLostFocus = false;
                fixture(client);
            });
            // Only one QA server runs at a time, so each pass of this profile joins the one that is up.
            String plain = System.getProperty("wheel.qa.plain_server", "");
            String vanillaPlus = System.getProperty("wheel.qa.server", "");
            report.put("servers", Map.of("plain", plain, "vanilla_plus_features", vanillaPlus));
            if (!plain.isBlank()) withoutVanillaPlus(context, plain);
            if (!vanillaPlus.isBlank()) withVanillaPlus(context, vanillaPlus, sharedTypes);
            if (plain.isBlank() && vanillaPlus.isBlank()) {
                // With no server given, Vanilla+ Features on this client also runs in the singleplayer world.
                check(sharedTypes, "The singleplayer pass needs Vanilla+ Features on this client");
                singleplayer(context);
            }
            report.put("passed", true);
        } catch (Throwable failure) {
            report.put("passed", false);
            report.put("failure", failure.toString());
            throw new AssertionError("Hotkey Wheel container actions QA", failure);
        } finally {
            try {
                context.runOnClient(client -> {
                    if (client.level != null) leaveNow(client);
                    if (original[0] != null && !WheelConfig.save(original[0])) throw new AssertionError("Cannot restore the configuration");
                });
            } finally {
                try {
                    Files.writeString(Path.of(System.getProperty("wheel.qa.root"), "container-actions-results.json"),
                            new GsonBuilder().setPrettyPrinting().create().toJson(report));
                } catch (IOException failure) { throw new RuntimeException(failure); }
            }
        }
    }

    /** Wheel 1 on G: Shulker boxes, Open ender chest, the inventory's and the ender chest's boxes, then the inventory. */
    private void fixture(Minecraft client) {
        WheelConfig configuration = new WheelConfig();
        configuration.wheelCount = 1;
        List<WheelConfig.Entry> entries = configuration.wheels.get(0).entries;
        entries.clear();
        entries.add(slot(WheelActions.OPEN_SHULKER_BOX, "minecraft:shulker_box"));
        entries.add(slot(WheelActions.OPEN_ENDER_CHEST, "minecraft:ender_chest"));
        entries.add(slot(WheelActions.OPEN_INVENTORY_SHULKER_BOX, "minecraft:white_shulker_box"));
        entries.add(slot(WheelActions.OPEN_ENDER_CHEST_SHULKER_BOX, "minecraft:black_shulker_box"));
        entries.add(slot("key.inventory", "minecraft:chest"));
        InputConstants.Key[] keys = {key(InputConstants.KEY_G), InputConstants.UNKNOWN, InputConstants.UNKNOWN,
                key(InputConstants.KEY_TAB), InputConstants.UNKNOWN, key(InputConstants.KEY_U)};
        for (KeyMapping mapping : client.options.keyMappings) {
            if (!mapping.getName().startsWith("key.hotkey_wheel.") && mapping.matches(keys[0])) mapping.setKey(InputConstants.UNKNOWN);
        }
        KeyMapping.resetMapping();
        String error = WheelBindings.save(configuration, keys);
        check(error.isEmpty(), "The container fixture saves" + (error.isEmpty() ? "" : ": " + error));
    }

    private static WheelConfig.Entry slot(String control, String icon) {
        WheelConfig.Entry entry = new WheelConfig.Entry();
        entry.control = control;
        entry.icon = icon;
        return entry;
    }

    private static InputConstants.Key key(int code) { return InputConstants.Type.KEYBOARD.getOrCreate(code); }

    /** A server without Vanilla+ Features: every action stays in its slot, unavailable, and says why. */
    private void withoutVanillaPlus(ClientGameTestContext context, String address) {
        join(context, address);
        context.waitTicks(40);
        context.runOnClient(client -> {
            for (ContainerRequests.Scope scope : ContainerRequests.Scope.values()) {
                check(NEEDS_SERVER.equals(ContainerRequests.chooserUnavailable(scope)),
                        "Without Vanilla+ Features on the server " + scope.title() + " is unavailable: " + ContainerRequests.chooserUnavailable(scope));
            }
            check(NEEDS_SERVER.equals(ContainerRequests.enderChestUnavailable()), "Open ender chest is unavailable there too");
            check(HotkeyWheelClient.controlLabel(WheelActions.OPEN_SHULKER_BOX).equals("Shulker boxes (" + NEEDS_SERVER + ")")
                            && HotkeyWheelClient.controlLabel(WheelActions.OPEN_INVENTORY_SHULKER_BOX).equals("Shulker boxes in the inventory (" + NEEDS_SERVER + ")")
                            && HotkeyWheelClient.controlLabel(WheelActions.OPEN_ENDER_CHEST_SHULKER_BOX).equals("Shulker boxes in the ender chest (" + NEEDS_SERVER + ")")
                            && HotkeyWheelClient.controlLabel(WheelActions.OPEN_ENDER_CHEST).equals("Open ender chest (" + NEEDS_SERVER + ")"),
                    "Their slots are labelled with the reason");
            check(containerActions().stream().noneMatch(HotkeyWheelClient::controlAvailable), "Their slots show as unavailable on the wheel");
            for (String control : containerActions()) {
                WheelActions.Choice choice = WheelActions.choices().stream()
                        .filter(candidate -> candidate.control().equals(control)).findFirst().orElseThrow();
                check(choice.note().equals(NEEDS_SERVER), "The control chooser lists " + choice.name() + " with the reason");
            }
        });
        openWheel(context);
        Path unavailable = context.takeScreenshot("containers-unavailable-wheel");
        context.runOnClient(client -> {
            int[] marks = markerPixels(client, unavailable);
            report.put("unavailable_marker_pixels", marks);
            check(marks[SHULKER_SLOT] == 0 && marks[INVENTORY_SHULKER_SLOT] == 0 && marks[ENDER_CHEST_SHULKER_SLOT] == 0,
                    "Unavailable shulker box wheels draw the unavailable mark, not the » marker: " + java.util.Arrays.toString(marks));
        });
        context.getInput().releaseKey(InputConstants.KEY_G);
        context.waitTicks(5);
        String[] titles = {"Shulker boxes", "Open ender chest", "Shulker boxes in the inventory", "Shulker boxes in the ender chest"};
        for (int slot = 0; slot < 4; slot++) {
            int chosen = slot;
            context.runOnClient(ContainerActionsTest::clearOverlay);
            selectSlot(context, slot);
            context.waitTicks(10);
            context.runOnClient(client -> {
                check(client.gui.screen() == null, "Choosing " + titles[chosen] + " on that server opens nothing");
                check(overlay(client).equals(titles[chosen] + ": " + NEEDS_SERVER + "."), "It says why above the hotbar: " + overlay(client));
            });
        }
        leave(context);
    }

    private static List<String> containerActions() {
        return List.of(WheelActions.OPEN_SHULKER_BOX, WheelActions.OPEN_ENDER_CHEST, WheelActions.OPEN_INVENTORY_SHULKER_BOX,
                WheelActions.OPEN_ENDER_CHEST_SHULKER_BOX);
    }

    private void singleplayer(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksDownload();
            command = text -> world.getServer().runCommand("execute as @a at @s run " + text);
            context.waitTicks(20);
            report.put("singleplayer", true);
            withVanillaPlusJoined(context, true);
        }
    }

    private void withVanillaPlus(ClientGameTestContext context, String address, boolean sharedTypes) {
        join(context, address);
        command = text -> context.runOnClient(client -> client.player.connection.sendCommand(text));
        withVanillaPlusJoined(context, sharedTypes);
        leave(context);
    }

    private void withVanillaPlusJoined(ClientGameTestContext context, boolean sharedTypes) {
        context.waitFor(client -> ContainerRequests.chooserUnavailable(ContainerRequests.Scope.EVERYWHERE) == null, 200);
        context.runOnClient(client -> {
            for (ContainerRequests.Scope scope : ContainerRequests.Scope.values()) {
                check(ContainerRequests.chooserUnavailable(scope) == null, "With Vanilla+ Features on the server " + scope.title()
                        + " becomes available after its hello" + (sharedTypes ? ", with Vanilla+ Features also on this client" : ""));
            }
            check(ContainerRequests.enderChestUnavailable() == null, "Open ender chest becomes available too");
            check(HotkeyWheelClient.controlLabel(WheelActions.OPEN_SHULKER_BOX).equals("Shulker boxes")
                            && HotkeyWheelClient.controlLabel(WheelActions.OPEN_INVENTORY_SHULKER_BOX).equals("Shulker boxes in the inventory")
                            && HotkeyWheelClient.controlLabel(WheelActions.OPEN_ENDER_CHEST_SHULKER_BOX).equals("Shulker boxes in the ender chest"),
                    "The slots drop their reason");
            List<String> notes = WheelActions.choices().stream().filter(choice -> WheelActions.opensWheel(choice.control()))
                    .map(WheelActions.Choice::note).toList();
            // The three shulker box wheels and, since 1.5.0, Carried containers.
            check(notes.size() == 4 && notes.stream().allMatch("opens a wheel of them"::equals),
                    "The control chooser says each shulker box action opens a wheel of them");
        });
        if (sharedTypes) {
            // Vanilla+ Features' own client must still hear the server: its tooltip hint only shows after the hello.
            context.runOnClient(client -> {
                String hint = Component.translatable("vanilla_plus_features.tooltip.open").getString();
                ItemStack box = new ItemStack(Items.SHULKER_BOX);
                List<String> lines = box.getTooltipLines(Item.TooltipContext.of(client.level), client.player, TooltipFlag.NORMAL)
                        .stream().map(Component::getString).toList();
                report.put("shulker_tooltip_with_vanilla_plus_client", lines);
                check(lines.contains(hint), "Vanilla+ Features' own client still receives the server's hello (its tooltip hint shows)");
            });
        }
        setUpInventory(context);
        markers(context);
        upgradedSettings(context);
        listing(context);
        openEach(context, ContainerRequests.Scope.EVERYWHERE, SHULKER_SLOT, paths(SORTED));
        openEach(context, ContainerRequests.Scope.INVENTORY, INVENTORY_SHULKER_SLOT,
                paths(SORTED.stream().filter(place -> place.get(0) == 0).toList()));
        openEach(context, ContainerRequests.Scope.ENDER_CHEST, ENDER_CHEST_SHULKER_SLOT,
                paths(SORTED.stream().filter(place -> place.get(0) == 1).toList()));
        openEnderChestAction(context);
        closesOnChange(context);
        staleEntry(context);
        nothingToOpen(context);
        payloadSize(context);
    }

    private static String boxItem(Box box) {
        List<String> components = new ArrayList<>();
        if (box.name() != null) components.add("minecraft:custom_name=\"" + box.name() + "\"");
        if (box.container() == 0 && box.index() == 0) components.add(TOOLS_CONTENTS);
        String item = "minecraft:" + box.color() + "_shulker_box";
        return components.isEmpty() ? item : item + "[" + String.join(",", components) + "]";
    }

    /**
     * Fifteen shulker boxes: ten in the inventory (hotbar, main rows and offhand) and five in the ender chest, with
     * the Tools box holding an ender chest, a bundle holding another and a third ender chest carried directly.
     */
    private void setUpInventory(ClientGameTestContext context) {
        List<String> commands = new ArrayList<>(List.of("gamemode survival @s", "clear @s",
                "effect give @s minecraft:resistance infinite 4 true"));
        for (int slot = 0; slot < 27; slot++) commands.add("item replace entity @s enderchest." + slot + " with minecraft:air");
        for (Box box : BOXES) commands.add("item replace entity @s " + box.target() + " with " + boxItem(box));
        commands.add("item replace entity @s hotbar." + BUNDLE_SLOT + " with minecraft:bundle[minecraft:bundle_contents=[{id:\"minecraft:ender_chest\",count:1}]]");
        commands.add("item replace entity @s hotbar." + DIRECT_ENDER_CHEST_SLOT + " with minecraft:ender_chest");
        for (String command : commands) {
            this.command.accept(command);
            context.waitTick();
        }
        context.waitFor(client -> client.player.getInventory().getItem(DIRECT_ENDER_CHEST_SLOT).is(Items.ENDER_CHEST), 100);
        context.waitTicks(10);
        context.runOnClient(client -> check(itemId(client.player.getInventory().getItem(0)).equals("purple_shulker_box")
                && client.player.getInventory().getItem(40).getHoverName().getString().equals("Food")
                && client.player.getInventory().getItem(BUNDLE_SLOT).is(Items.BUNDLE), "The inventory fixture arrives"));
    }

    /** The three shulker box wheels are marked with » like folders; Open ender chest and the inventory are not. */
    private void markers(ClientGameTestContext context) {
        openWheel(context);
        Path wheel = context.takeScreenshot("containers-wheel-markers");
        context.runOnClient(client -> {
            int[] marks = markerPixels(client, wheel);
            report.put("marker_pixels", marks);
            check(marks[SHULKER_SLOT] >= 8 && marks[INVENTORY_SHULKER_SLOT] >= 8 && marks[ENDER_CHEST_SHULKER_SLOT] >= 8,
                    "The three shulker box wheels draw the » marker: " + java.util.Arrays.toString(marks));
            check(marks[ENDER_CHEST_SLOT] == 0 && marks[INVENTORY_SLOT] == 0, "Open ender chest and the inventory slot have no marker");
        });
        int[][] spans = new int[3][];
        int[] slots = {SHULKER_SLOT, INVENTORY_SHULKER_SLOT, ENDER_CHEST_SLOT};
        for (int index = 0; index < slots.length; index++) {
            pointAtSlot(context, slots[index]);
            Path hovered = context.takeScreenshot("containers-wheel-hover-" + slots[index]);
            int slot = slots[index];
            spans[index] = context.computeOnClient(client -> labelSpan(client, hovered, slot));
        }
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.getInput().releaseKey(InputConstants.KEY_G);
        context.waitTicks(5);
        context.runOnClient(client -> {
            report.put("hovered_label_spans", List.of(spans[0], spans[1], spans[2]));
            var font = client.font;
            String[] names = {"Shulker boxes", "Shulker boxes in the inventory", "Open ender chest"};
            for (int index = 0; index < 3; index++) {
                int measured = spans[index][1];
                int withMarker = font.width(names[index] + " »");
                int plain = font.width(names[index]);
                report.put("hovered_label_" + index, Map.of("measured", measured, "with_marker", withMarker, "plain", plain));
                if (index < 2) {
                    check(Math.abs(measured - withMarker) <= 2 && Math.abs(measured - plain) > 4,
                            "The hovered " + names[index] + " slot is named with a trailing » (" + measured + " of " + withMarker + " pixels)");
                } else {
                    check(Math.abs(measured - plain) <= 2, "The hovered Open ender chest slot has no » (" + measured + " of " + plain + " pixels)");
                }
            }
        });
        context.waitTicks(10);
    }

    /** Gold pixels where the » marker would be drawn beside each slot's icon, with the cursor in the centre. */
    private static int[] markerPixels(Minecraft client, Path screenshot) {
        WheelScreen screen = (WheelScreen) client.gui.screen();
        try {
            BufferedImage image = ImageIO.read(screenshot.toFile());
            double scale = (double) image.getWidth() / screen.width;
            int[] counts = new int[screen.slotCount()];
            for (int slot = 0; slot < counts.length; slot++) {
                double angle = RadialGeometry.angle(slot, counts.length);
                int x = screen.centerX() + (int) Math.round(Math.cos(angle) * screen.radius() * 0.73);
                int y = screen.centerY() + (int) Math.round(Math.sin(angle) * screen.radius() * 0.73);
                counts[slot] = matching(image, scale, x + 5, y + 2, x + 5 + client.font.width("»"), y + 11, MARKER_GOLD, 30);
            }
            return counts;
        } catch (IOException failure) {
            throw new AssertionError("Cannot read " + screenshot, failure);
        }
    }

    /** The left edge and width, in GUI pixels, of the hovered slot's name under the wheel. */
    private static int[] labelSpan(Minecraft client, Path screenshot, int slot) {
        WheelScreen screen = (WheelScreen) client.gui.screen();
        try {
            BufferedImage image = ImageIO.read(screenshot.toFile());
            double scale = (double) image.getWidth() / screen.width;
            int top = (int) Math.floor((screen.centerY() + screen.radius() + RadialGeometry.NAME_OFFSET) * scale);
            int bottom = (int) Math.ceil((screen.centerY() + screen.radius() + RadialGeometry.NAME_OFFSET + 8) * scale);
            int left = Integer.MAX_VALUE;
            int right = -1;
            for (int y = top; y < bottom && y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    if (close(image.getRGB(x, y), LABEL_TEXT, 20)) {
                        left = Math.min(left, x);
                        right = Math.max(right, x);
                    }
                }
            }
            if (right < 0) throw new AssertionError("No name under the wheel for slot " + slot);
            // A glyph's advance includes one pixel of spacing after it, which Font.width counts.
            return new int[] {(int) Math.round(left / scale), (int) Math.round((right - left + 1) / scale) + 1};
        } catch (IOException failure) {
            throw new AssertionError("Cannot read " + screenshot, failure);
        }
    }

    private static boolean close(int pixel, int rgb, int tolerance) {
        return Math.abs((pixel >> 16 & 0xff) - (rgb >> 16 & 0xff)) <= tolerance
                && Math.abs((pixel >> 8 & 0xff) - (rgb >> 8 & 0xff)) <= tolerance
                && Math.abs((pixel & 0xff) - (rgb & 0xff)) <= tolerance;
    }

    private static int matching(BufferedImage image, double scale, int left, int top, int right, int bottom, int rgb, int tolerance) {
        int count = 0;
        for (int y = (int) Math.floor(top * scale); y < (int) Math.ceil(bottom * scale); y++) {
            for (int x = (int) Math.floor(left * scale); x < (int) Math.ceil(right * scale); x++) {
                if (x < 0 || y < 0 || x >= image.getWidth() || y >= image.getHeight()) continue;
                if (close(image.getRGB(x, y), rgb, tolerance)) count++;
            }
        }
        return count;
    }

    /**
     * The settings file the 1.2.1 JAR itself wrote (UpgradeSourceTest), with Open shulker box… in its first slot:
     * it loads, and the slot opens the Shulker boxes wheel.
     */
    private void upgradedSettings(ClientGameTestContext context) {
        String folder = System.getProperty("wheel.qa.upgrade", "");
        check(!folder.isBlank(), "The settings written by the " + UPGRADED_RELEASE + " JAR are given to this pass");
        Path written = Path.of(folder, "settings-" + UPGRADED_RELEASE + ".json");
        check(Files.isRegularFile(written), "The " + UPGRADED_RELEASE + " settings file is present: " + written);
        context.runOnClient(client -> {
            String text = read(written);
            check(text.contains("\"" + WheelActions.OPEN_SHULKER_BOX + "\""), "The " + UPGRADED_RELEASE + " file has the old Open shulker box… slot");
            // As 1.2.1 left things: Unbind normal key had removed F5 from Toggle Perspective.
            client.options.keyTogglePerspective.setKey(InputConstants.UNKNOWN);
            KeyMapping.resetMapping();
            write(WheelConfig.path(), text);
            WheelConfig.load();
            check(WheelConfig.get().wheels.get(0).entries.get(0).control.equals(WheelActions.OPEN_SHULKER_BOX),
                    "The " + UPGRADED_RELEASE + " settings load with the slot unchanged");
            report.put("upgraded_settings", written.toString());
        });
        ContainerRadialScreen radial = openChooser(context, SHULKER_SLOT);
        context.runOnClient(client -> {
            check(radial.getTitle().getString().equals("Shulker boxes"), "The 1.2.1 slot opens the Shulker boxes wheel: " + radial.getTitle().getString());
            check(entries(radial).stream().map(ContainerProtocol.Entry::path).toList().equals(paths(SORTED)),
                    "It lists every shulker box in the new order");
            radial.onClose();
            KeyMapping perspective = client.options.keyTogglePerspective;
            perspective.setKey(perspective.getDefaultKey());
            KeyMapping.resetMapping();
            fixture(client);
        });
        context.waitTicks(25);
    }

    private void listing(ClientGameTestContext context) {
        ContainerRadialScreen radial = openChooser(context, SHULKER_SLOT);
        context.takeScreenshot("containers-chooser-page-1");
        context.runOnClient(client -> {
            List<ContainerProtocol.Entry> entries = entries(radial);
            List<List<ContainerProtocol.Step>> listed = entries.stream().map(ContainerProtocol.Entry::path).toList();
            report.put("listed", entries.stream().map(entry -> entry.display().getHoverName().getString() + " " + entry.path()).toList());
            check(entries.stream().allMatch(entry -> entry.kind() == ContainerProtocol.KIND_SHULKER_BOX),
                    "Shulker boxes lists only shulker boxes, none of the three ender chests");
            check(listed.equals(paths(SORTED)), "Boxes come A to Z by name, then in the inventory screen's reading order: " + report.get("listed"));
            check(radial.getTitle().getString().equals("Shulker boxes"), "The wheel is titled Shulker boxes");
            check(radial.pageCount() == 2 && visibleCount(radial) == 12, "15 boxes make two pages, twelve on the first");
            check(itemId(entries.get(0).display()).equals("orange_shulker_box") && entries.get(13).display().getHoverName().getString().equals("Zebra"),
                    "Each entry carries its item and name for drawing");
            Map<List<ContainerProtocol.Step>, String> places = new LinkedHashMap<>();
            places.put(List.of(step(0, 22)), "Inventory row 2, slot 5");
            places.put(List.of(step(0, 9)), "Inventory row 1, slot 1");
            places.put(List.of(step(0, 35)), "Inventory row 3, slot 9");
            places.put(List.of(step(0, 3)), "Hotbar slot 4");
            places.put(List.of(step(0, 40)), "Offhand");
            places.put(List.of(step(1, 0)), "Ender chest row 1, slot 1");
            places.put(List.of(step(1, 26)), "Ender chest row 3, slot 9");
            places.put(List.of(step(0, 0), step(3, 0)), "Inventory › Shulker box");
            places.forEach((path, expected) -> check(location(path).equals(expected), "A box at " + path + " is named " + expected + ": " + location(path)));
        });
        // The first Food box, named by its place.
        pointAt(context, radial, 5);
        context.takeScreenshot("containers-chooser-hover-food");
        context.getInput().pressKey(InputConstants.KEY_TAB);
        context.waitTicks(3);
        context.takeScreenshot("containers-chooser-page-2");
        context.runOnClient(client -> check(page(radial) == 1 && visibleCount(radial) == 3, "The cycle key turns to the second page of three"));
        context.getInput().scroll(1);
        context.waitTicks(2);
        context.runOnClient(client -> check(page(radial) == 0, "Scrolling turns back to the first page"));
        context.getInput().pressKey(InputConstants.KEY_RIGHT);
        context.waitTicks(2);
        context.runOnClient(client -> check(page(radial) == 1, "The right arrow turns the page"));
        context.getInput().pressKey(InputConstants.KEY_LEFT);
        context.waitTicks(2);
        context.runOnClient(client -> check(page(radial) == 0, "The left arrow turns it back"));
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        context.waitTicks(3);
        context.runOnClient(client -> check(client.gui.screen() == null, "Escape closes the chooser"));
        context.waitTicks(25);
    }

    /** Opens every box a scope lists through its own wheel and checks the screen that comes back. */
    private void openEach(ClientGameTestContext context, ContainerRequests.Scope scope, int wheelSlot, List<List<ContainerProtocol.Step>> expected) {
        for (int index = 0; index < expected.size(); index++) {
            List<ContainerProtocol.Step> target = expected.get(index);
            ContainerRadialScreen radial = openChooser(context, wheelSlot);
            int position = index;
            context.runOnClient(client -> {
                check(radial.getTitle().getString().equals(scope.title()), "The wheel is titled " + scope.title());
                if (position == 0) {
                    check(entries(radial).stream().map(ContainerProtocol.Entry::path).toList().equals(expected),
                            scope.title() + " lists exactly its " + expected.size() + " boxes in order");
                }
            });
            int listedAt = context.computeOnClient(client -> entries(radial).stream().map(ContainerProtocol.Entry::path).toList().indexOf(target));
            check(listedAt == position, scope.title() + ": box " + position + " is listed again in its place");
            for (int page = 0; page < listedAt / 12; page++) {
                context.getInput().pressKey(InputConstants.KEY_TAB);
                context.waitTicks(2);
            }
            pointAt(context, radial, listedAt % 12);
            context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            context.waitFor(client -> client.gui.screen() instanceof ShulkerBoxScreen || client.gui.screen() instanceof ContainerScreen, 100);
            if (scope == ContainerRequests.Scope.EVERYWHERE && target.equals(List.of(step(0, 0)))) context.takeScreenshot("containers-opened-tools-shulker");
            context.runOnClient(client -> {
                String where = scope.title() + ": the box at " + target;
                check(client.gui.screen() instanceof ShulkerBoxScreen, where + " opens");
                if (target.equals(List.of(step(0, 0)))) {
                    check(client.player.containerMenu.getSlot(0).getItem().is(Items.ENDER_CHEST), "The Tools box opens with its own contents");
                } else if (target.getFirst().container() == ContainerProtocol.CONTAINER_ENDER_CHEST) {
                    check(client.player.containerMenu.getSlot(0).getItem().isEmpty(), "A box from the ender chest opens empty, as it was stored");
                }
                client.player.closeContainer();
            });
            // Two requests per opening; the server allows five a second and Hotkey Wheel sends at most four.
            context.waitTicks(15);
        }
    }

    /**
     * Open ender chest takes the ender chest carried straight in the hotbar over those inside the Tools box and the
     * bundle, which come first in the server's list; without it, one of those two. The server closes an opened
     * ender chest when the stack it was opened from changes, so a copy of each holder in its own slot shows which.
     */
    private void openEnderChestAction(ClientGameTestContext context) {
        openEnderChest(context, "Open ender chest opens the ender chest straight from the wheel");
        command.accept("item replace entity @s hotbar.0 from entity @s hotbar.0");
        command.accept("item replace entity @s hotbar." + BUNDLE_SLOT + " from entity @s hotbar." + BUNDLE_SLOT);
        context.waitTicks(20);
        context.runOnClient(client -> check(client.gui.screen() instanceof ContainerScreen,
                "It was not opened from the ender chest in the Tools box or the bundle: changing those leaves it open"));
        command.accept("item replace entity @s hotbar." + DIRECT_ENDER_CHEST_SLOT + " from entity @s hotbar." + DIRECT_ENDER_CHEST_SLOT);
        context.waitFor(client -> client.gui.screen() == null, 100);
        context.runOnClient(client -> check(client.gui.screen() == null,
                "It was opened from the ender chest carried directly: changing that one closes it"));
        context.waitTicks(15);

        command.accept("item replace entity @s hotbar." + DIRECT_ENDER_CHEST_SLOT + " with minecraft:air");
        context.waitFor(client -> client.player.getInventory().getItem(DIRECT_ENDER_CHEST_SLOT).isEmpty(), 100);
        context.waitTicks(5);
        openEnderChest(context, "Without one carried directly, Open ender chest opens one inside a box or bundle");
        command.accept("item replace entity @s hotbar.0 from entity @s hotbar.0");
        context.waitFor(client -> client.gui.screen() == null, 100);
        context.runOnClient(client -> check(client.gui.screen() == null,
                "Of the two, both two steps deep, it took the first listed, the one in the Tools box"));
        context.waitTicks(15);
        command.accept("item replace entity @s hotbar." + DIRECT_ENDER_CHEST_SLOT + " with minecraft:ender_chest");
        context.waitFor(client -> client.player.getInventory().getItem(DIRECT_ENDER_CHEST_SLOT).is(Items.ENDER_CHEST), 100);
        context.waitTicks(15);
    }

    private void openEnderChest(ClientGameTestContext context, String description) {
        selectSlot(context, ENDER_CHEST_SLOT);
        context.waitFor(client -> client.gui.screen() instanceof ContainerScreen, 100);
        context.runOnClient(client -> {
            check(client.gui.screen() instanceof ContainerScreen chest
                            && chest.getTitle().getString().equals(Component.translatable("container.enderchest").getString())
                            && itemId(client.player.containerMenu.getSlot(0).getItem()).equals("red_shulker_box"),
                    description);
        });
    }

    /** The chooser closes as soon as the inventory changes, since its list may no longer match. */
    private void closesOnChange(ClientGameTestContext context) {
        openChooser(context, SHULKER_SLOT);
        command.accept("give @s minecraft:stone 1");
        context.waitFor(client -> !(client.gui.screen() instanceof ContainerRadialScreen), 100);
        context.runOnClient(client -> check(client.gui.screen() == null, "The chooser closes when the inventory changes"));
        command.accept("clear @s minecraft:stone");
        context.waitTicks(15);
        openChooser(context, INVENTORY_SHULKER_SLOT);
        // Moving a box within the inventory, as a player would with the inventory screen.
        command.accept("item replace entity @s inventory.20 from entity @s hotbar.1");
        context.waitFor(client -> !(client.gui.screen() instanceof ContainerRadialScreen), 100);
        context.runOnClient(client -> check(client.gui.screen() == null, "The chooser closes when an item is copied into another slot"));
        command.accept("item replace entity @s inventory.20 with minecraft:air");
        context.waitTicks(25);
    }

    /**
     * A box moved where this client cannot see it, inside the ender chest: the open chooser still lists it at its old
     * place, the server refuses it as stale, the player is told, and a new chooser finds it at the new place.
     */
    private void staleEntry(ClientGameTestContext context) {
        ContainerRadialScreen radial = openChooser(context, ENDER_CHEST_SHULKER_SLOT);
        command.accept("item replace entity @s enderchest.20 from entity @s enderchest.0");
        command.accept("item replace entity @s enderchest.0 with minecraft:air");
        context.waitTicks(20);
        check(context.computeOnClient(client -> client.gui.screen() == radial),
                "A change inside the ender chest, which the client cannot see, leaves the chooser open");
        int red = context.computeOnClient(client -> entries(radial).stream().map(ContainerProtocol.Entry::path).toList()
                .indexOf(List.of(step(1, 0))));
        check(red >= 0, "The chooser still lists the moved box at its old place");
        pointAt(context, radial, red % 12);
        context.runOnClient(ContainerActionsTest::clearOverlay);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitFor(client -> !overlay(client).isEmpty(), 100);
        context.waitTicks(10);
        context.runOnClient(client -> {
            report.put("stale_message", overlay(client));
            check(client.gui.screen() == null, "The server refuses the moved box and nothing opens");
            check(!overlay(client).isEmpty(), "The player is told the box moved: " + overlay(client));
        });
        context.waitTicks(25);
        ContainerRadialScreen fresh = openChooser(context, ENDER_CHEST_SHULKER_SLOT);
        context.runOnClient(client -> {
            List<List<ContainerProtocol.Step>> paths = entries(fresh).stream().map(ContainerProtocol.Entry::path).toList();
            check(paths.equals(List.of(List.of(step(1, 5)), List.of(step(1, 1)), List.of(step(1, 3)), List.of(step(1, 20)), List.of(step(1, 26)))),
                    "A new chooser lists the box at its new place, still A to Z and then by slot: " + paths);
            fresh.onClose();
        });
        context.waitTicks(25);
    }

    private void nothingToOpen(ClientGameTestContext context) {
        // Boxes in the inventory and the ender chest, but no ender chest carried: the server leaves the ender chest out.
        command.accept("item replace entity @s hotbar." + DIRECT_ENDER_CHEST_SLOT + " with minecraft:air");
        command.accept("item replace entity @s hotbar." + BUNDLE_SLOT + " with minecraft:air");
        command.accept("item replace entity @s hotbar.0 with minecraft:purple_shulker_box[minecraft:custom_name=\"Tools\"]");
        context.waitFor(client -> client.player.getInventory().getItem(BUNDLE_SLOT).isEmpty()
                && client.player.getInventory().getItem(DIRECT_ENDER_CHEST_SLOT).isEmpty(), 100);
        context.waitTicks(25);
        ContainerRadialScreen inventoryOnly = openChooser(context, SHULKER_SLOT);
        context.runOnClient(client -> {
            check(entries(inventoryOnly).stream().map(ContainerProtocol.Entry::path).toList()
                            .equals(paths(SORTED.stream().filter(place -> place.get(0) == 0).toList())),
                    "Without an ender chest carried, Shulker boxes lists only the inventory's boxes");
            inventoryOnly.onClose();
        });
        context.waitTicks(25);
        expectNotice(context, ENDER_CHEST_SHULKER_SLOT, "No shulker boxes in the ender chest." + CARRY_HINT,
                "Shulker boxes in the ender chest without an ender chest carried says to carry one");

        command.accept("clear @s");
        for (int slot = 0; slot < 27; slot++) command.accept("item replace entity @s enderchest." + slot + " with minecraft:air");
        context.waitFor(client -> client.player.getInventory().isEmpty(), 100);
        context.waitTicks(20);
        expectNotice(context, SHULKER_SLOT, "No shulker boxes within reach." + CARRY_HINT, "With nothing carried Shulker boxes says so, and how to reach the ender chest");
        expectNotice(context, INVENTORY_SHULKER_SLOT, "No shulker boxes in the inventory.", "Shulker boxes in the inventory says so without the ender chest hint");
        expectNotice(context, ENDER_CHEST_SHULKER_SLOT, "No shulker boxes in the ender chest." + CARRY_HINT, "Shulker boxes in the ender chest says so with the hint");
        expectNotice(context, ENDER_CHEST_SLOT, "No ender chest within reach.", "Open ender chest without one says so");

        // An ender chest carried and an empty ender chest: no hint, since the ender chest was looked in.
        command.accept("item replace entity @s hotbar.0 with minecraft:ender_chest");
        context.waitFor(client -> client.player.getInventory().getItem(0).is(Items.ENDER_CHEST), 100);
        context.waitTicks(20);
        expectNotice(context, SHULKER_SLOT, "No shulker boxes within reach.", "With an ender chest carried and no boxes anywhere, no hint is added");
        expectNotice(context, ENDER_CHEST_SHULKER_SLOT, "No shulker boxes in the ender chest.", "The ender chest's wheel says it has no boxes, without the hint");
    }

    private void expectNotice(ClientGameTestContext context, int slot, String expected, String description) {
        context.runOnClient(ContainerActionsTest::clearOverlay);
        selectSlot(context, slot);
        context.waitFor(client -> !overlay(client).isEmpty(), 100);
        context.runOnClient(client -> check(client.gui.screen() == null && overlay(client).equals(expected), description + ": " + overlay(client)));
        context.waitTicks(25);
    }

    /**
     * Nine boxes, each full of written books and enchanted swords, listed by the inventory's wheel. The list payload
     * is written again with the protocol's own codec from what the client received, which gives its size on the
     * wire (Fabric's channel name and the packet framing come on top). Vanilla+ Features 1.1.1 lists each box
     * without its contents; earlier releases send every item inside.
     */
    private void payloadSize(ClientGameTestContext context) {
        String book = "minecraft:written_book[minecraft:written_book_content={title:\"Field notes\",author:\"WheelQA\",pages:"
                + "[\"Day 12. The wheel opened every box in the right order.\"]}]";
        String sword = "minecraft:diamond_sword[minecraft:enchantments={sharpness:5,unbreaking:3,mending:1,looting:3,fire_aspect:2,"
                + "knockback:2,sweeping_edge:3},minecraft:custom_name=\"Blade\"]";
        command.accept("clear @s");
        command.accept("setblock ~2 ~ ~2 minecraft:white_shulker_box");
        command.accept("item replace block ~2 ~ ~2 container.0 with " + book);
        command.accept("item replace block ~2 ~ ~2 container.1 with " + sword);
        for (int slot = 2; slot < 27; slot++) {
            command.accept("item replace block ~2 ~ ~2 container." + slot + " from block ~2 ~ ~2 container." + (slot % 2));
            context.waitTick();
        }
        for (int slot = 0; slot < 9; slot++) {
            command.accept("loot replace entity @s inventory." + slot + " mine ~2 ~ ~2");
            context.waitTick();
        }
        command.accept("setblock ~2 ~ ~2 minecraft:air");
        context.waitFor(client -> itemId(client.player.getInventory().getItem(17)).equals("white_shulker_box"), 100);
        context.waitTicks(25);
        context.runOnClient(client -> {
            long full = java.util.stream.IntStream.range(9, 18).mapToObj(slot -> client.player.getInventory().getItem(slot))
                    .filter(stack -> stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().count() == 27)
                    .count();
            check(full == 9, "The payload fixture carries nine boxes, each with 27 written books and enchanted swords: " + full);
        });
        ContainerRadialScreen radial = openChooser(context, INVENTORY_SHULKER_SLOT);
        context.runOnClient(client -> {
            List<ContainerProtocol.Entry> entries = entries(radial);
            check(entries.size() == 9, "The inventory's wheel lists the nine boxes");
            int bytes = encodedListSize(client, entries);
            long contents = entries.stream().mapToLong(entry -> entry.display()
                    .getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().count()).sum();
            String server = System.getProperty("wheel.qa.vanilla_plus.version", "");
            report.put("list_payload", Map.of("server", server, "entries", entries.size(), "bytes", bytes, "items_inside_listed_boxes", contents));
            check(entries.stream().allMatch(entry -> entry.display().has(DataComponents.CONTAINER)),
                    "Each listed box keeps its container component");
            if (server.startsWith("1.0.") || server.startsWith("1.1.0")) {
                check(contents == 9 * 27, "Vanilla+ Features " + server + " lists each box with all its contents (" + bytes + " bytes)");
            } else if (!server.isBlank()) {
                check(contents == 0, "Vanilla+ Features " + server + " lists each box without its contents (" + bytes + " bytes)");
            }
        });
        pointAt(context, radial, 0);
        context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
        context.waitFor(client -> client.gui.screen() instanceof ShulkerBoxScreen, 100);
        context.runOnClient(client -> {
            check(client.gui.screen() instanceof ShulkerBoxScreen && client.player.containerMenu.getSlot(0).getItem().is(Items.WRITTEN_BOOK)
                            && client.player.containerMenu.getSlot(26).getItem().is(Items.WRITTEN_BOOK)
                            && client.player.containerMenu.getSlot(1).getItem().is(Items.DIAMOND_SWORD),
                    "A box listed without its contents still opens with all of them");
            client.player.closeContainer();
        });
        context.waitTicks(15);
        command.accept("clear @s");
        context.waitTicks(10);
    }

    @SuppressWarnings("unchecked")
    private static int encodedListSize(Minecraft client, List<ContainerProtocol.Entry> entries) {
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), client.getConnection().registryAccess());
        try {
            var field = ContainerProtocol.ListReply.class.getDeclaredField("CODEC");
            field.setAccessible(true);
            var codec = (StreamCodec<RegistryFriendlyByteBuf, ContainerProtocol.ListReply>) field.get(null);
            // Hotkey Wheel's request IDs start at 2^20, three bytes as a VarInt, as the server echoes them.
            codec.encode(buffer, new ContainerProtocol.ListReply(1 << 20, entries.size(), entries));
            return buffer.readableBytes();
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot read the list codec", failure);
        } finally {
            buffer.release();
        }
    }

    private static String location(List<ContainerProtocol.Step> path) {
        try {
            Method method = ContainerRadialScreen.class.getDeclaredMethod("location", List.class);
            method.setAccessible(true);
            return (String) method.invoke(null, path);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot read a box's location", failure);
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }

    private static void write(Path file, String text) {
        try {
            Files.writeString(file, text);
        } catch (IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }

    private ContainerRadialScreen openChooser(ClientGameTestContext context, int wheelSlot) {
        selectSlot(context, wheelSlot);
        context.waitFor(client -> client.gui.screen() instanceof ContainerRadialScreen, 100);
        context.waitTicks(2);
        return context.computeOnClient(client -> (ContainerRadialScreen) client.gui.screen());
    }

    private static void openWheel(ClientGameTestContext context) {
        context.getInput().holdKey(InputConstants.KEY_G);
        context.waitFor(client -> client.gui.screen() instanceof WheelScreen, 40);
        context.waitTicks(2);
    }

    /** Points at a slot of the open wheel, as a player moving the mouse does. */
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
        openWheel(context);
        pointAtSlot(context, slot);
        context.getInput().releaseKey(InputConstants.KEY_G);
        context.waitTicks(3);
    }

    private static void pointAt(ClientGameTestContext context, ContainerRadialScreen radial, int sector) {
        double[] position = context.computeOnClient(client -> {
            int radius = intField(radial, "radius");
            double angle = RadialGeometry.angle(sector, visibleCount(radial));
            double x = radial.centerX() + Math.cos(angle) * radius * 0.75;
            double y = radial.centerY() + Math.sin(angle) * radius * 0.75;
            return new double[] {x * client.getWindow().getScreenWidth() / radial.width, y * client.getWindow().getScreenHeight() / radial.height};
        });
        context.getInput().setCursorPos(position[0], position[1]);
        context.waitTicks(2);
    }

    private static void join(ClientGameTestContext context, String address) {
        if (address == null || address.isBlank()) throw new AssertionError("Set the server addresses for this fixture");
        context.runOnClient(client -> ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(address),
                new ServerData("Hotkey Wheel QA", address, ServerData.Type.OTHER), false, null));
        context.waitFor(client -> client.level != null && client.player != null && client.gui.screen() == null, 1200);
        context.waitTicks(20);
    }

    private static void leave(ClientGameTestContext context) {
        context.runOnClient(ContainerActionsTest::leaveNow);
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
            var field = ContainerRadialScreen.class.getDeclaredField("entries");
            field.setAccessible(true);
            return (List<ContainerProtocol.Entry>) field.get(radial);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot read the chooser's entries", failure);
        }
    }

    private static String itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
    }

    private static int page(ContainerRadialScreen radial) { return intField(radial, "page"); }

    private static int visibleCount(ContainerRadialScreen radial) {
        return Math.min(12, entries(radial).size() - page(radial) * 12);
    }

    private static int intField(Object owner, String name) {
        try {
            var field = owner.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.getInt(owner);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot read " + name, failure);
        }
    }

    /** The text above the hotbar, where the actions report what happened. */
    private static String overlay(Minecraft client) {
        try {
            var field = Hud.class.getDeclaredField("overlayMessageString");
            field.setAccessible(true);
            Component message = (Component) field.get(client.gui.hud);
            return message == null ? "" : message.getString();
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot read the overlay message", failure);
        }
    }

    private static void clearOverlay(Minecraft client) {
        try {
            var field = Hud.class.getDeclaredField("overlayMessageString");
            field.setAccessible(true);
            field.set(client.gui.hud, null);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("Cannot clear the overlay message", failure);
        }
    }
}
