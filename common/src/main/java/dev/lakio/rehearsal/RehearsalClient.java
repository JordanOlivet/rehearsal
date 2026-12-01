package dev.lakio.rehearsal;

import com.mojang.blaze3d.platform.NativeImage;
import dev.lakio.rehearsal.core.ChatPacer;
import dev.lakio.rehearsal.core.Command;
import dev.lakio.rehearsal.core.FlightPath;
import dev.lakio.rehearsal.core.Inbox;
import dev.lakio.rehearsal.core.Scenario;
import dev.lakio.rehearsal.core.SettleWatch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Drives the client through files, with no keystroke and no window focus:
 * the commands of {@link Inbox} in {@code <game dir>/rehearsal/} (or
 * {@code -Drehearsal.dir}), run one after the other at the end of client
 * ticks, each answered by one JSON line in its outbox. A JSON scenario
 * ({@code -Drehearsal.scenario}) is turned into the same commands at launch;
 * it ends with {@code DONE} or {@code FAILED} in the folder. Off unless
 * {@link Rehearsal#ENABLED}. Client thread only.
 */
public final class RehearsalClient {

    private static final int POLL_TICKS = 4;
    /** Frames rendered with the HUD hidden before a screenshot reads one. */
    private static final int HUD_HIDE_TICKS = 2;
    /** Ticks the title screen shows before a world opens: the mods finish their start. */
    private static final int TITLE_TICKS = 100;
    private static final int WORLD_TIMEOUT_TICKS = 20 * 600;
    /** Ticks after a shader pack switch: Iris builds the pipeline again. */
    private static final int SHADER_TICKS = 100;
    /** A replay starting far from the player teleports there first, then waits this long. */
    private static final int REPLAY_TELEPORT_TICKS = 40;
    private static final double REPLAY_TELEPORT_DISTANCE = 16;

    private static RehearsalClient instance;
    private static boolean failed;

    private final Inbox inbox;
    private final Extensions extensions;
    private final ArrayDeque<Inbox.Entry> queue = new ArrayDeque<>();
    private long ticks;
    private long titleTicks;
    /** The command spanning several ticks, null when none. */
    private Inbox.Entry current;
    private SettleWatch settle;
    private long waitUntilTick;
    private long waitUntilNanos;
    private boolean hudHidden;
    private boolean hudWas;
    /** World opening: asked to the game once, since this tick. */
    private boolean worldAsked;
    private long worldSince;
    /** The flight being replayed, where in it (in recorded ticks), the ticks played and when it began. */
    private FlightPath replay;
    private double replayAt;
    private int replayPlayed;
    private long replayStart;
    /** Frame times being measured (milliseconds), frames left, the last frame's time. */
    private final List<Double> frameMillis = new ArrayList<>();
    private int measureLeft;
    private long lastFrameNanos;
    /** A scenario run: the replies that failed, the deadline. */
    private final boolean scenario;
    private int scenarioFailures;
    private long scenarioDeadlineTick;
    /** The server's chat spam guard, mirrored (see ChatPacer); whether it has held a command yet. */
    private final ChatPacer chat = new ChatPacer();
    private boolean chatPaced;

    /** The commands that reach the server as a chat command, which its spam guard counts. */
    private static boolean sendsCommand(Command command) {
        return command instanceof Command.Chat || command instanceof Command.Teleport;
    }

    private RehearsalClient(Inbox inbox, Extensions extensions, boolean scenario) {
        this.inbox = inbox;
        this.extensions = extensions;
        this.scenario = scenario;
    }

    private Path dir() {
        return inbox.dir();
    }

    /** End of every client tick. */
    public static void tick(Minecraft mc) {
        if (!Rehearsal.ENABLED || failed) {
            return;
        }
        RehearsalClient r = instance;
        if (r == null) {
            r = open(mc);
            if (r == null) {
                failed = true;
                return;
            }
            instance = r;
        }
        r.run(mc);
    }

    /** End of every rendered frame. */
    public static void frame() {
        RehearsalClient r = instance;
        if (r != null) {
            GuiDriver.keep(Minecraft.getInstance());
            if (r.measureLeft > 0) {
                r.onFrame();
            }
        }
    }

    /** Opened on the first tick, never while the mods load (a pack's racy start trips on early file work). */
    private static RehearsalClient open(Minecraft mc) {
        Path dir = Path.of(Rehearsal.DIR);
        if (!dir.isAbsolute()) {
            dir = mc.gameDirectory.toPath().resolve(dir);
        }
        dir = dir.toAbsolutePath().normalize();
        Inbox inbox;
        try {
            inbox = Inbox.open(dir);
            Files.createDirectories(dir.resolve("flights"));
            Files.createDirectories(dir.resolve("measures"));
            Files.deleteIfExists(dir.resolve("DONE"));
            Files.deleteIfExists(dir.resolve("FAILED"));
        } catch (IOException e) {
            Rehearsal.LOG.error("Rehearsal: cannot open {}", dir, e);
            return null;
        }
        RehearsalClient r = new RehearsalClient(inbox, Extensions.load(Rehearsal.EXTENSIONS), Rehearsal.SCENARIO != null);
        // A covered or unfocused window must not pause a single player world under the test.
        mc.options.pauseOnLostFocus = false;
        Rehearsal.LOG.info("Rehearsal inbox on: {} ({} command files of an earlier run removed)", dir,
                inbox.staleFiles());
        if (r.scenario) {
            try {
                List<String> lines = Scenario.read(Path.of(Rehearsal.SCENARIO));
                r.queue.addAll(Inbox.entries(Path.of(Rehearsal.SCENARIO).getFileName().toString(), lines));
                r.scenarioDeadlineTick = 20L * 60 * Rehearsal.SCENARIO_TIMEOUT_MINUTES;
                Rehearsal.LOG.info("Rehearsal scenario {}: {} commands", Rehearsal.SCENARIO, lines.size());
            } catch (IOException e) {
                Rehearsal.LOG.error("Rehearsal scenario {} cannot be read", Rehearsal.SCENARIO, e);
                r.finish(mc, false, "scenario unreadable: " + e.getMessage());
            }
        }
        return r;
    }

    /** The screen open at the last tick, to log each new one. */
    private Object lastScreen;

    /** The world upgrade's last question answered (backup, then join), so each is answered once. */
    private Object answeredBackup;

    private void run(Minecraft mc) {
        ticks++;
        titleTicks = mc.screen instanceof TitleScreen ? titleTicks + 1 : 0;
        // Each screen the run meets goes to the log, so a run that stops on one says which.
        if (mc.screen != lastScreen) {
            lastScreen = mc.screen;
            Rehearsal.LOG.info("Rehearsal: screen {}", mc.screen == null ? "none"
                    : mc.screen.getClass().getName() + " (" + mc.screen.getTitle().getString() + ")");
        }
        // A test world made by an older version asks for a backup before its upgrade (26.1 asks it
        // of every 1.21.x world): a test run plays copies, so it goes on without one.
        if (mc.screen instanceof net.minecraft.client.gui.screens.BackupConfirmScreen backup
                && backup != answeredBackup) {
            answeredBackup = backup;
            Rehearsal.LOG.info("Rehearsal: the world asks for a backup before its upgrade; going on without one");
            ((dev.lakio.rehearsal.mixin.BackupConfirmScreenAccessor) backup).rehearsal$onProceed().proceed(false, false);
        }
        // 26.1 then asks whether to join the upgraded world now: yes.
        if (mc.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen confirm && confirm != answeredBackup
                && confirm.getTitle().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents key
                && key.getKey().equals("upgradeWorld.done")) {
            answeredBackup = confirm;
            Rehearsal.LOG.info("Rehearsal: the world's upgrade is done; joining it");
            ((dev.lakio.rehearsal.mixin.ConfirmScreenAccessor) confirm).rehearsal$callback().accept(true);
        }
        // The user's mouse never turns the camera of a test they are not looking at.
        if (!mc.isWindowActive() && mc.level != null && mc.mouseHandler.isMouseGrabbed()) {
            mc.mouseHandler.releaseMouse();
        }
        FlightRecorder.tick(mc);
        GuiDriver.tick(mc);
        if (scenario && ticks > scenarioDeadlineTick) {
            finish(mc, false, "timed out after " + Rehearsal.SCENARIO_TIMEOUT_MINUTES + " min");
            return;
        }
        if (ticks % POLL_TICKS == 0) {
            try {
                queue.addAll(inbox.poll());
            } catch (IOException e) {
                Rehearsal.LOG.warn("Rehearsal: reading the command files failed", e);
            }
        }
        // Several instant commands may run in one tick; a waiting one holds the rest.
        while (true) {
            if (current != null) {
                if (!step(mc)) {
                    return;
                }
                current = null;
            }
            Inbox.Entry next = queue.peek();
            if (next == null) {
                return;
            }
            if (next.command() != null && next.command().needsPlayer() && mc.player == null) {
                return; // a world is loading: the command waits for it
            }
            if (sendsCommand(next.command()) && !mc.hasSingleplayerServer() && !chat.ready(ticks)) {
                if (!chatPaced) {
                    chatPaced = true;
                    Rehearsal.LOG.info("Rehearsal: on a server, commands are paced under its chat spam guard");
                }
                return; // the server would kick a player sending faster
            }
            queue.poll();
            current = next;
            if (!start(mc)) {
                return;
            }
            current = null;
        }
    }

    /** Starts {@link #current}; true when it is already done. */
    private boolean start(Minecraft mc) {
        Inbox.Entry e = current;
        if (e.command() == null) {
            reply(e, false, Map.of("error", e.error()));
            return true;
        }
        LocalPlayer player = mc.player;
        // instanceof chains, not a pattern switch: Minecraft 1.20.1 builds at Java 17.
        Command command = e.command();
        if (command instanceof Command.Chat c) {
            player.connection.sendCommand(c.text());
            chat.sent(ticks);
            reply(e, true, Map.of());
        } else if (command instanceof Command.Teleport t) {
            player.connection.sendCommand(t.asCommand());
            chat.sent(ticks);
            reply(e, true, Map.of("sent", "/" + t.asCommand()));
        } else if (command instanceof Command.Look l) {
            player.setYRot(l.yaw());
            player.setXRot(l.pitch());
            player.yRotO = l.yaw();
            player.xRotO = l.pitch();
            player.setYHeadRot(l.yaw());
            reply(e, true, Map.of());
        } else if (command instanceof Command.Screenshot s) {
            shot = null;
            shotStarted = false;
            hudHidden = false;
            waitUntilTick = ticks;
            if (!s.hud() && !guiHidden(mc)) {
                hudWas = guiHidden(mc);
                setGuiHidden(mc, true);
                hudHidden = true;
                waitUntilTick = ticks + HUD_HIDE_TICKS;
            }
            return false;
        } else if (command instanceof Command.State) {
            reply(e, true, state(mc));
        } else if (command instanceof Command.WaitStable w) {
            settle = new SettleWatch(System.nanoTime(), w.holdSeconds(), w.timeoutSeconds());
            return step(mc);
        } else if (command instanceof Command.WaitTicks w) {
            waitUntilTick = ticks + w.ticks();
            return false;
        } else if (command instanceof Command.WaitSeconds w) {
            waitUntilNanos = System.nanoTime() + (long) (w.seconds() * 1e9);
            return false;
        } else if (command instanceof Command.Window w) {
            RehearsalWindow.apply(mc.getWindow().getWindow(), switch (w.mode()) {
                case MINIMIZE -> RehearsalWindow.Mode.MINIMIZED;
                case BACKGROUND -> RehearsalWindow.Mode.BACKGROUND;
                case RESTORE -> RehearsalWindow.Mode.NORMAL;
            });
            reply(e, true, Map.of());
        } else if (command instanceof Command.Record r) {
            String line = r.name() == null ? FlightRecorder.stop(mc)
                    : FlightRecorder.start(mc, dir().resolve("flights"), r.name());
            boolean ok = r.name() == null ? line.startsWith("Flight ") : line.startsWith("Recording");
            reply(e, ok, Map.of("message", line));
        } else if (command instanceof Command.Replay r) {
            return startReplay(mc, r);
        } else if (command instanceof Command.Measure m) {
            frameMillis.clear();
            lastFrameNanos = 0;
            measureLeft = m.frames();
            Rehearsal.LOG.info("Rehearsal: measuring {} frames as {}", m.frames(), m.name());
            return false;
        } else if (command instanceof Command.Shader s) {
            String why = IrisControl.setShaderPack(s.pack());
            if (why != null) {
                reply(e, false, Map.of("error", why));
                return true;
            }
            waitUntilTick = ticks + SHADER_TICKS;
            return false;
        } else if (command instanceof Command.World) {
            worldAsked = false;
            worldSince = ticks;
            return step(mc);
        } else if (command instanceof Command.Reload) {
            Rehearsal.LOG.info("Rehearsal: reloading the resource packs");
            mc.reloadResourcePacks();
            reply(e, true, Map.of());
        } else if (command instanceof Command.WaitScreen w) {
            waitUntilNanos = System.nanoTime() + (long) (w.timeoutSeconds() * 1e9);
            return step(mc);
        } else if (command instanceof Command.Use || command instanceof Command.Hold
                || command instanceof Command.Hotbar || command instanceof Command.ScreenInfo
                || command instanceof Command.Close || command instanceof Command.Slot
                || command instanceof Command.Cursor || command instanceof Command.Click
                || command instanceof Command.Scroll || command instanceof Command.Key
                || command instanceof Command.Type || command instanceof Command.Drag) {
            try {
                reply(e, true, gui(mc, command));
            } catch (IllegalArgumentException | IllegalStateException ex) {
                reply(e, false, Map.of("error", String.valueOf(ex.getMessage())));
            }
        } else if (command instanceof Command.CursorPoint p) {
            try {
                double[] at = extensions.point(p.name());
                if (at == null) {
                    reply(e, false, Map.of("error", "no extension knows the point '" + p.name()
                            + "' (extensions: " + Rehearsal.EXTENSIONS + ")"));
                } else {
                    reply(e, true, GuiDriver.cursor(mc, new Command.Cursor(Command.CursorTarget.SCREEN, at[0], at[1])));
                }
            } catch (IllegalArgumentException | IllegalStateException ex) {
                reply(e, false, Map.of("error", String.valueOf(ex.getMessage())));
            }
        } else if (command instanceof Command.Extension x) {
            try {
                String message = extensions.run(x.words());
                if (message == null) {
                    reply(e, false, Map.of("error", "unknown command '" + x.words().get(0)
                            + "' (no extension takes it; extensions: " + Rehearsal.EXTENSIONS + ")"));
                } else {
                    reply(e, true, Map.of("message", message));
                }
            } catch (IllegalArgumentException | IllegalStateException ex) {
                reply(e, false, Map.of("error", String.valueOf(ex.getMessage())));
            }
        } else if (command instanceof Command.Quit) {
            reply(e, true, Map.of());
            if (scenario) {
                finish(mc, scenarioFailures == 0, scenarioFailures == 0 ? "all steps completed"
                        : scenarioFailures + " steps failed (see outbox.jsonl)");
            } else {
                Rehearsal.LOG.info("Rehearsal: closing the game");
                mc.stop();
            }
        } else {
            throw new IllegalStateException("no start for " + e.text());
        }
        return true;
    }

    /** Advances {@link #current}; true once it is done. */
    private boolean step(Minecraft mc) {
        Inbox.Entry e = current;
        // instanceof chains, not a pattern switch: Minecraft 1.20.1 builds at Java 17.
        Command command = e.command();
        if (command instanceof Command.Screenshot s) {
            if (ticks < waitUntilTick) {
                return false;
            }
            if (!shotStarted) {
                shotStarted = true;
                captureShot(mc, s.name(), result -> shot = result);
            }
            if (shot == null) {
                return false; // the frame's read back is on its way (1.21.5 on)
            }
            if (hudHidden) {
                setGuiHidden(mc, hudWas);
                hudHidden = false;
            }
            if (shot.containsKey("error")) {
                reply(current, false, shot);
            } else {
                reply(current, true, shot);
            }
        } else if (command instanceof Command.WaitStable) {
            if (mc.player == null) {
                return false;
            }
            long now = System.nanoTime();
            boolean chunks = McCompat.allSectionsBuilt(mc);
            boolean quiet = chunks && extensions.quiet();
            SettleWatch.Outcome outcome = settle.check(quiet, now);
            if (outcome == SettleWatch.Outcome.WAITING) {
                return false;
            }
            Map<String, Object> fields = new LinkedHashMap<>();
            fields.put("outcome", outcome == SettleWatch.Outcome.SETTLED ? "settled" : "timed out");
            fields.put("seconds", Math.round(settle.elapsedSeconds(now) * 10) / 10.0);
            fields.put("chunksBuilt", chunks);
            fields.putAll(extensions.state());
            reply(e, outcome == SettleWatch.Outcome.SETTLED, fields);
            settle = null;
        } else if (command instanceof Command.WaitTicks) {
            if (ticks < waitUntilTick) {
                return false;
            }
            reply(e, true, Map.of());
        } else if (command instanceof Command.WaitSeconds) {
            if (System.nanoTime() < waitUntilNanos) {
                return false;
            }
            reply(e, true, Map.of());
        } else if (command instanceof Command.Replay r) {
            return stepReplay(mc, r);
        } else if (command instanceof Command.Measure m) {
            if (measureLeft > 0) {
                return false;
            }
            endMeasure(m);
        } else if (command instanceof Command.Shader) {
            if (ticks < waitUntilTick) {
                return false;
            }
            reply(e, true, Map.of("pack", IrisControl.currentPackName().orElse("none")));
        } else if (command instanceof Command.World w) {
            return stepWorld(mc, w);
        } else if (command instanceof Command.WaitScreen w) {
            try {
                if (GuiDriver.screenOpen(mc)) {
                    reply(e, true, GuiDriver.screen(mc));
                } else if (System.nanoTime() < waitUntilNanos) {
                    return false;
                } else {
                    reply(e, false, Map.of("error", "no screen opened in " + w.timeoutSeconds() + " s"));
                }
            } catch (IllegalStateException ex) {
                reply(e, false, Map.of("error", String.valueOf(ex.getMessage())));
            }
        } else {
            throw new IllegalStateException("not a waiting command: " + e.text());
        }
        return true;
    }

    /** The screen and input commands (GuiDriver); a wrong use or a missing screen is its exception's message. */
    private static Map<String, Object> gui(Minecraft mc, Command command) {
        if (command instanceof Command.Use c) {
            return GuiDriver.use(mc, c);
        } else if (command instanceof Command.Hold c) {
            return GuiDriver.hold(mc, c);
        } else if (command instanceof Command.Hotbar c) {
            return GuiDriver.hotbar(mc, c);
        } else if (command instanceof Command.ScreenInfo) {
            return GuiDriver.screen(mc);
        } else if (command instanceof Command.Close) {
            return GuiDriver.close(mc);
        } else if (command instanceof Command.Slot c) {
            return GuiDriver.slot(mc, c);
        } else if (command instanceof Command.Cursor c) {
            return GuiDriver.cursor(mc, c);
        } else if (command instanceof Command.Click c) {
            return GuiDriver.click(mc, c);
        } else if (command instanceof Command.Scroll c) {
            return GuiDriver.scroll(mc, c);
        } else if (command instanceof Command.Drag c) {
            return GuiDriver.drag(mc, c);
        } else if (command instanceof Command.Key c) {
            return GuiDriver.key(mc, c);
        } else if (command instanceof Command.Type c) {
            return GuiDriver.type(mc, c);
        }
        throw new IllegalStateException("not a screen command: " + command);
    }

    /** Opens or creates the world from the title screen, then waits for the player in it. */
    private boolean stepWorld(Minecraft mc, Command.World w) {
        if (mc.player != null && worldAsked) {
            reply(current, true, Map.of("world", w.name(), "seconds", (ticks - worldSince) / 20.0));
            return true;
        }
        if (mc.player != null) {
            reply(current, false, Map.of("error", "a world is open already: quit it first"));
            return true;
        }
        if (ticks - worldSince > WORLD_TIMEOUT_TICKS) {
            reply(current, false, Map.of("error", "the world did not open in " + WORLD_TIMEOUT_TICKS / 20 + " s"));
            return true;
        }
        if (worldAsked || titleTicks < TITLE_TICKS) {
            return false;
        }
        worldAsked = true;
        boolean exists = Files.isDirectory(mc.getLevelSource().getBaseDir().resolve(w.name()));
        if (exists) {
            Rehearsal.LOG.info("Rehearsal: opening the world {}", w.name());
            McCompat.openWorld(mc, w.name(), () -> {
                Rehearsal.LOG.warn("Rehearsal: the world {} did not open", w.name());
                worldSince = -WORLD_TIMEOUT_TICKS; // the next step reports it
            });
        } else if (w.create()) {
            Rehearsal.LOG.info("Rehearsal: creating the world {} (seed {})", w.name(), w.seed());
            //? if >=26.1 {
            /*// Since 26.1 the settings hold no game rules (the defaults apply) and a difficulty record.
            LevelSettings settings = new LevelSettings(w.name(), GameType.CREATIVE,
                    new LevelSettings.DifficultySettings(Difficulty.NORMAL, false, false), true,
                    WorldDataConfiguration.DEFAULT);
            *///?} else {
            LevelSettings settings = new LevelSettings(w.name(), GameType.CREATIVE, false, Difficulty.NORMAL, true,
                    //? if >=1.21.11 {
                    /*new GameRules(WorldDataConfiguration.DEFAULT.enabledFeatures()), WorldDataConfiguration.DEFAULT);
                    *///?} else {
                    new GameRules(), WorldDataConfiguration.DEFAULT);
                    //?}
            //?}
            McCompat.createWorld(mc, w.name(), settings, new WorldOptions(w.seed(), true, false));
        } else {
            reply(current, false, Map.of("error", "no world " + w.name() + " (world " + w.name()
                    + " create <seed> makes it)"));
            return true;
        }
        return false;
    }

    private void onFrame() {
        long now = System.nanoTime();
        if (lastFrameNanos != 0) {
            frameMillis.add((now - lastFrameNanos) / 1e6);
            measureLeft--;
        }
        lastFrameNanos = now;
    }

    private void endMeasure(Command.Measure m) {
        double[] sorted = frameMillis.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        Map<String, Object> fields = new LinkedHashMap<>();
        Path file = dir().resolve("measures").resolve(m.name() + ".csv");
        StringBuilder csv = new StringBuilder("frame_ms\n");
        for (double ms : frameMillis) {
            csv.append(String.format(Locale.ROOT, "%.4f%n", ms));
        }
        try {
            Files.writeString(file, csv.toString(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            reply(current, false, Map.of("error", String.valueOf(ex.getMessage())));
            return;
        }
        double mean = Arrays.stream(sorted).average().orElse(0);
        fields.put("path", file.toString());
        fields.put("frames", sorted.length);
        fields.put("meanMs", round2(mean));
        fields.put("fps", round2(mean > 0 ? 1000 / mean : 0));
        fields.put("medianMs", round2(percentile(sorted, 0.5)));
        fields.put("p99Ms", round2(percentile(sorted, 0.99)));
        reply(current, true, fields);
    }

    private static double percentile(double[] sorted, double p) {
        if (sorted.length == 0) {
            return 0;
        }
        return sorted[Math.min(sorted.length - 1, (int) Math.floor(p * (sorted.length - 1)))];
    }

    private static double round2(double v) {
        return Math.round(v * 100) / 100.0;
    }

    /** The screenshot in flight: its reply fields once written, or an {@code error} field. */
    private volatile Map<String, Object> shot;
    private boolean shotStarted;

    /**
     * The last frame of the main render target, as the game's own screenshot
     * reads it, written to {@code shots/<name>.png}; {@code done} gets the
     * reply's fields. Up to 1.21.4 at once; since 1.21.5 the game reads the
     * frame back from the GPU and hands it over a frame or two later.
     */
    private void captureShot(Minecraft mc, String name, java.util.function.Consumer<Map<String, Object>> done) {
        Path file = inbox.shots().resolve(name + ".png");
        try {
            //? if >=1.21.11 {
            /*Screenshot.takeScreenshot(mc.getMainRenderTarget(), image -> {
                try (image) {
                    done.accept(writeShot(image, file));
                } catch (IOException | RuntimeException ex) {
                    done.accept(shotFailed(name, ex));
                }
            });
            *///?} else {
            try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                done.accept(writeShot(image, file));
            }
            //?}
        } catch (Exception ex) { // IOException up to 1.21.4, the game's own exceptions since
            done.accept(shotFailed(name, ex));
        }
    }

    private static Map<String, Object> writeShot(NativeImage image, Path file) throws IOException {
        image.writeToFile(file);
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("path", file.toAbsolutePath().toString());
        fields.put("width", image.getWidth());
        fields.put("height", image.getHeight());
        return fields;
    }

    private static Map<String, Object> shotFailed(String name, Exception ex) {
        Rehearsal.LOG.warn("Rehearsal: screenshot {} failed", name, ex);
        return Map.of("error", String.valueOf(ex.getMessage()));
    }

    /** Loads the flight and goes to its start; true when it is already done (it failed). */
    private boolean startReplay(Minecraft mc, Command.Replay r) {
        Path file = dir().resolve("flights").resolve(r.name() + FlightPath.SUFFIX);
        FlightPath path;
        try {
            path = FlightPath.read(file);
        } catch (IOException ex) {
            reply(current, false, Map.of("error", String.valueOf(ex.getMessage())));
            return true;
        }
        LocalPlayer p = mc.player;
        String dimension = p.level().dimension().location().toString();
        if (!dimension.equals(path.dimension())) {
            reply(current, false, Map.of("error", "the flight is in " + path.dimension() + ", the player in " + dimension));
            return true;
        }
        replay = path;
        replayAt = 0;
        replayPlayed = 0;
        FlightPath.Sample first = path.sample(0);
        waitUntilTick = ticks;
        if (p.position().distanceTo(new Vec3(first.x(), first.y(), first.z())) > REPLAY_TELEPORT_DISTANCE) {
            // A long first step would be refused by a remote server as moving too fast.
            p.connection.sendCommand(new Command.Teleport(first.x(), first.y(), first.z(), first.yaw(),
                    first.pitch()).asCommand());
            chat.sent(ticks);
            waitUntilTick = ticks + REPLAY_TELEPORT_TICKS;
        }
        if (r.every() > 0 && !guiHidden(mc)) {
            hudWas = false;
            setGuiHidden(mc, true);
            hudHidden = true;
        }
        Rehearsal.LOG.info("Rehearsal: replaying {} ({} ticks at speed {})", file, path.ticks(), r.speed());
        return false;
    }

    /** One tick of the replay: the camera where the flight had it; true once the flight is over. */
    private boolean stepReplay(Minecraft mc, Command.Replay r) {
        if (ticks < waitUntilTick) {
            return false;
        }
        LocalPlayer p = mc.player;
        if (p == null) {
            endReplay(mc);
            reply(current, false, Map.of("error", "the player left the world", "ticks", replayPlayed));
            return true;
        }
        if (replayPlayed == 0) {
            replayStart = System.nanoTime();
        }
        FlightPath.Sample s = replay.at(replayAt);
        // Set at the end of the tick: the next tick keeps it as the old position, so frames interpolate.
        p.setDeltaMovement(Vec3.ZERO);
        p.setPos(s.x(), s.y(), s.z());
        p.setYRot(s.yaw());
        p.setXRot(s.pitch());
        p.setYHeadRot(s.yaw());
        if (r.every() > 0 && replayPlayed % r.every() == 0) {
            captureShot(mc, String.format(Locale.ROOT, "%s-%05d", r.name(), replayPlayed), fields -> {
            });
        }
        replayPlayed++;
        replayAt += r.speed();
        if (replayAt <= replay.ticks() - 1 + 1e-9) {
            return false;
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("ticks", replayPlayed);
        fields.put("seconds", Math.round((System.nanoTime() - replayStart) / 1e8) / 10.0);
        fields.putAll(extensions.state());
        endReplay(mc);
        reply(current, true, fields);
        return true;
    }

    private void endReplay(Minecraft mc) {
        replay = null;
        if (hudHidden) {
            setGuiHidden(mc, hudWas);
            hudHidden = false;
        }
    }

    private Map<String, Object> state(Minecraft mc) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("tick", ticks);
        fields.put("fps", mc.getFps());
        LocalPlayer p = mc.player;
        fields.put("inWorld", p != null);
        if (p != null) {
            fields.put("dimension", p.level().dimension().location().toString());
            fields.put("x", Math.round(p.getX() * 100) / 100.0);
            fields.put("y", Math.round(p.getY() * 100) / 100.0);
            fields.put("z", Math.round(p.getZ() * 100) / 100.0);
            fields.put("yaw", Math.round(p.getYRot() * 10) / 10.0);
            fields.put("pitch", Math.round(p.getXRot() * 10) / 10.0);
            fields.put("chunksBuilt", McCompat.allSectionsBuilt(mc));
        }
        // The title: class names are obfuscated in a production Fabric game.
        fields.put("screen", mc.screen == null ? "none" : mc.screen.getTitle().getString());
        fields.putAll(extensions.state());
        return fields;
    }

    private void reply(Inbox.Entry e, boolean ok, Map<String, ?> fields) {
        Rehearsal.LOG.info("Rehearsal: {} line {} '{}': {}", e.file(), e.line(), e.text(), ok ? "ok" : "failed");
        if (!ok) {
            scenarioFailures++;
        }
        try {
            inbox.reply(e, ok, fields);
        } catch (IOException ex) {
            Rehearsal.LOG.warn("Rehearsal: writing the reply failed", ex);
        }
    }

    /** A scenario's end: DONE or FAILED in the folder with the reason, then the game closes. */
    private void finish(Minecraft mc, boolean ok, String reason) {
        try {
            Files.writeString(dir().resolve(ok ? "DONE" : "FAILED"), reason + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            Rehearsal.LOG.warn("Rehearsal: writing the result failed", e);
        }
        Rehearsal.LOG.info("Rehearsal scenario {}: {}", ok ? "done" : "FAILED", reason);
        queue.clear();
        mc.stop();
    }

    /** Whether the HUD is hidden (F1): an option up to 26.1, the HUD's own state since 26.2. */
    private static boolean guiHidden(Minecraft mc) {
        //? if >=26.2 {
        /*return mc.gui.hud.isHidden();
        *///?} else {
        return mc.options.hideGui;
        //?}
    }

    private static void setGuiHidden(Minecraft mc, boolean hidden) {
        //? if >=26.2 {
        /*if (mc.gui.hud.isHidden() != hidden) {
            mc.gui.hud.toggle();
        }
        *///?} else {
        mc.options.hideGui = hidden;
        //?}
    }
}
