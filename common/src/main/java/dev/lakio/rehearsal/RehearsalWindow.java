package dev.lakio.rehearsal;

//? if >=26.3 {
/*import org.lwjgl.sdl.SDLHints;
import org.lwjgl.sdl.SDLProperties;
import org.lwjgl.sdl.SDLVideo;
*///?} else {
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeWin32;
//?}
import org.lwjgl.system.Platform;
import org.lwjgl.system.windows.User32;

import java.util.Locale;

/**
 * Keeps a test client out of the user's way: with
 * {@code -Drehearsal.window=minimized} the game window goes to the taskbar,
 * with {@code background} behind every other window; in both, without the
 * keyboard focus, so it never takes the mouse. The game still draws into
 * its own framebuffer, which the screenshots read.
 *
 * <p>NeoForge's early loading window is created before any mod runs and
 * takes the focus: a launch script turns it off ({@code earlyWindowControl =
 * false} in {@code config/fml.toml}) for such a run.
 */
public final class RehearsalWindow {

    public enum Mode { NORMAL, MINIMIZED, BACKGROUND }

    /** The launch mode; {@link Mode#NORMAL} without the property or with Rehearsal off. */
    public static final Mode LAUNCH = launchMode();

    private RehearsalWindow() {
    }

    private static Mode launchMode() {
        String value = System.getProperty("rehearsal.window", "");
        if (!Rehearsal.ENABLED || value.isEmpty()) {
            return Mode.NORMAL;
        }
        try {
            return Mode.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            Rehearsal.LOG.warn("Unknown rehearsal.window '{}' (minimized, background): left as it is", value);
            return Mode.NORMAL;
        }
    }

    /** Before the game creates its window. */
    public static void beforeCreate() {
        if (LAUNCH != Mode.NORMAL) {
            //? if >=26.3 {
            /*// Since 26.3 the window is SDL3's: shown without being activated.
            SDLHints.SDL_SetHint(SDLHints.SDL_HINT_WINDOW_ACTIVATE_WHEN_SHOWN, "0");
            *///?} else {
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
            //?}
        }
    }

    /** Once the game holds its window, at launch. */
    public static void afterCreate(long window) {
        if (LAUNCH != Mode.NORMAL) {
            boolean focused = focused(window);
            apply(window, LAUNCH);
            Rehearsal.LOG.info("Rehearsal window: {} at launch (it had the focus: {})",
                    LAUNCH.name().toLowerCase(Locale.ROOT), focused);
        }
    }

    //? if >=26.3 {
    /*// An SDL event that closes the game reached the window: logged with the window's state.
    public static void closeEvent(long window, int type) {
        String name = type == 256 ? "quit" : type == 257 ? "terminating" : "window close request";
        long flags = SDLVideo.SDL_GetWindowFlags(window);
        Rehearsal.LOG.warn("Rehearsal: SDL {} event ({}), the window {}minimized, {}with the input focus, flags 0x{}",
                name, type, (flags & SDLVideo.SDL_WINDOW_MINIMIZED) != 0 ? "" : "not ",
                (flags & SDLVideo.SDL_WINDOW_INPUT_FOCUS) != 0 ? "" : "not ", Long.toHexString(flags));
    }
    *///?}

    /** After a loader showed the window again (NeoForge 26.3's hand-off): the launch mode once more. */
    public static void afterHandoff(long window) {
        boolean focused = focused(window);
        apply(window, LAUNCH);
        Rehearsal.LOG.info("Rehearsal window: {} again after the loader showed it (it had the focus: {})",
                LAUNCH.name().toLowerCase(Locale.ROOT), focused);
    }

    /**
     * Puts the window in {@code mode} without taking the focus. Leaving a
     * focused window hands the focus to the window under it, as a click on
     * the minimize button does. {@link Mode#NORMAL} restores it in front,
     * focused: the user asked to see it.
     */
    public static void apply(long window, Mode mode) {
        //? if >=26.3 {
        /*SDLHints.SDL_SetHint(SDLHints.SDL_HINT_WINDOW_ACTIVATE_WHEN_SHOWN, mode == Mode.NORMAL ? "1" : "0");
        if (mode == Mode.NORMAL) {
            SDLVideo.SDL_RestoreWindow(window);
            SDLVideo.SDL_RaiseWindow(window);
            return;
        }
        *///?} else {
        GLFW.glfwSetWindowAttrib(window, GLFW.GLFW_FOCUS_ON_SHOW, mode == Mode.NORMAL ? GLFW.GLFW_TRUE : GLFW.GLFW_FALSE);
        if (mode == Mode.NORMAL) {
            GLFW.glfwRestoreWindow(window);
            GLFW.glfwFocusWindow(window);
            return;
        }
        //?}
        boolean focused = focused(window);
        if (Platform.get() != Platform.WINDOWS) {
            //? if >=26.3 {
            /*SDLVideo.SDL_MinimizeWindow(window); // no z-order call outside Windows: the taskbar for both
            *///?} else {
            GLFW.glfwIconifyWindow(window); // no z-order call outside Windows: the taskbar for both
            //?}
            return;
        }
        //? if >=26.3 {
        /*long hwnd = SDLProperties.SDL_GetPointerProperty(SDLVideo.SDL_GetWindowProperties(window),
                SDLVideo.SDL_PROP_WINDOW_WIN32_HWND_POINTER, 0L);
        *///?} else {
        long hwnd = GLFWNativeWin32.glfwGetWin32Window(window);
        //?}
        if (mode == Mode.MINIMIZED) {
            User32.ShowWindow(hwnd, focused ? User32.SW_MINIMIZE : User32.SW_SHOWMINNOACTIVE);
            return;
        }
        if (focused) {
            User32.ShowWindow(hwnd, User32.SW_MINIMIZE); // hands the focus back
        }
        User32.ShowWindow(hwnd, User32.SW_SHOWNOACTIVATE);
        //? if >=26.1 {
        /*// LWJGL 3.4 (26.1) takes a buffer for the last error first; none is read.
        User32.SetWindowPos(null, hwnd, User32.HWND_BOTTOM, 0, 0, 0, 0,
                User32.SWP_NOMOVE | User32.SWP_NOSIZE | User32.SWP_NOACTIVATE);
        *///?} else {
        User32.SetWindowPos(hwnd, User32.HWND_BOTTOM, 0, 0, 0, 0,
                User32.SWP_NOMOVE | User32.SWP_NOSIZE | User32.SWP_NOACTIVATE);
        //?}
    }

    /** Whether the window has the keyboard focus (GLFW up to 26.2, SDL3 since 26.3). */
    private static boolean focused(long window) {
        //? if >=26.3 {
        /*// SDL's flag follows its events: at launch, before they are pumped, it may lag.
        return (SDLVideo.SDL_GetWindowFlags(window) & SDLVideo.SDL_WINDOW_INPUT_FOCUS) != 0;
        *///?} else {
        return GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE;
        //?}
    }
}
