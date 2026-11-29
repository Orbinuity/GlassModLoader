package nl.orbinuity.glass.event;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class ServerPlayerEvents {
    private ServerPlayerEvents() {}

    public static final GlassEvent<Connection> JOIN = GlassEvent.create();
    public static final GlassEvent<Connection> LEAVE = GlassEvent.create();
    public static final GlassEvent<Respawn> RESPAWN = GlassEvent.create();
    public static final GlassEvent<DatapackSync> DATAPACK_SYNC = GlassEvent.create();

    public static final GlassEvent<Tick> TICK_START = GlassEvent.create();
    public static final GlassEvent<Tick> TICK_END = GlassEvent.create();

    public static final GlassEvent<Chat> CHAT = GlassEvent.create();
    public static final GlassEvent<GameModeChange> GAME_MODE_CHANGE = GlassEvent.create();
    public static final GlassEvent<GameModeChanged> GAME_MODE_CHANGED = GlassEvent.create();
    public static final GlassEvent<ChangeLevel> CHANGE_LEVEL = GlassEvent.create();

    public static final GlassEvent<AttackEntity> ATTACK_ENTITY = GlassEvent.create();
    public static final GlassEvent<InteractEntity> INTERACT_ENTITY = GlassEvent.create();

    public static final GlassEvent<UseItem> USE_ITEM = GlassEvent.create();
    public static final GlassEvent<UsedItem> USED_ITEM = GlassEvent.create();
    public static final GlassEvent<ItemUseFinish> ITEM_USE_FINISH = GlassEvent.create();
    public static final GlassEvent<DropItem> DROP_ITEM = GlassEvent.create();
    public static final GlassEvent<ItemPickup> ITEM_PICKUP = GlassEvent.create();
    public static final GlassEvent<ItemPickedUp> ITEM_PICKED_UP = GlassEvent.create();
    public static final GlassEvent<CraftItem> CRAFT_ITEM = GlassEvent.create();

    public static final GlassEvent<BreakSpeed> BREAK_SPEED = GlassEvent.create();
    public static final GlassEvent<XpChange> XP_CHANGE = GlassEvent.create();
    public static final GlassEvent<Sleep> SLEEP = GlassEvent.create();
    public static final GlassEvent<Wake> WAKE = GlassEvent.create();

    public static final GlassEvent<OpenMenu> OPEN_MENU = GlassEvent.create();
    public static final GlassEvent<CloseMenu> CLOSE_MENU = GlassEvent.create();
    public static final GlassEvent<AnvilUpdate> ANVIL_UPDATE = GlassEvent.create();
    public static final GlassEvent<VillagerTrade> VILLAGER_TRADE = GlassEvent.create();
    public static final GlassEvent<AdvancementEarned> ADVANCEMENT_EARNED = GlassEvent.create();

    public record Connection(ServerPlayer player) {}
    public record Respawn(ServerPlayer oldPlayer, ServerPlayer newPlayer, boolean alive) {}
    public record DatapackSync(ServerPlayer player, boolean joined) {}
    public record Tick(ServerPlayer player) {}

    public static final class Chat extends CancellableEvent {
        private final ServerPlayer player;
        private final String rawMessage;
        private Component message;

        public Chat(ServerPlayer player, String rawMessage, Component message) {
            this.player = player;
            this.rawMessage = rawMessage;
            this.message = message;
        }

        public ServerPlayer player() { return this.player; }
        public String rawMessage() { return this.rawMessage; }
        public Component message() { return this.message; }
        public void setMessage(Component message) { this.message = message; }
    }

    public static final class GameModeChange extends CancellableEvent {
        private final ServerPlayer player;
        private final GameType oldGameMode;
        private final GameType newGameMode;

        public GameModeChange(ServerPlayer player, GameType oldGameMode, GameType newGameMode) {
            this.player = player;
            this.oldGameMode = oldGameMode;
            this.newGameMode = newGameMode;
        }

        public ServerPlayer player() { return this.player; }
        public GameType oldGameMode() { return this.oldGameMode; }
        public GameType newGameMode() { return this.newGameMode; }
    }

    public record GameModeChanged(ServerPlayer player, GameType oldGameMode, GameType newGameMode) {}
    public record ChangeLevel(ServerPlayer player, ServerLevel oldLevel, ServerLevel newLevel) {}

    public static final class AttackEntity extends CancellableEvent {
        private final ServerPlayer player;
        private final Entity target;

        public AttackEntity(ServerPlayer player, Entity target) {
            this.player = player;
            this.target = target;
        }

        public ServerPlayer player() { return this.player; }
        public Entity target() { return this.target; }
    }

    public static final class InteractEntity extends CancellableEvent {
        private final ServerPlayer player;
        private final Entity target;
        private final InteractionHand hand;
        private final @Nullable Vec3 location;

        public InteractEntity(ServerPlayer player, Entity target, InteractionHand hand, @Nullable Vec3 location) {
            this.player = player;
            this.target = target;
            this.hand = hand;
            this.location = location;
        }

        public ServerPlayer player() { return this.player; }
        public Entity target() { return this.target; }
        public InteractionHand hand() { return this.hand; }
        public @Nullable Vec3 location() { return this.location; }
    }

    public static final class UseItem extends CancellableEvent {
        private final ServerLevel level;
        private final ServerPlayer player;
        private final InteractionHand hand;
        private final ItemStack itemStack;

        public UseItem(ServerLevel level, ServerPlayer player, InteractionHand hand, ItemStack itemStack) {
            this.level = level;
            this.player = player;
            this.hand = hand;
            this.itemStack = itemStack;
        }

        public ServerLevel level() { return this.level; }
        public ServerPlayer player() { return this.player; }
        public InteractionHand hand() { return this.hand; }
        public ItemStack itemStack() { return this.itemStack; }
    }

    public record UsedItem(ServerLevel level, ServerPlayer player, InteractionHand hand, ItemStack resultStack, InteractionResult result) {}

    public static final class ItemUseFinish {
        private final Player player;
        private final ItemStack originalStack;
        private ItemStack resultStack;

        public ItemUseFinish(Player player, ItemStack originalStack, ItemStack resultStack) {
            this.player = player;
            this.originalStack = originalStack;
            this.resultStack = resultStack;
        }

        public Player player() { return this.player; }
        public ItemStack originalStack() { return this.originalStack; }
        public ItemStack resultStack() { return this.resultStack; }
        public void setResultStack(ItemStack resultStack) { this.resultStack = resultStack; }
    }

    public static final class DropItem extends CancellableEvent {
        private final ServerPlayer player;
        private final ItemStack itemStack;
        private final boolean dropAll;

        public DropItem(ServerPlayer player, ItemStack itemStack, boolean dropAll) {
            this.player = player;
            this.itemStack = itemStack;
            this.dropAll = dropAll;
        }

        public ServerPlayer player() { return this.player; }
        public ItemStack itemStack() { return this.itemStack; }
        public boolean dropAll() { return this.dropAll; }
    }

    public static final class ItemPickup extends CancellableEvent {
        private final Player player;
        private final ItemEntity itemEntity;
        private final ItemStack itemStack;

        public ItemPickup(Player player, ItemEntity itemEntity, ItemStack itemStack) {
            this.player = player;
            this.itemEntity = itemEntity;
            this.itemStack = itemStack;
        }

        public Player player() { return this.player; }
        public ItemEntity itemEntity() { return this.itemEntity; }
        public ItemStack itemStack() { return this.itemStack; }
    }

    public record ItemPickedUp(Player player, ItemEntity itemEntity, ItemStack itemStack) {}
    public record CraftItem(Player player, ItemStack craftedStack) {}

    public static final class BreakSpeed {
        private final Player player;
        private final BlockState state;
        private final float originalSpeed;
        private float newSpeed;

        public BreakSpeed(Player player, BlockState state, float originalSpeed) {
            this.player = player;
            this.state = state;
            this.originalSpeed = originalSpeed;
            this.newSpeed = originalSpeed;
        }

        public Player player() { return this.player; }
        public BlockState state() { return this.state; }
        public float originalSpeed() { return this.originalSpeed; }
        public float newSpeed() { return this.newSpeed; }
        public void setNewSpeed(float newSpeed) { this.newSpeed = newSpeed; }
    }

    public static final class XpChange extends CancellableEvent {
        private final ServerPlayer player;
        private int amount;

        public XpChange(ServerPlayer player, int amount) {
            this.player = player;
            this.amount = amount;
        }

        public ServerPlayer player() { return this.player; }
        public int amount() { return this.amount; }
        public void setAmount(int amount) { this.amount = amount; }
    }

    public static final class Sleep extends CancellableEvent {
        private final ServerPlayer player;
        private final BlockPos bedPos;

        public Sleep(ServerPlayer player, BlockPos bedPos) {
            this.player = player;
            this.bedPos = bedPos;
        }

        public ServerPlayer player() { return this.player; }
        public BlockPos bedPos() { return this.bedPos; }
    }

    public record Wake(ServerPlayer player, boolean resetSleepTimer, boolean updateLevelList) {}

    public static final class OpenMenu extends CancellableEvent {
        private final ServerPlayer player;
        private final MenuProvider provider;

        public OpenMenu(ServerPlayer player, MenuProvider provider) {
            this.player = player;
            this.provider = provider;
        }

        public ServerPlayer player() { return this.player; }
        public MenuProvider provider() { return this.provider; }
    }

    public record CloseMenu(ServerPlayer player, AbstractContainerMenu menu) {}

    public static final class AnvilUpdate extends CancellableEvent {
        private final Player player;
        private final ItemStack left;
        private final ItemStack right;
        private final @Nullable String itemName;
        private ItemStack output = ItemStack.EMPTY;
        private int cost;
        private int materialCost;

        public AnvilUpdate(Player player, ItemStack left, ItemStack right, @Nullable String itemName) {
            this.player = player;
            this.left = left;
            this.right = right;
            this.itemName = itemName;
        }

        public Player player() { return this.player; }
        public ItemStack left() { return this.left; }
        public ItemStack right() { return this.right; }
        public @Nullable String itemName() { return this.itemName; }
        public ItemStack output() { return this.output; }
        public void setOutput(ItemStack output) { this.output = output; }
        public int cost() { return this.cost; }
        public void setCost(int cost) { this.cost = cost; }
        public int materialCost() { return this.materialCost; }
        public void setMaterialCost(int materialCost) { this.materialCost = materialCost; }
    }

    public record VillagerTrade(Player player, Merchant merchant, MerchantOffer offer) {}
    public record AdvancementEarned(ServerPlayer player, AdvancementHolder advancement) {}
}