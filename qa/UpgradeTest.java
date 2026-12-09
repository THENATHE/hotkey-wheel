package com.thenathe.hotkeywheel.qa;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.thenathe.hotkeywheel.ControlPickerScreen;
import com.thenathe.hotkeywheel.HotkeyWheelClient;
import com.thenathe.hotkeywheel.WheelActions;
import com.thenathe.hotkeywheel.WheelConfig;
import com.thenathe.hotkeywheel.WheelEditorScreen;
import com.thenathe.hotkeywheel.WheelIcons;
import com.thenathe.hotkeywheel.look.Accent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

/**
 * Settings files written by the 1.0.11, 1.1.1, 1.2.1 and 1.3.0 releases themselves (UpgradeSourceTest, run with
 * those JARs) load in this release, survive the new editor's Save byte for byte, and take the new icons and settings.
 * A {@code profile-*.json} in the same folder is a settings file from a real player's profile; it must load and save
 * back unchanged even though many of its controls belong to mods this test client does not have.
 */
public final class UpgradeTest implements FabricClientGameTest {
    private final List<String> checks = new ArrayList<>();
    private final Map<String, Object> report = new LinkedHashMap<>();

    private void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        checks.add(description);
    }

    private static Button button(Screen screen, String prefix) {
        return screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(candidate -> candidate.getMessage().getString().startsWith(prefix))
                // An exact label wins over a longer one that starts the same, such as a tab named "Saved…".
                .sorted(java.util.Comparator.comparing(candidate -> !candidate.getMessage().getString().equals(prefix)))
                .findFirst().orElseThrow(() -> new AssertionError("Missing button " + prefix));
    }

    /** A wheel's tab in the editor, which shows the wheel's name since 1.2.0. */
    private static Button wheelTab(Screen editor, int wheel) {
        String name = WheelConfig.get().wheels.get(wheel).name;
        return button(editor, name == null || name.isBlank() ? "Wheel " + (wheel + 1) : name);
    }

    private static void press(Button button) {
        button.onPress(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false));
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        report.put("checks", checks);
        WheelConfig[] original = {null};
        try {
            Path sources = Path.of(System.getProperty("wheel.qa.upgrade"));
            List<Path> files;
            try (Stream<Path> listing = Files.list(sources)) {
                files = listing.filter(path -> path.getFileName().toString().startsWith("settings-")).sorted().toList();
            }
            List<Path> profiles;
            try (Stream<Path> listing = Files.list(sources)) {
                profiles = listing.filter(path -> path.getFileName().toString().startsWith("profile-")).sorted().toList();
            }
            report.put("files", files.stream().map(path -> path.getFileName().toString()).toList());
            report.put("profiles", profiles.stream().map(path -> path.getFileName().toString()).toList());
            check(files.size() == 4, "Settings written by 1.0.11, 1.1.1, 1.2.1 and 1.3.0 are all present: " + files);
            context.runOnClient(client -> {
                original[0] = WheelConfig.get().copy();
                client.options.guiScale().set(2);
                for (Path file : files) upgrade(client, file);
                for (Path file : profiles) upgradeProfile(client, file);
            });
            report.put("passed", true);
        } catch (Throwable failure) {
            report.put("passed", false);
            report.put("failure", failure.toString());
            throw new AssertionError("Hotkey Wheel upgrade QA", failure);
        } finally {
            try {
                context.runOnClient(client -> {
                    client.gui.setScreen(null);
                    KeyMapping perspective = client.options.keyTogglePerspective;
                    perspective.setKey(perspective.getDefaultKey());
                    KeyMapping.resetMapping();
                    client.options.save();
                    if (original[0] != null && !WheelConfig.save(original[0])) throw new AssertionError("Cannot restore the configuration");
                });
            } finally {
                try {
                    Files.writeString(Path.of(System.getProperty("wheel.qa.root"), "upgrade-results.json"),
                            new GsonBuilder().setPrettyPrinting().create().toJson(report));
                } catch (IOException failure) { throw new RuntimeException(failure); }
            }
        }
    }

    private void upgrade(Minecraft client, Path file) throws Exception {
        String release = file.getFileName().toString().replaceFirst("^settings-", "").replaceFirst("\\.json$", "");
        String written = Files.readString(file);
        Path unreadable = WheelConfig.path().resolveSibling("hotkey-wheel.json.unreadable");
        Files.deleteIfExists(unreadable);
        // As the older release left things: Unbind normal key had removed F5 from Toggle Perspective.
        KeyMapping perspective = client.options.keyTogglePerspective;
        perspective.setKey(InputConstants.UNKNOWN);
        KeyMapping.resetMapping();
        client.options.save();
        Files.writeString(WheelConfig.path(), written);
        WheelConfig.load();
        WheelConfig loaded = WheelConfig.get();
        check(!Files.exists(unreadable), release + ": the file loads without being called unreadable");
        check(loaded.managedBindings.get("key.togglePerspective").equals("key.keyboard.f5"), release + ": the remembered key is kept");
        check(!loaded.oneModControlsFolder(), release + ": control picker folders start as one per mod");
        if (release.startsWith("1.0.")) {
            check(loaded.wheelCount == 2 && !loaded.safeMode && !loaded.toolPouchWheel && loaded.replaceToolPouchContextualKey
                            && !loaded.closeBuildprintWithWheelKey, release + ": general settings load unchanged");
            WheelConfig.Wheel builder = loaded.wheels.get(0);
            check(builder.name.equals("Builder") && builder.selectOutside && !builder.toggleOpen && loaded.wheels.get(1).toggleOpen,
                    release + ": wheel settings load unchanged");
            check(builder.entries.get(1).holdAction && builder.entries.get(2).control.equals("toolpouch:slot_toggle/3")
                            && builder.entries.get(2).icon.equals("minecraft:elytra") && builder.entries.get(2).label.equals("Wings"),
                    release + ": slots, icons, labels, Hold and pouch toggles load unchanged");
        } else if (release.startsWith("1.2.")) {
            check(loaded.wheelCount == 1 && !loaded.houseLook() && loaded.lightLook() && loaded.accentChoice() == Accent.GREEN
                            && loaded.elytraFlightOff(), release + ": the look, light panels, accent and elytra switch load unchanged");
            List<WheelConfig.Entry> containers = loaded.wheels.get(0).entries;
            check(containers.get(0).control.equals(WheelActions.OPEN_SHULKER_BOX) && containers.get(1).control.equals(WheelActions.OPEN_ENDER_CHEST),
                    release + ": the 1.2 container slots keep their saved controls");
            check(HotkeyWheelClient.findControl(WheelActions.OPEN_SHULKER_BOX) == null && WheelActions.handles(WheelActions.OPEN_SHULKER_BOX)
                            && WheelActions.opensWheel(WheelActions.OPEN_SHULKER_BOX),
                    release + ": the old Open shulker box… slot is now the Shulker boxes wheel, marked as opening a wheel");
        } else if (release.startsWith("1.3.")) {
            check(loaded.wheelCount == 2 && loaded.houseLook() && !loaded.lightLook() && loaded.accentChoice() == Accent.PURPLE
                            && !loaded.elytraFlightOff() && loaded.closeBuildprintWithWheelKey,
                    release + ": the look, accent, elytra switch and general settings load unchanged");
            WheelConfig.Wheel boxes = loaded.wheels.get(0);
            check(boxes.name.equals("Boxes") && boxes.selectOutside && !boxes.toggleOpen
                            && loaded.wheels.get(1).toggleOpen && loaded.wheels.get(1).entries.get(0).holdAction,
                    release + ": wheel settings load unchanged");
            check(boxes.entries.get(0).control.equals(WheelActions.OPEN_SHULKER_BOX)
                            && boxes.entries.get(1).control.equals(WheelActions.OPEN_INVENTORY_SHULKER_BOX)
                            && boxes.entries.get(1).label.equals("Mine")
                            && boxes.entries.get(2).control.equals(WheelActions.OPEN_ENDER_CHEST_SHULKER_BOX)
                            && boxes.entries.get(3).control.equals(WheelActions.OPEN_ENDER_CHEST),
                    release + ": the three shulker box wheels and Open ender chest keep their slots");
            check(WheelActions.opensWheel(WheelActions.OPEN_INVENTORY_SHULKER_BOX) && WheelActions.opensWheel(WheelActions.OPEN_ENDER_CHEST_SHULKER_BOX),
                    release + ": the shulker box slots still open wheels of their own");
            WheelConfig.Entry travel = boxes.entries.get(4);
            check(travel.isFolder() && travel.label.equals("Travel") && travel.entries.get(0).control.equals(WheelActions.ELYTRA_FLIGHT)
                            && travel.entries.get(1).unbindKey, release + ": the folder with the elytra switch loads unchanged");
        } else {
            WheelConfig.Entry tools = loaded.wheels.get(0).entries.get(0);
            check(tools.isFolder() && tools.entries.get(1).entries.get(0).entries.get(0).control.equals("key.drop"),
                    release + ": folders three levels deep load unchanged");
            check(loaded.wheels.get(0).entries.get(1).control.equals("modmenu:config/hotkey_wheel")
                            && loaded.wheels.get(0).entries.get(2).control.equals("key.buildprint_toning.instamine"),
                    release + ": mod settings and instant-break slots keep their saved controls");
        }
        // Opening the restructured editor, visiting both kinds of tab and saving changes nothing in the file.
        WheelEditorScreen editor = new WheelEditorScreen(null);
        client.gui.setScreen(editor);
        press(button(editor, "General"));
        press(wheelTab(editor, 0));
        press(button(editor, "Save"));
        check(Files.readString(WheelConfig.path()).equals(written), release + ": a Save in the new editor writes the file back byte for byte");
        check(perspective.isUnbound() && WheelConfig.get().managedBindings.containsKey(perspective.getName()),
                release + ": Save keeps the removed key removed and remembered");
        // The new icons go in the existing icon field; nothing else moves.
        WheelConfig changed = WheelConfig.get().copy();
        changed.wheels.get(0).entries.get(0).icon = WheelIcons.GLYPH_PREFIX + "folder";
        changed.wheels.get(0).entries.get(1).icon = WheelIcons.modIcon("hotkey_wheel");
        check(WheelConfig.save(changed), release + ": settings with new icons save");
        JsonObject before = JsonParser.parseString(written).getAsJsonObject();
        JsonObject after = JsonParser.parseString(Files.readString(WheelConfig.path())).getAsJsonObject();
        JsonObject firstWheelBefore = before.getAsJsonArray("wheels").get(0).getAsJsonObject();
        firstWheelBefore.getAsJsonArray("entries").get(0).getAsJsonObject().addProperty("icon", WheelIcons.GLYPH_PREFIX + "folder");
        firstWheelBefore.getAsJsonArray("entries").get(1).getAsJsonObject().addProperty("icon", WheelIcons.modIcon("hotkey_wheel"));
        check(before.equals(after), release + ": only the two icon values change");
        // The control picker opens on the upgraded settings.
        client.gui.setScreen(new ControlPickerScreen(null, control -> { }));
        check(button(client.gui.screen(), ControlPickerScreen.MINECRAFT_FOLDER).active, release + ": the control picker opens on its folders");
        client.gui.setScreen(null);
        report.put(release, Map.of("bytes", written.length(), "fields", keys(before)));
    }

    /** A real player's file: whatever it holds must load and survive a Save in the editor unchanged. */
    private void upgradeProfile(Minecraft client, Path file) throws Exception {
        String name = file.getFileName().toString();
        String written = Files.readString(file);
        Path unreadable = WheelConfig.path().resolveSibling("hotkey-wheel.json.unreadable");
        Files.deleteIfExists(unreadable);
        Files.writeString(WheelConfig.path(), written);
        WheelConfig.load();
        WheelConfig loaded = WheelConfig.get();
        check(!Files.exists(unreadable), name + ": the file loads without being called unreadable");
        JsonObject saved = JsonParser.parseString(written).getAsJsonObject();
        check(loaded.wheels.size() == saved.getAsJsonArray("wheels").size() && loaded.wheelCount == saved.get("wheelCount").getAsInt(),
                name + ": every wheel loads");
        int slots = 0;
        for (WheelConfig.Wheel wheel : loaded.wheels) slots += countSlots(wheel.entries);
        int savedSlots = 0;
        for (JsonElement wheel : saved.getAsJsonArray("wheels")) savedSlots += countSlots(wheel.getAsJsonObject().getAsJsonArray("entries"));
        check(slots == savedSlots, name + ": all " + savedSlots + " slots and folders load");
        check(loaded.managedBindings.keySet().equals(saved.getAsJsonObject("managedBindings").keySet()),
                name + ": the keys it remembers are kept, including those of controls whose mod is not installed");
        WheelEditorScreen editor = new WheelEditorScreen(null);
        client.gui.setScreen(editor);
        press(button(editor, "General"));
        press(wheelTab(editor, 0));
        press(button(editor, "Save"));
        check(Files.readString(WheelConfig.path()).equals(written), name + ": a Save in the editor writes the file back byte for byte");
        client.gui.setScreen(null);
        report.put(name, Map.of("bytes", written.length(), "slots", savedSlots));
    }

    private static int countSlots(List<WheelConfig.Entry> entries) {
        int count = 0;
        for (WheelConfig.Entry entry : entries) count += 1 + (entry.entries == null ? 0 : countSlots(entry.entries));
        return count;
    }

    private static int countSlots(com.google.gson.JsonArray entries) {
        int count = 0;
        for (JsonElement entry : entries) {
            JsonObject slot = entry.getAsJsonObject();
            count += 1 + (slot.has("entries") ? countSlots(slot.getAsJsonArray("entries")) : 0);
        }
        return count;
    }

    private static List<String> keys(JsonElement element) {
        return new ArrayList<>(element.getAsJsonObject().keySet());
    }
}
