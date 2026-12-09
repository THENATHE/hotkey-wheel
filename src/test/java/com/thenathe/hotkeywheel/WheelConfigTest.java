package com.thenathe.hotkeywheel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * Settings files written by earlier releases go through the same read, normalize and write steps as a load and a
 * Save in the editor, and must come back byte for byte.
 */
class WheelConfigTest {
    private static String resource(String name) throws IOException {
        try (InputStream input = WheelConfigTest.class.getResourceAsStream("/settings/" + name)) {
            assertNotNull(input, name);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String saveAgain(String written) {
        WheelConfig loaded = WheelConfig.fromJson(written);
        loaded.normalize();
        WheelConfig saved = loaded.copy();
        saved.normalize();
        return saved.toJson();
    }

    @Test
    void settingsWrittenBy140SaveBackUnchanged() throws IOException {
        String written = resource("written-by-1.4.0.json");
        assertEquals(written, saveAgain(written));
        assertFalse(WheelConfig.fromJson(written).enderChestBoxesInCarriedWheel());
    }

    @Test
    void settingsWrittenBy130WithTheContainerActionsSaveBackUnchanged() throws IOException {
        String written = resource("written-by-1.3.0.json");
        assertEquals(written, saveAgain(written));
    }

    @Test
    void theNewSettingIsOnlyWrittenWhileItIsOn() throws IOException {
        String written = resource("written-by-1.4.0.json");
        WheelConfig settings = WheelConfig.fromJson(written);
        settings.setEnderChestBoxesInCarriedWheel(true);
        String on = saveAgain(settings.toJson());
        assertTrue(on.contains("\"enderChestBoxesInCarriedWheel\": true"));
        assertTrue(WheelConfig.fromJson(on).enderChestBoxesInCarriedWheel());

        WheelConfig off = WheelConfig.fromJson(on);
        off.setEnderChestBoxesInCarriedWheel(false);
        assertEquals(written, saveAgain(off.toJson()));
    }

    @Test
    void aFalseWrittenByHandIsDroppedOnSave() throws IOException {
        String written = resource("written-by-1.4.0.json");
        String withFalse = written.replace("\"elytraFlightOff\": true,", "\"elytraFlightOff\": true,\n  \"enderChestBoxesInCarriedWheel\": false,");
        assertEquals(written, saveAgain(withFalse));
    }

    @Test
    void aCarriedContainersSlotRoundTrips() throws IOException {
        String written = resource("written-by-1.4.0.json");
        WheelConfig settings = WheelConfig.fromJson(written);
        WheelConfig.Entry slot = settings.wheels.get(0).entries.get(1);
        slot.control = WheelActions.CARRIED_CONTAINERS;
        String saved = saveAgain(settings.toJson());
        assertTrue(saved.contains("\"control\": \"hotkey_wheel:action/carried_containers\""));
        assertEquals(WheelActions.CARRIED_CONTAINERS, WheelConfig.fromJson(saved).wheels.get(0).entries.get(1).control);
        assertEquals(saved, saveAgain(saved));
    }
}
