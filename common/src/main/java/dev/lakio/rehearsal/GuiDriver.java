package dev.lakio.rehearsal;

import dev.lakio.rehearsal.core.Command;
import net.minecraft.client.Minecraft;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * The screen and input commands: right-clicking a block or an entity, reading the open
 * screen, clicking a slot, and a virtual mouse and keyboard. Clicks, wheel
 * turns and keys enter where the window's callbacks do, so the game treats
 * them as the user's: the loader's screen events fire and the mods listening
 * to them (a recipe viewer's keys) answer. The real mouse and keyboard are
 * not touched, and the window needs no focus.
 *
 * <p>Written for Minecraft 1.20.1 and 1.21.1, {@code drag} for 1.21.1 only.
 * Mouse and key events changed shape after them: on later versions every
 * method here fails with {@link #UNSUPPORTED} until it is ported. Inside the version blocks, types
 * are written out in full and comments are line comments, so a block can be
 * commented out whole. Client thread only.
 */
final class GuiDriver {

    static final String UNSUPPORTED =
            "screen and input commands are not on this Minecraft version yet (1.20.1 and 1.21.1 have them, drag 1.21.1 only)";

    /** The virtual cursor in GUI pixels; NaN while the real mouse is the cursor. */
    private static double cursorX = Double.NaN;
    private static double cursorY = Double.NaN;
    /** The controls {@code hold} keeps down, set again every tick (a screen opening releases every key). */
    private static final Set<String> HELD = new LinkedHashSet<>();

    private GuiDriver() {
    }

    /** Whether {@link #run} takes that command: it ends in the tick it starts. */
    static boolean runs(Command command) {
        return command instanceof Command.Use || command instanceof Command.UseEntity
                || command instanceof Command.Hold
                || command instanceof Command.Hotbar || command instanceof Command.ScreenInfo
                || command instanceof Command.Close || command instanceof Command.Slot
                || command instanceof Command.Cursor || command instanceof Command.Click
                || command instanceof Command.Scroll || command instanceof Command.Key
                || command instanceof Command.Type || command instanceof Command.Drag;
    }

    /** One screen or input command; a wrong use or a missing screen is its exception's message. */
    static Map<String, Object> run(Minecraft mc, Command command) {
        if (command instanceof Command.Use c) {
            return use(mc, c);
        } else if (command instanceof Command.UseEntity c) {
            return useEntity(mc, c);
        } else if (command instanceof Command.Hold c) {
            return hold(mc, c);
        } else if (command instanceof Command.Hotbar c) {
            return hotbar(mc, c);
        } else if (command instanceof Command.ScreenInfo) {
            return screen(mc);
        } else if (command instanceof Command.Close) {
            return close(mc);
        } else if (command instanceof Command.Slot c) {
            return slot(mc, c);
        } else if (command instanceof Command.Cursor c) {
            return cursor(mc, c);
        } else if (command instanceof Command.Click c) {
            return click(mc, c);
        } else if (command instanceof Command.Scroll c) {
            return scroll(mc, c);
        } else if (command instanceof Command.Drag c) {
            return drag(mc, c);
        } else if (command instanceof Command.Key c) {
            return key(mc, c);
        } else if (command instanceof Command.Type c) {
            return type(mc, c);
        }
        throw new IllegalStateException("not a screen command: " + command);
    }

    /** End of every client tick and of every frame: the virtual cursor stays where the test put it. */
    static void keep(Minecraft mc) {
        //? if <1.21.2 {
        if (!Double.isNaN(cursorX)) {
            com.mojang.blaze3d.platform.Window window = mc.getWindow();
            int guiWidth = window.getGuiScaledWidth();
            int guiHeight = window.getGuiScaledHeight();
            if (guiWidth > 0 && guiHeight > 0) {
                dev.lakio.rehearsal.mixin.MouseHandlerAccess mouse =
                        (dev.lakio.rehearsal.mixin.MouseHandlerAccess) mc.mouseHandler;
                mouse.rehearsal$setXpos(cursorX * window.getScreenWidth() / guiWidth);
                mouse.rehearsal$setYpos(cursorY * window.getScreenHeight() / guiHeight);
            }
        }
        //?}
    }

    /** End of every client tick: the held controls stay down while no screen is open. */
    static void tick(Minecraft mc) {
        //? if <1.21.2 {
        if (mc.screen == null && mc.player != null) {
            for (String key : HELD) {
                mapping(mc, key).setDown(true);
            }
        }
        //?}
        keep(mc);
    }

    /** Right-clicks a block with the main hand, on {@code face} or on the face turned to the player. */
    static Map<String, Object> use(Minecraft mc, Command.Use use) {
        //? if <1.21.2 {
        net.minecraft.client.player.LocalPlayer player = mc.player;
        net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(use.x(), use.y(), use.z());
        net.minecraft.world.phys.Vec3 center = net.minecraft.world.phys.Vec3.atCenterOf(pos);
        net.minecraft.world.phys.Vec3 eye = player.getEyePosition();
        double distance = eye.distanceTo(center);
        if (distance > 5) {
            throw new IllegalStateException(String.format(java.util.Locale.ROOT,
                    "the block is %.1f blocks away: tp within 5 of it first", distance));
        }
        net.minecraft.core.Direction face = use.face() != null ? net.minecraft.core.Direction.byName(use.face())
                : nearestFace(eye.x - center.x, eye.y - center.y, eye.z - center.z);
        net.minecraft.world.phys.Vec3 hit = center.add(face.getStepX() * 0.5, face.getStepY() * 0.5,
                face.getStepZ() * 0.5);
        net.minecraft.world.InteractionResult result = mc.gameMode.useItemOn(player,
                net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(hit, face, pos, false));
        if (result.shouldSwing()) {
            player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("block", net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getKey(player.level().getBlockState(pos).getBlock()).toString());
        fields.put("face", face.getName());
        fields.put("result", result.name().toLowerCase(java.util.Locale.ROOT));
        return fields;
        //?} else {
        /*throw new IllegalStateException(UNSUPPORTED);
        *///?}
    }

    /**
     * Right-clicks the nearest entity of that type within the player's reach with the main hand, as a
     * click with the crosshair on it does: the entity's answer at the point aimed at, then its plain one.
     */
    static Map<String, Object> useEntity(Minecraft mc, Command.UseEntity use) {
        //? if <1.21.2 {
        net.minecraft.client.player.LocalPlayer player = mc.player;
        net.minecraft.world.entity.EntityType<?> type = net.minecraft.world.entity.EntityType.byString(use.type())
                .orElseThrow(() -> new IllegalArgumentException("no entity type '" + use.type() + "'"));
        net.minecraft.world.phys.Vec3 eye = player.getEyePosition();
        net.minecraft.world.entity.Entity nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (net.minecraft.world.entity.Entity entity : mc.level.entitiesForRendering()) {
            if (entity != player && entity.getType() == type && entity.isAlive()) {
                double distance = Math.sqrt(entity.getBoundingBox().distanceToSqr(eye));
                if (distance < nearestDistance) {
                    nearest = entity;
                    nearestDistance = distance;
                }
            }
        }
        if (nearest == null) {
            throw new IllegalStateException("no " + use.type() + " in the loaded world");
        }
        // The reach a click with the crosshair has; the server allows one block more.
        double reach = McCompat.entityReach(mc);
        if (nearestDistance >= reach) {
            throw new IllegalStateException(String.format(java.util.Locale.ROOT,
                    "the nearest %s is %.1f blocks away, beyond the %.1f of reach: tp nearer first",
                    use.type(), nearestDistance, reach));
        }
        net.minecraft.world.phys.Vec3 center = nearest.getBoundingBox().getCenter();
        net.minecraft.world.phys.Vec3 hit = nearest.getBoundingBox().clip(eye, center).orElse(center);
        net.minecraft.world.InteractionHand hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        net.minecraft.world.InteractionResult result = mc.gameMode.interactAt(player, nearest,
                new net.minecraft.world.phys.EntityHitResult(nearest, hit), hand);
        if (!result.consumesAction()) {
            result = mc.gameMode.interact(player, nearest, hand);
        }
        if (result.shouldSwing()) {
            player.swing(hand);
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("entity", use.type());
        fields.put("id", nearest.getId());
        fields.put("distance", Math.round(nearestDistance * 10) / 10.0);
        fields.put("result", result.name().toLowerCase(java.util.Locale.ROOT));
        return fields;
        //?} else {
        /*throw new IllegalStateException(UNSUPPORTED);
        *///?}
    }

    //? if <1.21.2 {
    private static net.minecraft.core.Direction nearestFace(double dx, double dy, double dz) {
        double ax = Math.abs(dx);
        double ay = Math.abs(dy);
        double az = Math.abs(dz);
        if (ay >= ax && ay >= az) {
            return dy >= 0 ? net.minecraft.core.Direction.UP : net.minecraft.core.Direction.DOWN;
        }
        if (ax >= az) {
            return dx >= 0 ? net.minecraft.core.Direction.EAST : net.minecraft.core.Direction.WEST;
        }
        return dz >= 0 ? net.minecraft.core.Direction.SOUTH : net.minecraft.core.Direction.NORTH;
    }

    private static net.minecraft.client.KeyMapping mapping(Minecraft mc, String key) {
        net.minecraft.client.Options o = mc.options;
        return switch (key) {
            case "sneak" -> o.keyShift;
            case "sprint" -> o.keySprint;
            case "jump" -> o.keyJump;
            case "use" -> o.keyUse;
            case "attack" -> o.keyAttack;
            case "forward" -> o.keyUp;
            case "back" -> o.keyDown;
            case "left" -> o.keyLeft;
            case "right" -> o.keyRight;
            default -> throw new IllegalArgumentException("not a control: " + key);
        };
    }

    // The open screen as a container screen, or a failed command.
    private static net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> container(Minecraft mc) {
        if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
            return screen;
        }
        throw new IllegalStateException(mc.screen == null ? "no screen is open"
                : "the open screen holds no slots: " + mc.screen.getTitle().getString());
    }

    private static net.minecraft.world.inventory.Slot slotOf(
            net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen, int index) {
        java.util.List<net.minecraft.world.inventory.Slot> slots = screen.getMenu().slots;
        if (index >= slots.size()) {
            throw new IllegalArgumentException("the screen has " + slots.size() + " slots (0 to "
                    + (slots.size() - 1) + ")");
        }
        return slots.get(index);
    }

    private static String describe(net.minecraft.world.item.ItemStack stack) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()) + " x" + stack.getCount();
    }
    //?}

    /** Keeps a control down, lets it go, or lets every held one go ({@code key} null). */
    static Map<String, Object> hold(Minecraft mc, Command.Hold hold) {
        //? if <1.21.2 {
        if (hold.key() == null) {
            for (String key : HELD) {
                mapping(mc, key).setDown(false);
            }
            HELD.clear();
        } else {
            mapping(mc, hold.key()).setDown(hold.down());
            if (hold.down()) {
                HELD.add(hold.key());
            } else {
                HELD.remove(hold.key());
            }
        }
        return Map.of("held", String.join(",", HELD));
        //?} else {
        /*throw new IllegalStateException(UNSUPPORTED);
        *///?}
    }

    static Map<String, Object> hotbar(Minecraft mc, Command.Hotbar hotbar) {
        //? if <1.21.2 {
        mc.player.getInventory().selected = hotbar.slot();
        return Map.of("item", describe(mc.player.getInventory().getSelected()));
        //?} else {
        /*throw new IllegalStateException(UNSUPPORTED);
        *///?}
    }

    /** What is open: the screen's title and class, the GUI's size, and a container's menu, frame and items. */
    static Map<String, Object> screen(Minecraft mc) {
        //? if <1.21.2 {
        Map<String, Object> fields = new LinkedHashMap<>();
        net.minecraft.client.gui.screens.Screen screen = mc.screen;
        fields.put("open", screen != null);
        fields.put("guiWidth", mc.getWindow().getGuiScaledWidth());
        fields.put("guiHeight", mc.getWindow().getGuiScaledHeight());
        if (screen == null) {
            return fields;
        }
        fields.put("title", screen.getTitle().getString());
        // Class names are obfuscated in a production Fabric game: the title and the menu identify a screen there.
        fields.put("class", screen.getClass().getName());
        if (screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> held) {
            dev.lakio.rehearsal.mixin.ContainerScreenAccess frame = (dev.lakio.rehearsal.mixin.ContainerScreenAccess) held;
            net.minecraft.world.inventory.AbstractContainerMenu menu = held.getMenu();
            String type;
            try {
                type = String.valueOf(net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(menu.getType()));
            } catch (UnsupportedOperationException e) {
                type = "none"; // the player's own inventory has no menu type
            }
            fields.put("menu", type);
            fields.put("left", frame.rehearsal$leftPos());
            fields.put("top", frame.rehearsal$topPos());
            fields.put("width", frame.rehearsal$imageWidth());
            fields.put("height", frame.rehearsal$imageHeight());
            fields.put("slots", menu.slots.size());
            Map<String, Object> items = new LinkedHashMap<>();
            for (int i = 0; i < menu.slots.size(); i++) {
                net.minecraft.world.item.ItemStack stack = menu.slots.get(i).getItem();
                if (!stack.isEmpty()) {
                    items.put(Integer.toString(i), describe(stack));
                }
            }
            fields.put("items", items);
            if (!menu.getCarried().isEmpty()) {
                fields.put("carried", describe(menu.getCarried()));
            }
        }
        if (!Double.isNaN(cursorX)) {
            fields.put("cursorX", cursorX);
            fields.put("cursorY", cursorY);
        }
        return fields;
        //?} else {
        /*throw new IllegalStateException(UNSUPPORTED);
        *///?}
    }

    /** Whether a screen is open; false on a version the screen commands do not cover. */
    static boolean screenOpen(Minecraft mc) {
        //? if <1.21.2 {
        return mc.screen != null;
        //?} else {
        /*throw new IllegalStateException(UNSUPPORTED);
        *///?}
    }

    static Map<String, Object> close(Minecraft mc) {
        //? if <1.21.2 {
        if (mc.screen == null) {
            throw new IllegalStateException("no screen is open");
        }
        String title = mc.screen.getTitle().getString();
        if (mc.player != null && mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) {
            mc.player.closeContainer();
        } else {
            mc.setScreen(null);
        }
        return Map.of("closed", title);
        //?} else {
        /*throw new IllegalStateException(UNSUPPORTED);
        *///?}
    }

    /** Clicks a slot of the open container: the same request a mouse click on it sends. */
    static Map<String, Object> slot(Minecraft mc, Command.Slot click) {
        //? if <1.21.2 {
        net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen = container(mc);
        slotOf(screen, click.index());
        int button = click.click() == Command.SlotClick.RIGHT ? 1 : click.click() == Command.SlotClick.MIDDLE ? 2 : 0;
        net.minecraft.world.inventory.ClickType type = switch (click.click()) {
            case LEFT, RIGHT -> net.minecraft.world.inventory.ClickType.PICKUP;
            case SHIFT -> net.minecraft.world.inventory.ClickType.QUICK_MOVE;
            case MIDDLE -> net.minecraft.world.inventory.ClickType.CLONE;
            case DROP -> net.minecraft.world.inventory.ClickType.THROW;
        };
        mc.gameMode.handleInventoryMouseClick(screen.getMenu().containerId, click.index(), button, type, mc.player);
        Map<String, Object> fields = new LinkedHashMap<>();
        net.minecraft.world.item.ItemStack now = screen.getMenu().slots.get(click.index()).getItem();
        fields.put("slot", now.isEmpty() ? "empty" : describe(now));
        net.minecraft.world.item.ItemStack carried = screen.getMenu().getCarried();
        fields.put("carried", carried.isEmpty() ? "empty" : describe(carried));
        return fields;
        //?} else {
        /*throw new IllegalStateException(UNSUPPORTED);
        *///?}
    }

    /** Moves the virtual cursor, or gives the real mouse back. */
    static Map<String, Object> cursor(Minecraft mc, Command.Cursor cursor) {
        //? if <1.21.2 {
        switch (cursor.target()) {
            case OFF -> {
                cursorX = Double.NaN;
                cursorY = Double.NaN;
                return Map.of("cursor", "off");
            }
            case SCREEN -> {
                cursorX = cursor.x();
                cursorY = cursor.y();
            }
            case FRAME -> {
                dev.lakio.rehearsal.mixin.ContainerScreenAccess frame =
                        (dev.lakio.rehearsal.mixin.ContainerScreenAccess) container(mc);
                cursorX = frame.rehearsal$leftPos() + cursor.x();
                cursorY = frame.rehearsal$topPos() + cursor.y();
            }
            case SLOT -> {
                net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen = container(mc);
                net.minecraft.world.inventory.Slot slot = slotOf(screen, (int) cursor.x());
                dev.lakio.rehearsal.mixin.ContainerScreenAccess frame =
                        (dev.lakio.rehearsal.mixin.ContainerScreenAccess) screen;
                cursorX = frame.rehearsal$leftPos() + slot.x + 8;
                cursorY = frame.rehearsal$topPos() + slot.y + 8;
            }
        }
        keep(mc);
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("x", cursorX);
        fields.put("y", cursorY);
        return fields;
        //?} else {
        /*throw new IllegalStateException(UNSUPPORTED);
        *///?}
    }

    //? if <1.21.2 {
    // Clicks and wheel turns need a place and a screen: in the world, a press would grab the user's mouse.
    private static dev.lakio.rehearsal.mixin.MouseHandlerAccess aimedMouse(Minecraft mc, String what) {
        if (mc.screen == null) {
            throw new IllegalStateException(what + " needs an open screen (in the world: use, hold, hotbar)");
        }
        if (Double.isNaN(cursorX)) {
            throw new IllegalStateException(what + " needs the virtual cursor: place it with cursor first");
        }
        keep(mc);
        return (dev.lakio.rehearsal.mixin.MouseHandlerAccess) mc.mouseHandler;
    }
    //?}

    /** A mouse press and release at the virtual cursor. */
    static Map<String, Object> click(Minecraft mc, Command.Click click) {
        //? if <1.21.2 {
        dev.lakio.rehearsal.mixin.MouseHandlerAccess mouse = aimedMouse(mc, "click");
        long window = mc.getWindow().getWindow();
        String before = mc.screen.getTitle().getString();
        int mods = dev.lakio.rehearsal.core.HeldModifiers.bits(click.shift(), click.ctrl(), click.alt());
        // Down for the event and for whoever asks the keyboard while it is handled.
        dev.lakio.rehearsal.core.HeldModifiers.set(mods);
        try {
            mouse.rehearsal$onPress(window, click.button(), 1, mods);
            mouse.rehearsal$onPress(window, click.button(), 0, mods);
        } finally {
            dev.lakio.rehearsal.core.HeldModifiers.set(0);
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("x", cursorX);
        fields.put("y", cursorY);
        fields.put("screen", mc.screen == null ? "none" : mc.screen.getTitle().getString());
        fields.put("screenChanged", mc.screen == null || !before.equals(mc.screen.getTitle().getString()));
        return fields;
        //?} else {
        /*throw new IllegalStateException(UNSUPPORTED);
        *///?}
    }

    /**
     * A press at the virtual cursor, a move in steps of at most
     * {@link Command#DRAG_STEP} GUI pixels, a release where it ends; the
     * cursor stays there. Each step goes where the game turns the window's
     * mouse moves into the screen's moved and dragged events, the loader's
     * events included. That path runs only while the window is active, so a
     * step marks it active for its own length when it is not (the
     * background test window): nothing else runs meanwhile.
     */
    static Map<String, Object> drag(Minecraft mc, Command.Drag drag) {
        //? if >=1.21 && <1.21.2 {
        dev.lakio.rehearsal.mixin.MouseHandlerAccess mouse = aimedMouse(mc, "drag");
        long window = mc.getWindow().getWindow();
        com.mojang.blaze3d.platform.Window frame = mc.getWindow();
        double toScreenX = (double) frame.getScreenWidth() / frame.getGuiScaledWidth();
        double toScreenY = (double) frame.getScreenHeight() / frame.getGuiScaledHeight();
        double startX = cursorX;
        double startY = cursorY;
        int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(drag.dx()), Math.abs(drag.dy())) / Command.DRAG_STEP));
        mouse.rehearsal$onPress(window, drag.button(), 1, 0);
        try {
            for (int i = 1; i <= steps; i++) {
                double x = startX + drag.dx() * i / steps;
                double y = startY + drag.dy() * i / steps;
                mouse.rehearsal$setAccumulatedDX((x - cursorX) * toScreenX);
                mouse.rehearsal$setAccumulatedDY((y - cursorY) * toScreenY);
                cursorX = x;
                cursorY = y;
                keep(mc);
                boolean active = mc.isWindowActive();
                if (!active) {
                    mc.setWindowActive(true);
                }
                try {
                    mc.mouseHandler.handleAccumulatedMovement();
                } finally {
                    if (!active) {
                        mc.setWindowActive(false);
                    }
                }
            }
        } finally {
            mouse.rehearsal$onPress(window, drag.button(), 0, 0);
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("x", cursorX);
        fields.put("y", cursorY);
        fields.put("steps", steps);
        return fields;
        //?} else if <1.21 {
        /*// 1.20.1 hands a drag to the screen inside the mouse's move handler, not from the accumulated movement.
        throw new IllegalStateException("drag is not on Minecraft 1.20.1 yet");
        *///?} else {
        /*throw new IllegalStateException(UNSUPPORTED);
        *///?}
    }

    static Map<String, Object> scroll(Minecraft mc, Command.Scroll scroll) {
        //? if <1.21.2 {
        aimedMouse(mc, "scroll").rehearsal$onScroll(mc.getWindow().getWindow(), 0, scroll.amount());
        return Map.of("amount", scroll.amount());
        //?} else {
        /*throw new IllegalStateException(UNSUPPORTED);
        *///?}
    }

    /** A key press and release. Its modifiers go with the event, and are down for code asking the keyboard itself. */
    static Map<String, Object> key(Minecraft mc, Command.Key key) {
        //? if <1.21.2 {
        com.mojang.blaze3d.platform.InputConstants.Key input;
        try {
            input = com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard." + key.name());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("not a key name: " + key.name()
                    + " (the game's names: e, escape, enter, space, f3, left.shift, keypad.1, ...)");
        }
        if (mc.screen == null && key.name().equals("escape")) {
            throw new IllegalStateException("escape with no screen open would pause the game");
        }
        int mods = dev.lakio.rehearsal.core.HeldModifiers.bits(key.shift(), key.ctrl(), key.alt());
        long window = mc.getWindow().getWindow();
        keep(mc);
        dev.lakio.rehearsal.core.HeldModifiers.set(mods);
        try {
            mc.keyboardHandler.keyPress(window, input.getValue(), 0, 1, mods);
            mc.keyboardHandler.keyPress(window, input.getValue(), 0, 0, mods);
        } finally {
            dev.lakio.rehearsal.core.HeldModifiers.set(0);
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("code", input.getValue());
        fields.put("screen", mc.screen == null ? "none" : mc.screen.getTitle().getString());
        return fields;
        //?} else {
        /*throw new IllegalStateException(UNSUPPORTED);
        *///?}
    }

    static Map<String, Object> type(Minecraft mc, Command.Type type) {
        //? if <1.21.2 {
        if (mc.screen == null) {
            throw new IllegalStateException("type needs an open screen");
        }
        dev.lakio.rehearsal.mixin.KeyboardHandlerAccess keyboard =
                (dev.lakio.rehearsal.mixin.KeyboardHandlerAccess) mc.keyboardHandler;
        long window = mc.getWindow().getWindow();
        type.text().codePoints().forEach(c -> keyboard.rehearsal$charTyped(window, c, 0));
        return Map.of("typed", type.text().length());
        //?} else {
        /*throw new IllegalStateException(UNSUPPORTED);
        *///?}
    }
}
