package nl.orbinuity.glass.event;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

public final class ServerBlockEvents {
    private ServerBlockEvents() {}

    public static final GlassEvent<StartDestroy> START_DESTROY = GlassEvent.create();
    public static final GlassEvent<DestroyProgress> DESTROY_PROGRESS = GlassEvent.create();
    public static final GlassEvent<StopDestroy> STOP_DESTROY = GlassEvent.create();
    public static final GlassEvent<AbortDestroy> ABORT_DESTROY = GlassEvent.create();
    public static final GlassEvent<Break> BREAK = GlassEvent.create();
    public static final GlassEvent<Broken> BROKEN = GlassEvent.create();

    public static final GlassEvent<Place> PLACE = GlassEvent.create();
    public static final GlassEvent<Placed> PLACED = GlassEvent.create();

    public static final GlassEvent<Use> USE = GlassEvent.create();
    public static final GlassEvent<UseItemOn> USE_ITEM_ON = GlassEvent.create();
    public static final GlassEvent<Used> USED = GlassEvent.create();

    public static final GlassEvent<FarmlandTrample> FARMLAND_TRAMPLE = GlassEvent.create();
    public static final GlassEvent<CropGrow> CROP_GROW = GlassEvent.create();
    public static final GlassEvent<BonemealUse> BONEMEAL_USE = GlassEvent.create();

    public static final class StartDestroy extends CancellableEvent {
        private final ServerLevel level;
        private final ServerPlayer player;
        private final BlockPos pos;
        private final BlockState state;
        private final Direction direction;

        public StartDestroy(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, Direction direction) {
            this.level = level;
            this.player = player;
            this.pos = pos;
            this.state = state;
            this.direction = direction;
        }

        public ServerLevel level() { return this.level; }
        public ServerPlayer player() { return this.player; }
        public BlockPos pos() { return this.pos; }
        public BlockState state() { return this.state; }
        public Direction direction() { return this.direction; }
    }

    public record DestroyProgress(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, int stage, float progress) {}
    public record StopDestroy(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, float progress) {}
    public record AbortDestroy(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {}

    public static final class Break extends CancellableEvent {
        private final ServerLevel level;
        private final ServerPlayer player;
        private final BlockPos pos;
        private final BlockState state;

        public Break(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
            this.level = level;
            this.player = player;
            this.pos = pos;
            this.state = state;
        }

        public ServerLevel level() { return this.level; }
        public ServerPlayer player() { return this.player; }
        public BlockPos pos() { return this.pos; }
        public BlockState state() { return this.state; }
    }

    public record Broken(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {}

    public static final class Place extends CancellableEvent {
        private final Level level;
        private final @Nullable Player player;
        private final BlockPos pos;
        private BlockState placedState;
        private final BlockState replacedState;
        private final BlockPlaceContext context;

        public Place(Level level, @Nullable Player player, BlockPos pos, BlockState placedState, BlockState replacedState, BlockPlaceContext context) {
            this.level = level;
            this.player = player;
            this.pos = pos;
            this.placedState = placedState;
            this.replacedState = replacedState;
            this.context = context;
        }

        public Level level() { return this.level; }
        public @Nullable Player player() { return this.player; }
        public BlockPos pos() { return this.pos; }
        public BlockState placedState() { return this.placedState; }
        public void setPlacedState(BlockState placedState) { this.placedState = placedState; }
        public BlockState replacedState() { return this.replacedState; }
        public BlockPlaceContext context() { return this.context; }
    }

    public record Placed(Level level, @Nullable Player player, BlockPos pos, BlockState placedState, ItemStack itemStack) {}

    public static final class Use extends CancellableEvent {
        private final ServerLevel level;
        private final ServerPlayer player;
        private final InteractionHand hand;
        private final BlockHitResult hitResult;
        private final BlockState state;
        private final ItemStack itemStack;

        public Use(ServerLevel level, ServerPlayer player, InteractionHand hand, BlockHitResult hitResult, BlockState state, ItemStack itemStack) {
            this.level = level;
            this.player = player;
            this.hand = hand;
            this.hitResult = hitResult;
            this.state = state;
            this.itemStack = itemStack;
        }

        public ServerLevel level() { return this.level; }
        public ServerPlayer player() { return this.player; }
        public InteractionHand hand() { return this.hand; }
        public BlockHitResult hitResult() { return this.hitResult; }
        public BlockState state() { return this.state; }
        public ItemStack itemStack() { return this.itemStack; }
    }

    public static final class UseItemOn extends CancellableEvent {
        private final ServerLevel level;
        private final ServerPlayer player;
        private final InteractionHand hand;
        private final BlockHitResult hitResult;
        private final BlockState state;
        private final ItemStack itemStack;

        public UseItemOn(ServerLevel level, ServerPlayer player, InteractionHand hand, BlockHitResult hitResult, BlockState state, ItemStack itemStack) {
            this.level = level;
            this.player = player;
            this.hand = hand;
            this.hitResult = hitResult;
            this.state = state;
            this.itemStack = itemStack;
        }

        public ServerLevel level() { return this.level; }
        public ServerPlayer player() { return this.player; }
        public InteractionHand hand() { return this.hand; }
        public BlockHitResult hitResult() { return this.hitResult; }
        public BlockState state() { return this.state; }
        public ItemStack itemStack() { return this.itemStack; }
    }

    public record Used(ServerLevel level, ServerPlayer player, InteractionHand hand, BlockHitResult hitResult, BlockState state, ItemStack itemStack, InteractionResult result) {}

    public static final class FarmlandTrample extends CancellableEvent {
        private final Level level;
        private final BlockPos pos;
        private final BlockState state;
        private final double fallDistance;
        private final Entity entity;

        public FarmlandTrample(Level level, BlockPos pos, BlockState state, double fallDistance, Entity entity) {
            this.level = level;
            this.pos = pos;
            this.state = state;
            this.fallDistance = fallDistance;
            this.entity = entity;
        }

        public Level level() { return this.level; }
        public BlockPos pos() { return this.pos; }
        public BlockState state() { return this.state; }
        public double fallDistance() { return this.fallDistance; }
        public Entity entity() { return this.entity; }
    }

    public static final class CropGrow extends CancellableEvent {
        private final ServerLevel level;
        private final BlockPos pos;
        private final BlockState oldState;
        private BlockState newState;

        public CropGrow(ServerLevel level, BlockPos pos, BlockState oldState, BlockState newState) {
            this.level = level;
            this.pos = pos;
            this.oldState = oldState;
            this.newState = newState;
        }

        public ServerLevel level() { return this.level; }
        public BlockPos pos() { return this.pos; }
        public BlockState oldState() { return this.oldState; }
        public BlockState newState() { return this.newState; }
        public void setNewState(BlockState newState) { this.newState = newState; }
    }

    public static final class BonemealUse extends CancellableEvent {
        private final Level level;
        private final @Nullable Player player;
        private final BlockPos pos;
        private final BlockState state;
        private final ItemStack stack;

        public BonemealUse(Level level, @Nullable Player player, BlockPos pos, BlockState state, ItemStack stack) {
            this.level = level;
            this.player = player;
            this.pos = pos;
            this.state = state;
            this.stack = stack;
        }

        public Level level() { return this.level; }
        public @Nullable Player player() { return this.player; }
        public BlockPos pos() { return this.pos; }
        public BlockState state() { return this.state; }
        public ItemStack stack() { return this.stack; }
    }
}