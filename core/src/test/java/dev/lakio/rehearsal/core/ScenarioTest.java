package dev.lakio.rehearsal.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScenarioTest {

    @TempDir
    Path dir;

    @Test
    void stepsBecomeCommandLinesAfterTheWorldAndEndWithQuit() throws IOException {
        List<String> lines = Scenario.lines("""
                {"world": "rehearsal", "seed": 12345, "steps": [
                  {"type": "wait", "ticks": 40},
                  {"type": "command", "run": "time set noon"},
                  {"type": "screenshot", "name": "noon"},
                  {"type": "measure", "name": "base"},
                  {"type": "setShader", "pack": "photon.zip"},
                  {"type": "setShader", "pack": null},
                  {"type": "line", "run": "wait stable 60"}
                ]}""");
        assertEquals(List.of("world rehearsal create 12345", "wait ticks " + Scenario.SETTLE_TICKS,
                "wait ticks 40", "command time set noon", "screenshot noon",
                "measure base " + Command.DEFAULT_MEASURE_FRAMES, "shader photon.zip", "shader off",
                "wait stable 60", "quit"), lines);
        for (String line : lines) {
            Command.parse(line); // every line is a command
        }
    }

    @Test
    void anExistingWorldOnlyAndNoWorldAtAll() throws IOException {
        assertEquals("world saved", Scenario.lines("""
                {"world": "saved", "createIfMissing": false, "steps": []}""").get(0));
        assertEquals(List.of("state", "quit"), Scenario.lines("""
                {"steps": [{"type": "line", "run": "state"}]}"""));
    }

    @Test
    void aBadStepNamesItsIndex() {
        IOException e = assertThrows(IOException.class, () -> Scenario.lines("""
                {"steps": [{"type": "wait", "ticks": 1}, {"type": "screenshot"}]}"""));
        assertTrue(e.getMessage().contains("step 2"), e.getMessage());
        e = assertThrows(IOException.class, () -> Scenario.lines("""
                {"steps": [{"type": "fly"}]}"""));
        assertTrue(e.getMessage().contains("unknown type"), e.getMessage());
        e = assertThrows(IOException.class, () -> Scenario.lines("""
                {"steps": [{"type": "line", "run": "wait forever"}]}"""));
        assertTrue(e.getMessage().contains("wait forever"), e.getMessage());
    }

    @Test
    void aFileWithABomOrInUtf16Reads() throws IOException {
        String json = "{\"steps\": [{\"type\": \"line\", \"run\": \"state\"}]}";
        Path utf8 = dir.resolve("a.json");
        byte[] text = json.getBytes(StandardCharsets.UTF_8);
        byte[] withBom = new byte[text.length + 3];
        withBom[0] = (byte) 0xEF;
        withBom[1] = (byte) 0xBB;
        withBom[2] = (byte) 0xBF;
        System.arraycopy(text, 0, withBom, 3, text.length);
        Files.write(utf8, withBom);
        assertEquals(List.of("state", "quit"), Scenario.read(utf8));
        Path utf16 = dir.resolve("b.json");
        byte[] wide = json.getBytes(StandardCharsets.UTF_16LE);
        byte[] withWideBom = new byte[wide.length + 2];
        withWideBom[0] = (byte) 0xFF;
        withWideBom[1] = (byte) 0xFE;
        System.arraycopy(wide, 0, withWideBom, 2, wide.length);
        Files.write(utf16, withWideBom);
        assertEquals(List.of("state", "quit"), Scenario.read(utf16));
    }
}
