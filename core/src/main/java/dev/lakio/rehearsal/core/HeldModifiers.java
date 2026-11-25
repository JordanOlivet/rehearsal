package dev.lakio.rehearsal.core;

/**
 * The modifier keys a test's click or key press carries, for code that asks
 * the keyboard itself instead of reading the event ({@code Screen.hasShiftDown()},
 * a recipe viewer's "move everything" click). They count as down from the
 * press to the release of that one input, and never touch the real keyboard.
 *
 * <p>Bits and key codes are GLFW's: shift 1, control 2, alt 4; left and right
 * shift 340 and 344, control 341 and 345, alt 342 and 346.
 */
public final class HeldModifiers {

    public static final int SHIFT = 1;
    public static final int CTRL = 2;
    public static final int ALT = 4;

    private static volatile int down;

    private HeldModifiers() {
    }

    public static int bits(boolean shift, boolean ctrl, boolean alt) {
        return (shift ? SHIFT : 0) | (ctrl ? CTRL : 0) | (alt ? ALT : 0);
    }

    /** The modifiers down from now on; 0 lets them all go. */
    public static void set(int bits) {
        down = bits;
    }

    /** Whether a test holds this key down right now. */
    public static boolean holds(int keyCode) {
        int bits = down;
        if (bits == 0) {
            return false;
        }
        return switch (keyCode) {
            case 340, 344 -> (bits & SHIFT) != 0;
            case 341, 345 -> (bits & CTRL) != 0;
            case 342, 346 -> (bits & ALT) != 0;
            default -> false;
        };
    }
}
