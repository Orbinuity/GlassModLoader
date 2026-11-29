package nl.orbinuity.glass.event;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

public final class ServerEntityEvents {
    private ServerEntityEvents() {}

    public static final GlassEvent<Spawn> SPAWN = GlassEvent.create();
    public static final GlassEvent<EntityState> LOAD = GlassEvent.create();
    public static final GlassEvent<EntityState> UNLOAD = GlassEvent.create();

    public static final GlassEvent<Damage> DAMAGE = GlassEvent.create();
    public static final GlassEvent<Damaged> DAMAGED = GlassEvent.create();
    public static final GlassEvent<AllowDeath> ALLOW_DEATH = GlassEvent.create();
    public static final GlassEvent<Death> DEATH = GlassEvent.create();
    public static final GlassEvent<Heal> HEAL = GlassEvent.create();

    public static final GlassEvent<EffectAdd> EFFECT_ADD = GlassEvent.create();
    public static final GlassEvent<EffectRemove> EFFECT_REMOVE = GlassEvent.create();
    public static final GlassEvent<EquipmentChange> EQUIPMENT_CHANGE = GlassEvent.create();

    public static final GlassEvent<Jump> JUMP = GlassEvent.create();
    public static final GlassEvent<Fall> FALL = GlassEvent.create();
    public static final GlassEvent<MobSetTarget> MOB_SET_TARGET = GlassEvent.create();
    public static final GlassEvent<ProjectileImpact> PROJECTILE_IMPACT = GlassEvent.create();
    public static final GlassEvent<ItemExpire> ITEM_EXPIRE = GlassEvent.create();

    public static final class Spawn extends CancellableEvent {
        private final ServerLevel level;
        private final Entity entity;

        public Spawn(ServerLevel level, Entity entity) {
            this.level = level;
            this.entity = entity;
        }

        public ServerLevel level() { return this.level; }
        public Entity entity() { return this.entity; }
    }

    public record EntityState(ServerLevel level, Entity entity) {}

    public static final class Damage extends CancellableEvent {
        private final ServerLevel level;
        private final LivingEntity entity;
        private final DamageSource source;
        private final float originalAmount;
        private float amount;

        public Damage(ServerLevel level, LivingEntity entity, DamageSource source, float amount) {
            this.level = level;
            this.entity = entity;
            this.source = source;
            this.originalAmount = amount;
            this.amount = amount;
        }

        public ServerLevel level() { return this.level; }
        public LivingEntity entity() { return this.entity; }
        public DamageSource source() { return this.source; }
        public float originalAmount() { return this.originalAmount; }
        public float amount() { return this.amount; }
        public void setAmount(float amount) { this.amount = amount; }
    }

    public record Damaged(ServerLevel level, LivingEntity entity, DamageSource source, float amount) {}

    public static final class AllowDeath extends CancellableEvent {
        private final LivingEntity entity;
        private final DamageSource source;

        public AllowDeath(LivingEntity entity, DamageSource source) {
            this.entity = entity;
            this.source = source;
        }

        public LivingEntity entity() { return this.entity; }
        public DamageSource source() { return this.source; }
    }

    public record Death(LivingEntity entity, DamageSource source) {}

    public static final class Heal extends CancellableEvent {
        private final LivingEntity entity;
        private final float originalAmount;
        private float amount;

        public Heal(LivingEntity entity, float amount) {
            this.entity = entity;
            this.originalAmount = amount;
            this.amount = amount;
        }

        public LivingEntity entity() { return this.entity; }
        public float originalAmount() { return this.originalAmount; }
        public float amount() { return this.amount; }
        public void setAmount(float amount) { this.amount = amount; }
    }

    public static final class EffectAdd extends CancellableEvent {
        private final LivingEntity entity;
        private final MobEffectInstance effect;
        private final @Nullable Entity source;

        public EffectAdd(LivingEntity entity, MobEffectInstance effect, @Nullable Entity source) {
            this.entity = entity;
            this.effect = effect;
            this.source = source;
        }

        public LivingEntity entity() { return this.entity; }
        public MobEffectInstance effect() { return this.effect; }
        public @Nullable Entity source() { return this.source; }
    }

    public static final class EffectRemove extends CancellableEvent {
        private final LivingEntity entity;
        private final MobEffectInstance effect;

        public EffectRemove(LivingEntity entity, MobEffectInstance effect) {
            this.entity = entity;
            this.effect = effect;
        }

        public LivingEntity entity() { return this.entity; }
        public MobEffectInstance effect() { return this.effect; }
    }

    public record EquipmentChange(LivingEntity entity, EquipmentSlot slot, ItemStack from, ItemStack to) {}
    public record Jump(LivingEntity entity) {}

    public static final class Fall extends CancellableEvent {
        private final LivingEntity entity;
        private double distance;
        private float damageMultiplier;

        public Fall(LivingEntity entity, double distance, float damageMultiplier) {
            this.entity = entity;
            this.distance = distance;
            this.damageMultiplier = damageMultiplier;
        }

        public LivingEntity entity() { return this.entity; }
        public double distance() { return this.distance; }
        public void setDistance(double distance) { this.distance = distance; }
        public float damageMultiplier() { return this.damageMultiplier; }
        public void setDamageMultiplier(float damageMultiplier) { this.damageMultiplier = damageMultiplier; }
    }

    public static final class MobSetTarget extends CancellableEvent {
        private final Mob mob;
        private final @Nullable LivingEntity oldTarget;
        private @Nullable LivingEntity newTarget;

        public MobSetTarget(Mob mob, @Nullable LivingEntity oldTarget, @Nullable LivingEntity newTarget) {
            this.mob = mob;
            this.oldTarget = oldTarget;
            this.newTarget = newTarget;
        }

        public Mob mob() { return this.mob; }
        public @Nullable LivingEntity oldTarget() { return this.oldTarget; }
        public @Nullable LivingEntity newTarget() { return this.newTarget; }
        public void setNewTarget(@Nullable LivingEntity newTarget) { this.newTarget = newTarget; }
    }

    public static final class ProjectileImpact extends CancellableEvent {
        private final Projectile projectile;
        private final HitResult hitResult;

        public ProjectileImpact(Projectile projectile, HitResult hitResult) {
            this.projectile = projectile;
            this.hitResult = hitResult;
        }

        public Projectile projectile() { return this.projectile; }
        public HitResult hitResult() { return this.hitResult; }
    }

    public static final class ItemExpire extends CancellableEvent {
        private final ItemEntity itemEntity;
        private int extraLifeTicks;

        public ItemExpire(ItemEntity itemEntity, int extraLifeTicks) {
            this.itemEntity = itemEntity;
            this.extraLifeTicks = extraLifeTicks;
        }

        public ItemEntity itemEntity() { return this.itemEntity; }
        public int extraLifeTicks() { return this.extraLifeTicks; }
        public void setExtraLifeTicks(int extraLifeTicks) { this.extraLifeTicks = extraLifeTicks; }
    }
}