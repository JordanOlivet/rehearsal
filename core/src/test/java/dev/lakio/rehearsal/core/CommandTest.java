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
    void waitUntilAStateValue() {
        assertEquals(new Command.WaitUntil(Command.DEFAULT_UNTIL_TIMEOUT, "inWorld", "true"),
                Command.parse("wait until inWorld true"));
        // Words split on spaces: the value's words are joined by one.
        assertEquals(new Command.WaitUntil(30, "mod.voice", "a line with spaces"),
                Command.parse("wait until 30 mod.voice a line  with spaces"));
        // A number alone after the path is the value, not a timeout.
        assertEquals(new Command.WaitUntil(Command.DEFAULT_UNTIL_TIMEOUT, "mod.count", "3"),
                Command.parse("wait until mod.count 3"));
        assertEquals(new Command.WaitUntil(5, "mod.count", "3"), Command.parse("wait until 5 mod.count 3"));
        assertEquals(new Command.WaitUntil(2, "x", "-1"), Command.parse("wait until 2 x -1"));
        assertFalse(Command.parse("wait until inWorld true").needsPlayer());
        // A timeout followed by a path alone: the value was forgotten, the number is no path.
        assertThrows(IllegalArgumentException.class, () -> Command.parse("wait until 5 mod.count"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("wait until mod.running"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("wait until 0 mod.running false"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("wait until"));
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

    @Test
    void blocksAndControls() {
        assertEquals(new Command.Use(8, 200, -2, null), Command.parse("use 8 200 -2"));
        assertEquals(new Command.Use(8, 200, 2, "north"), Command.parse("use 8 200 2 NORTH"));
        assertTrue(Command.parse("use 8 200 2").needsPlayer());
        assertThrows(IllegalArgumentException.class, () -> Command.parse("use 8 200"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("use 8.5 200 2"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("use 8 200 2 front"));
        assertEquals(new Command.UseEntity("minecraft:cow"), Command.parse("use entity cow"));
        assertEquals(new Command.UseEntity("mymod:robot_v2"), Command.parse("use ENTITY MyMod:Robot_V2"));
        assertTrue(Command.parse("use entity cow").needsPlayer());
        assertThrows(IllegalArgumentException.class, () -> Command.parse("use entity"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("use entity cow 2"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("use entity a:b:c"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("use entity :cow"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("use entity cow:"));
        assertEquals(new Command.UseEntity("minecraft:cow"), Command.parse("use entity minecraft:cow"));
        IllegalArgumentException coordinates = assertThrows(IllegalArgumentException.class,
                () -> Command.parse("use entity 1 2 3"));
        assertTrue(coordinates.getMessage().startsWith("use entity takes"), coordinates.getMessage());
        assertEquals(new Command.Hold("sneak", true), Command.parse("hold sneak"));
        assertEquals(new Command.Hold("sneak", false), Command.parse("release Sneak"));
        assertEquals(new Command.Hold(null, false), Command.parse("release all"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("hold all"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("hold crouch"));
        assertEquals(new Command.Hotbar(0), Command.parse("hotbar 1"));
        assertEquals(new Command.Hotbar(8), Command.parse("hotbar 9"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("hotbar 0"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("hotbar 10"));
    }

    @Test
    void screensAndSlots() {
        assertEquals(new Command.ScreenInfo(), Command.parse("screen"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("screen now"));
        assertEquals(new Command.WaitScreen(Command.DEFAULT_SCREEN_TIMEOUT), Command.parse("wait screen"));
        assertEquals(new Command.WaitScreen(3), Command.parse("wait screen 3"));
        assertFalse(Command.parse("wait screen").needsPlayer());
        assertEquals(new Command.Close(), Command.parse("close"));
        assertEquals(new Command.Slot(3, Command.SlotClick.LEFT), Command.parse("slot 3"));
        assertEquals(new Command.Slot(3, Command.SlotClick.SHIFT), Command.parse("slot 3 shift"));
        assertTrue(Command.parse("slot 3").needsPlayer());
        assertThrows(IllegalArgumentException.class, () -> Command.parse("slot -1"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("slot 3 double"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("slot"));
    }

    @Test
    void cursorMouseAndKeys() {
        assertEquals(new Command.Cursor(Command.CursorTarget.SCREEN, 120, 40.5), Command.parse("cursor 120 40.5"));
        assertEquals(new Command.Cursor(Command.CursorTarget.FRAME, -12, 6), Command.parse("cursor in -12 6"));
        assertEquals(new Command.Cursor(Command.CursorTarget.SLOT, 4, 0), Command.parse("cursor slot 4"));
        assertEquals(new Command.Cursor(Command.CursorTarget.OFF, 0, 0), Command.parse("cursor off"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("cursor"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("cursor slot x"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("cursor in 1"));
        assertFalse(Command.parse("cursor 1 2").needsPlayer());
        assertEquals(new Command.Click(0, false, false, false), Command.parse("click"));
        assertEquals(new Command.Click(1, false, false, false), Command.parse("click right"));
        assertEquals(new Command.Click(0, true, false, false), Command.parse("click shift"));
        assertEquals(new Command.Click(2, true, true, false), Command.parse("click middle ctrl SHIFT"));
        assertEquals(new Command.Click(0, false, false, true), Command.parse("click left alt"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("click twice"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("click shift right"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("click left right"));
        assertEquals(new Command.CursorPoint("zonemap.side.depth"), Command.parse("cursor point zonemap.side.depth"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("cursor point"));
        assertEquals(new Command.Drag(0, -20.5, 0), Command.parse("drag 0 -20.5"));
        assertEquals(new Command.Drag(12, 3, 1), Command.parse("drag 12 3 RIGHT"));
        assertEquals(new Command.Drag(1, 1, 2), Command.parse("drag 1 1 middle"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("drag 4"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("drag 4 x"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("drag 4 4 twice"));
        assertFalse(Command.parse("drag 1 2").needsPlayer());
        assertEquals(new Command.Scroll(-2), Command.parse("scroll -2"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("scroll"));
        assertEquals(new Command.Key("e", false, false, false), Command.parse("key E"));
        assertEquals(new Command.Key("f3", true, true, false), Command.parse("key f3 ctrl shift"));
        assertEquals(new Command.Key("left.shift", false, false, false), Command.parse("key left.shift"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("key"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("key e twice"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("key ../x"));
        assertEquals(new Command.Type("thermal reactor"), Command.parse("type thermal reactor"));
        assertThrows(IllegalArgumentException.class, () -> Command.parse("type"));
    }

}
