package dev.lakio.rehearsal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Rehearsal's switches, read once from JVM properties. The mod does nothing
 * unless a test run turns it on: {@code -Drehearsal=true} (the command
 * inbox) or {@code -Drehearsal.scenario=<file>} (a JSON scenario run at
 * launch, which also turns the inbox on).
 */
public final class Rehearsal {

    public static final String MOD_ID = "rehearsal";
    public static final Logger LOG = LoggerFactory.getLogger("Rehearsal");

    /** A JSON scenario to run at launch, or null. */
    public static final String SCENARIO = System.getProperty("rehearsal.scenario");
    public static final boolean ENABLED = Boolean.getBoolean("rehearsal") || SCENARIO != null;
    /** The inbox folder, relative to the game directory unless absolute; {@code rehearsal} by default. */
    public static final String DIR = System.getProperty("rehearsal.dir", "rehearsal");
    /** Extension classes, comma separated: the mods under test (see {@link Extensions}). */
    public static final String EXTENSIONS = System.getProperty("rehearsal.extensions", "");
    /** A scenario run gives up after this many minutes, writes FAILED and closes the game. */
    public static final int SCENARIO_TIMEOUT_MINUTES = Integer.getInteger("rehearsal.timeout", 45);

    private Rehearsal() {
    }
}
