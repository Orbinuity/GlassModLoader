package nl.orbinuity.glass.event;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import org.jspecify.annotations.Nullable;

public final class ClientInputEvents {
    private ClientInputEvents() {}

    public static final GlassEvent<Key> KEY = GlassEvent.create();
    public static final GlassEvent<CharTyped> CHAR_TYPED = GlassEvent.create();
    public static final GlassEvent<MouseButton> MOUSE_BUTTON = GlassEvent.create();
    public static final GlassEvent<MouseScroll> MOUSE_SCROLL = GlassEvent.create();
    public static final GlassEvent<MouseMove> MOUSE_MOVE = GlassEvent.create();
    public static final GlassEvent<ClickInput> CLICK_INPUT = GlassEvent.create();
    public static final GlassEvent<MovementInputUpdate> MOVEMENT_INPUT_UPDATE = GlassEvent.create();

    public enum ClickType {
        ATTACK,
        USE,
        PICK_BLOCK
    }

    public static final class Key extends CancellableEvent {
        private final long window;
        private final int key;
        private final int scancode;
        private final int action;
        private final int modifiers;

        public Key(long window, int key, int scancode, int action, int modifiers) {
            this.window = window;
            this.key = key;
            this.scancode = scancode;
            this.action = action;
            this.modifiers = modifiers;
        }

        public long window() { return this.window; }
        public int key() { return this.key; }
        public int scancode() { return this.scancode; }
        public int action() { return this.action; }
        public int modifiers() { return this.modifiers; }
    }

    public static final class CharTyped extends CancellableEvent {
        private final long window;
        private final int codePoint;
        private final int modifiers;

        public CharTyped(long window, int codePoint, int modifiers) {
            this.window = window;
            this.codePoint = codePoint;
            this.modifiers = modifiers;
        }

        public long window() { return this.window; }
        public int codePoint() { return this.codePoint; }
        public int modifiers() { return this.modifiers; }
    }

    public static final class MouseButton extends CancellableEvent {
        private final long window;
        private final int button;
        private final int action;
        private final int modifiers;

        public MouseButton(long window, int button, int action, int modifiers) {
            this.window = window;
            this.button = button;
            this.action = action;
            this.modifiers = modifiers;
        }

        public long window() { return this.window; }
        public int button() { return this.button; }
        public int action() { return this.action; }
        public int modifiers() { return this.modifiers; }
    }

    public static final class MouseScroll extends CancellableEvent {
        private final long window;
        private final double deltaX;
        private final double deltaY;

        public MouseScroll(long window, double deltaX, double deltaY) {
            this.window = window;
            this.deltaX = deltaX;
            this.deltaY = deltaY;
        }

        public long window() { return this.window; }
        public double deltaX() { return this.deltaX; }
        public double deltaY() { return this.deltaY; }
    }

    public record MouseMove(long window, double x, double y, double deltaX, double deltaY) {}

    public static final class ClickInput extends CancellableEvent {
        private final ClickType type;
        private final @Nullable InteractionHand hand;
        private boolean swingHand = true;

        public ClickInput(ClickType type, @Nullable InteractionHand hand) {
            this.type = type;
            this.hand = hand;
        }

        public ClickType type() { return this.type; }
        public @Nullable InteractionHand hand() { return this.hand; }
        public boolean shouldSwingHand() { return this.swingHand; }
        public void setSwingHand(boolean swingHand) { this.swingHand = swingHand; }
    }

    public record MovementInputUpdate(LocalPlayer player) {}
}