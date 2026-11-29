package nl.orbinuity.glass.event;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

public final class ClientRenderEvents {
    private ClientRenderEvents() {}

    public static final GlassEvent<HudPre> HUD_PRE = GlassEvent.create();
    public static final GlassEvent<HudPost> HUD_POST = GlassEvent.create();
    public static final GlassEvent<HudLayerPre> HUD_LAYER_PRE = GlassEvent.create();
    public static final GlassEvent<HudLayerPost> HUD_LAYER_POST = GlassEvent.create();

    public static final GlassEvent<ScreenOpen> SCREEN_OPEN = GlassEvent.create();
    public static final GlassEvent<ScreenInit> SCREEN_INIT_PRE = GlassEvent.create();
    public static final GlassEvent<ScreenInit> SCREEN_INIT_POST = GlassEvent.create();
    public static final GlassEvent<ScreenRenderPre> SCREEN_RENDER_PRE = GlassEvent.create();
    public static final GlassEvent<ScreenRenderPost> SCREEN_RENDER_POST = GlassEvent.create();
    public static final GlassEvent<ScreenClose> SCREEN_CLOSE = GlassEvent.create();

    public static final GlassEvent<LevelRender> LEVEL_RENDER_START = GlassEvent.create();
    public static final GlassEvent<LevelRender> LEVEL_RENDER_END = GlassEvent.create();
    public static final GlassEvent<BlockOutline> BLOCK_OUTLINE = GlassEvent.create();

    public static final GlassEvent<ComputeFov> COMPUTE_FOV = GlassEvent.create();
    public static final GlassEvent<ComputeCamera> COMPUTE_CAMERA = GlassEvent.create();

    public static final GlassEvent<PlaySound> PLAY_SOUND = GlassEvent.create();

    public enum HudLayer {
        CAMERA_OVERLAYS,
        CROSSHAIR,
        HOTBAR,
        ARMOR,
        HEALTH,
        FOOD,
        AIR,
        VEHICLE_HEALTH,
        EFFECTS,
        BOSS_OVERLAY,
        SLEEP_OVERLAY,
        DEMO_OVERLAY,
        SCOREBOARD,
        OVERLAY_MESSAGE,
        TITLE,
        CHAT,
        TAB_LIST,
        SUBTITLES,
        DEBUG_OVERLAY
    }

    public static final class HudPre extends CancellableEvent {
        private final GuiGraphicsExtractor graphics;
        private final DeltaTracker deltaTracker;

        public HudPre(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
            this.graphics = graphics;
            this.deltaTracker = deltaTracker;
        }

        public GuiGraphicsExtractor graphics() { return this.graphics; }
        public DeltaTracker deltaTracker() { return this.deltaTracker; }
    }

    public record HudPost(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {}

    public static final class HudLayerPre extends CancellableEvent {
        private final HudLayer layer;
        private final GuiGraphicsExtractor graphics;
        private final DeltaTracker deltaTracker;

        public HudLayerPre(HudLayer layer, GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
            this.layer = layer;
            this.graphics = graphics;
            this.deltaTracker = deltaTracker;
        }

        public HudLayer layer() { return this.layer; }
        public GuiGraphicsExtractor graphics() { return this.graphics; }
        public DeltaTracker deltaTracker() { return this.deltaTracker; }
    }

    public record HudLayerPost(HudLayer layer, GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {}

    public static final class ScreenOpen extends CancellableEvent {
        private final @Nullable Screen oldScreen;
        private @Nullable Screen newScreen;

        public ScreenOpen(@Nullable Screen oldScreen, @Nullable Screen newScreen) {
            this.oldScreen = oldScreen;
            this.newScreen = newScreen;
        }

        public @Nullable Screen oldScreen() { return this.oldScreen; }
        public @Nullable Screen newScreen() { return this.newScreen; }
        public void setNewScreen(@Nullable Screen newScreen) { this.newScreen = newScreen; }
    }

    public record ScreenInit(Screen screen, int width, int height) {}

    public static final class ScreenRenderPre extends CancellableEvent {
        private final Screen screen;
        private final GuiGraphicsExtractor graphics;
        private final int mouseX;
        private final int mouseY;
        private final float partialTick;

        public ScreenRenderPre(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            this.screen = screen;
            this.graphics = graphics;
            this.mouseX = mouseX;
            this.mouseY = mouseY;
            this.partialTick = partialTick;
        }

        public Screen screen() { return this.screen; }
        public GuiGraphicsExtractor graphics() { return this.graphics; }
        public int mouseX() { return this.mouseX; }
        public int mouseY() { return this.mouseY; }
        public float partialTick() { return this.partialTick; }
    }

    public record ScreenRenderPost(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {}
    public record ScreenClose(Screen screen) {}

    public record LevelRender(LevelRenderer levelRenderer, Camera camera, DeltaTracker deltaTracker) {}

    public static final class BlockOutline extends CancellableEvent {
        private final LevelRenderer levelRenderer;
        private final Camera camera;
        private final BlockHitResult hitResult;
        private final BlockPos pos;
        private final BlockState state;

        public BlockOutline(LevelRenderer levelRenderer, Camera camera, BlockHitResult hitResult, BlockPos pos, BlockState state) {
            this.levelRenderer = levelRenderer;
            this.camera = camera;
            this.hitResult = hitResult;
            this.pos = pos;
            this.state = state;
        }

        public LevelRenderer levelRenderer() { return this.levelRenderer; }
        public Camera camera() { return this.camera; }
        public BlockHitResult hitResult() { return this.hitResult; }
        public BlockPos pos() { return this.pos; }
        public BlockState state() { return this.state; }
    }

    public static final class ComputeFov {
        private final Camera camera;
        private final float partialTick;
        private float fov;

        public ComputeFov(Camera camera, float partialTick, float fov) {
            this.camera = camera;
            this.partialTick = partialTick;
            this.fov = fov;
        }

        public Camera camera() { return this.camera; }
        public float partialTick() { return this.partialTick; }
        public float fov() { return this.fov; }
        public void setFov(float fov) { this.fov = fov; }
    }

    public static final class ComputeCamera {
        private final Camera camera;
        private final float partialTick;
        private float yaw;
        private float pitch;
        private float roll;

        public ComputeCamera(Camera camera, float partialTick, float yaw, float pitch, float roll) {
            this.camera = camera;
            this.partialTick = partialTick;
            this.yaw = yaw;
            this.pitch = pitch;
            this.roll = roll;
        }

        public Camera camera() { return this.camera; }
        public float partialTick() { return this.partialTick; }
        public float yaw() { return this.yaw; }
        public void setYaw(float yaw) { this.yaw = yaw; }
        public float pitch() { return this.pitch; }
        public void setPitch(float pitch) { this.pitch = pitch; }
        public float roll() { return this.roll; }
        public void setRoll(float roll) { this.roll = roll; }
    }

    public static final class PlaySound extends CancellableEvent {
        private @Nullable SoundInstance sound;

        public PlaySound(SoundInstance sound) {
            this.sound = sound;
        }

        public @Nullable SoundInstance sound() { return this.sound; }
        public void setSound(@Nullable SoundInstance sound) { this.sound = sound; }
    }
}