package dev.lakio.rehearsal.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandTest {

    @Test
    void unknownVerbsGoToTheExtensions() {
        assertEquals(new Command.Extension(java.util.List.of("settings", "2")), Command.parse("settings 2"));
        assertEquals(new Command.Extension(java.util.List.of("frames", "on")), Command.parse("  frames   on "));
        assertFalse(Command.parse("frames on").needsPlayer());
    }

    @Test
    void measureShaderAndWorld() {
        assertEquals(new Command.Measure("base", Command.DEFAULT_MEASURE_FRAMES), Command.parse("measure base"));
        assertEquals(new Command.Measure("base", 300), Command.parse("measure base 300"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("measure base 1.5"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("measure"));
        assertEquals(new Command.Shader("Complementary Reimagined r5.9.zip"),
                Command.parse("shader Complementary Reimagined r5.9.zip"));
        assertEquals(new Command.Shader(null), Command.parse("shader OFF"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("shader"));
        assertEquals(new Command.World("test", false, 0), Command.parse("world test"));
        assertEquals(new Command.World("test", true, -42), Command.parse("world test create -42"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("world test create x"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("world ../x"));
        assertFalse(Command.parse("world test").needsPlayer());
    }

    @Test
    void blankAndCommentLinesAreNoCommand() {
        assertNull(Command.parse("   "));
        assertNull(Command.parse("# fly north"));
    }

    @Test
    void chatCommandKeepsItsTextWithoutTheSlash() {
        assertEquals(new Command.Chat("farfieldclient debug levels"),
                Command.parse("command /farfieldclient debug levels"));
        assertEquals(new Command.Chat("time set noon"), Command.parse("COMMAND time set noon"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("command /"));
    }

    @Test
    void teleportIsAbsoluteAndLocaleFree() {
        Command.Teleport tp = (Command.Teleport) Command.parse("tp 100.5 140 -2000");
        assertEquals("tp @s 100.500 140.000 -2000.000", tp.asCommand());
        tp = (Command.Teleport) Command.parse("tp 0 120 0 90 25.5");
        assertEquals("tp @s 0.000 120.000 0.000 90.00 25.50", tp.asCommand());
        // The AZERTY trap of the keystroke runs: ^ ^ ^3 became an absolute teleport underground.
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> Command.parse("tp ^ ^ ^3"));
        assertTrue(e.getMessage().contains("relative"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("tp ~ 100 ~"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("tp 1 2 3 4"));
    }

    @Test
    void screenshotNamesStayInTheShotsFolder() {
        assertEquals(new Command.Screenshot("coast-01", false), Command.parse("screenshot coast-01"));
        assertEquals(new Command.Screenshot("a.b_c", true), Command.parse("screenshot a.b_c HUD"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("screenshot ../x"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("screenshot .hidden"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("screenshot a b"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("screenshot " + "x".repeat(65)));
    }

    @Test
    void waits() {
        assertEquals(new Command.WaitStable(120, 2), Command.parse("wait stable"));
        assertEquals(new Command.WaitStable(30, 5), Command.parse("wait stable 30 5"));
        assertEquals(new Command.WaitTicks(40), Command.parse("wait ticks 40"));
        assertEquals(new Command.WaitSeconds(1.5), Command.parse("wait seconds 1.5"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("wait ticks 2.5"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("wait seconds 0"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("wait"));
    }

    @Test
    void windowModes() {
        assertEquals(new Command.Window(Command.WindowMode.BACKGROUND),
                Command.parse("window background"));
        assertEquals(new Command.Window(Command.WindowMode.RESTORE), Command.parse("window Restore"));
        assertFalse(Command.parse("window minimize").needsPlayer());
        assertThrows(IllegalArgumentException.class, () -> Command.parse("window hide"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("window"));
    }

    @Test
    void flights() {
        assertEquals(new Command.Record("coast"), Command.parse("record start coast"));
        assertEquals(new Command.Record(null), Command.parse("record stop"));
        assertEquals(new Command.Replay("coast", 1, 0), Command.parse("replay coast"));
        assertEquals(new Command.Replay("coast", 0.5, 20), Command.parse("replay coast speed 0.5 every 20"));
        assertTrue(Command.parse("replay coast").needsPlayer());
        assertFalse(Command.parse("record stop").needsPlayer());
        assertThrows(IllegalArgumentException.class, () -> Command.parse("replay ../x"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("replay coast every 1.5"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("replay coast speed"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("record start"));
    }

    @Test
    void onlyWorldCommandsWaitForAPlayer() {
        assertTrue(Command.parse("tp 0 100 0").needsPlayer());
        assertTrue(Command.parse("wait stable").needsPlayer());
        assertFalse(Command.parse("screenshot title").needsPlayer());
        assertFalse(Command.parse("state").needsPlayer());
        assertFalse(Command.parse("quit").needsPlayer());
    }

}
