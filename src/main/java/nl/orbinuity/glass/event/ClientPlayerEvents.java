package nl.orbinuity.glass.event;

import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class ClientPlayerEvents {
    private ClientPlayerEvents() {}

    public static final GlassEvent<Connection> JOIN = GlassEvent.create();
    public static final GlassEvent<Connection> LEAVE = GlassEvent.create();
    public static final GlassEvent<Respawn> RESPAWN = GlassEvent.create();

    public static final GlassEvent<Tick> TICK_START = GlassEvent.create();
    public static final GlassEvent<Tick> TICK_END = GlassEvent.create();

    public static final GlassEvent<ChatSend> CHAT_SEND = GlassEvent.create();
    public static final GlassEvent<ChatReceive> CHAT_RECEIVE = GlassEvent.create();

    public static final GlassEvent<AttackEntity> ATTACK_ENTITY = GlassEvent.create();
    public static final GlassEvent<InteractEntity> INTERACT_ENTITY = GlassEvent.create();
    public static final GlassEvent<AttackBlock> ATTACK_BLOCK = GlassEvent.create();
    public static final GlassEvent<UseBlock> USE_BLOCK = GlassEvent.create();
    public static final GlassEvent<UseItem> USE_ITEM = GlassEvent.create();

    public static final GlassEvent<ItemTooltip> ITEM_TOOLTIP = GlassEvent.create();

    public record Connection(@Nullable LocalPlayer player) {}
    public record Respawn(LocalPlayer oldPlayer, LocalPlayer newPlayer) {}
    public record Tick(LocalPlayer player) {}

    public static final class ChatSend extends CancellableEvent {
        private final LocalPlayer player;
        private String message;

        public ChatSend(LocalPlayer player, String message) {
            this.player = player;
            this.message = message;
        }

        public LocalPlayer player() { return this.player; }
        public String message() { return this.message; }
        public void setMessage(String message) { this.message = message; }
    }

    public static final class ChatReceive extends CancellableEvent {
        private Component message;
        private final boolean overlay;

        public ChatReceive(Component message, boolean overlay) {
            this.message = message;
            this.overlay = overlay;
        }

        public Component message() { return this.message; }
        public void setMessage(Component message) { this.message = message; }
        public boolean overlay() { return this.overlay; }
    }

    public static final class AttackEntity extends CancellableEvent {
        private final LocalPlayer player;
        private final Entity target;

        public AttackEntity(LocalPlayer player, Entity target) {
            this.player = player;
            this.target = target;
        }

        public LocalPlayer player() { return this.player; }
        public Entity target() { return this.target; }
    }

    public static final class InteractEntity extends CancellableEvent {
        private final LocalPlayer player;
        private final Entity target;
        private final InteractionHand hand;
        private final @Nullable Vec3 location;

        public InteractEntity(LocalPlayer player, Entity target, InteractionHand hand, @Nullable Vec3 location) {
            this.player = player;
            this.target = target;
            this.hand = hand;
            this.location = location;
        }

        public LocalPlayer player() { return this.player; }
        public Entity target() { return this.target; }
        public InteractionHand hand() { return this.hand; }
        public @Nullable Vec3 location() { return this.location; }
    }

    public static final class AttackBlock extends CancellableEvent {
        private final ClientLevel level;
        private final LocalPlayer player;
        private final BlockPos pos;
        private final Direction direction;
        private final BlockState state;

        public AttackBlock(ClientLevel level, LocalPlayer player, BlockPos pos, Direction direction, BlockState state) {
            this.level = level;
            this.player = player;
            this.pos = pos;
            this.direction = direction;
            this.state = state;
        }

        public ClientLevel level() { return this.level; }
        public LocalPlayer player() { return this.player; }
        public BlockPos pos() { return this.pos; }
        public Direction direction() { return this.direction; }
        public BlockState state() { return this.state; }
    }

    public static final class UseBlock extends CancellableEvent {
        private final ClientLevel level;
        private final LocalPlayer player;
        private final InteractionHand hand;
        private final BlockHitResult hitResult;
        private final BlockState state;
        private final ItemStack itemStack;

        public UseBlock(ClientLevel level, LocalPlayer player, InteractionHand hand, BlockHitResult hitResult, BlockState state, ItemStack itemStack) {
            this.level = level;
            this.player = player;
            this.hand = hand;
            this.hitResult = hitResult;
            this.state = state;
            this.itemStack = itemStack;
        }

        public ClientLevel level() { return this.level; }
        public LocalPlayer player() { return this.player; }
        public InteractionHand hand() { return this.hand; }
        public BlockHitResult hitResult() { return this.hitResult; }
        public BlockState state() { return this.state; }
        public ItemStack itemStack() { return this.itemStack; }
    }

    public static final class UseItem extends CancellableEvent {
        private final ClientLevel level;
        private final LocalPlayer player;
        private final InteractionHand hand;
        private final ItemStack itemStack;

        public UseItem(ClientLevel level, LocalPlayer player, InteractionHand hand, ItemStack itemStack) {
            this.level = level;
            this.player = player;
            this.hand = hand;
            this.itemStack = itemStack;
        }

        public ClientLevel level() { return this.level; }
        public LocalPlayer player() { return this.player; }
        public InteractionHand hand() { return this.hand; }
        public ItemStack itemStack() { return this.itemStack; }
    }

    public record ItemTooltip(ItemStack itemStack, Item.TooltipContext context, @Nullable Player player, TooltipFlag flag, List<Component> lines) {}
}