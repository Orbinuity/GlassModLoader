package net.minecraft.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Arrays;
import net.minecraft.client.entity.ClientAvatarState;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.entity.vehicle.minecart.NewMinecartBehavior;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.waypoints.TrackedWaypoint;
import nl.orbinuity.glass.event.ClientRenderEvents;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public class Camera implements TrackedWaypoint.Camera {
    public static final float PROJECTION_Z_NEAR = 0.05F;
    private static final float DEFAULT_CAMERA_DISTANCE = 4.0F;
    private static final Vector3fc FORWARDS = new Vector3f(0.0F, 0.0F, -1.0F);
    private static final Vector3fc UP = new Vector3f(0.0F, 1.0F, 0.0F);
    private static final Vector3fc LEFT = new Vector3f(-1.0F, 0.0F, 0.0F);
    public static final float BASE_HUD_FOV = 70.0F;
    private boolean initialized;
    private @Nullable Level level;
    private @Nullable Entity entity;
    private Vec3 position;
    private final BlockPos.MutableBlockPos blockPosition;
    private final Vector3f forwards;
    private final Vector3f panoramicForwards;
    private final Vector3f up;
    private final Vector3f left;
    private float xRot;
    private float yRot;
    private final Quaternionf rotation;
    private boolean detached;
    private float eyeHeight;
    private float eyeHeightOld;
    private final Projection projection;
    private Frustum cullFrustum;
    private @Nullable Frustum capturedFrustum;
    private boolean captureFrustum;
    private final Matrix4f cachedViewRotMatrix;
    private final Matrix4f cachedViewRotProjMatrix;
    private long lastProjectionVersion;
    private int matrixPropertiesDirty;
    private static final int DIRTY_VIEW_ROT = 1;
    private static final int DIRTY_VIEW_ROT_PROJ = 2;
    private float fovModifier;
    private float oldFovModifier;
    private float fov;
    private float hudFov;
    private float depthFar;
    private boolean isPanoramicMode;
    private final EnvironmentAttributeProbe attributeProbe;
    private final Minecraft minecraft;

    public Camera() {
        this.position = Vec3.ZERO;
        this.blockPosition = new BlockPos.MutableBlockPos();
        this.forwards = new Vector3f(FORWARDS);
        this.panoramicForwards = new Vector3f(FORWARDS);
        this.up = new Vector3f(UP);
        this.left = new Vector3f(LEFT);
        this.rotation = new Quaternionf();
        this.projection = new Projection();
        this.cullFrustum = new Frustum(new Matrix4f(), new Matrix4f());
        this.cachedViewRotMatrix = new Matrix4f();
        this.cachedViewRotProjMatrix = new Matrix4f();
        this.lastProjectionVersion = -1L;
        this.matrixPropertiesDirty = -1;
        this.attributeProbe = new EnvironmentAttributeProbe();
        this.minecraft = Minecraft.getInstance();
    }

    public void tick() {
        if (this.level != null && this.entity != null) {
            this.eyeHeightOld = this.eyeHeight;
            this.eyeHeight += (this.entity.getEyeHeight() - this.eyeHeight) * 0.5F;
            this.attributeProbe.tick(this.level, this.position);
        }

        this.tickFov();
    }

    public void update(final DeltaTracker deltaTracker) {
        float renderDistance = (float) (this.minecraft.options.getEffectiveRenderDistance() * 16);
        this.depthFar = Math.max(renderDistance * 4.0F, (float) (this.minecraft.options.cloudRange().get() * 16));
        LocalPlayer player = this.minecraft.player;
        if (player != null && this.level != null) {
            if (this.entity == null) {
                this.setEntity(player);
            }

            float partialTicks = this.getCameraEntityPartialTicks(deltaTracker);
            this.alignWithEntity(partialTicks);
            this.fov = this.calculateFov(partialTicks);
            this.hudFov = this.calculateHudFov(partialTicks);
            this.prepareCullFrustum(this.getViewRotationMatrix(this.cachedViewRotMatrix), this.createProjectionMatrixForCulling(), this.position);
            float windowWidth = (float) this.minecraft.getWindow().getWidth();
            float windowHeight = (float) this.minecraft.getWindow().getHeight();
            this.setupPerspective(0.05F, this.depthFar, this.fov, windowWidth, windowHeight);
            this.initialized = true;
        }
    }

    public float getCameraEntityPartialTicks(final DeltaTracker deltaTracker) {
        return this.level.tickRateManager().isEntityFrozen(this.entity) ? 1.0F : deltaTracker.getGameTimeDeltaPartialTick(true);
    }

    public void extractRenderState(final CameraRenderState cameraState, final DeltaTracker deltaTracker) {
        cameraState.cameraEntityPartialTicks = this.getCameraEntityPartialTicks(deltaTracker);
        cameraState.initialized = this.isInitialized();
        cameraState.isPanoramicMode = this.isPanoramicMode;
        cameraState.isFrustumCaptured = this.capturedFrustum != null;
        cameraState.isFirstPerson = this.minecraft.options.getCameraType().isFirstPerson();
        cameraState.smartCull = this.minecraft.smartCull;
        if (this.minecraft.player.isSpectator() && this.level.getBlockState(this.blockPosition).isSolidRender()) {
            cameraState.smartCull = false;
        }

        cameraState.pos = this.position();
        cameraState.xRot = this.xRot;
        cameraState.yRot = this.yRot;
        cameraState.blockPos = this.blockPosition();
        cameraState.orientation.set(this.rotation());
        cameraState.cullFrustum.set(this.cullFrustum);
        cameraState.depthFar = this.depthFar;
        this.projection.getMatrix(cameraState.projectionMatrix);
        this.getViewRotationMatrix(cameraState.viewRotationMatrix);
        if (this.entity instanceof LivingEntity livingEntity) {
            cameraState.entityRenderState.isLiving = true;
            cameraState.entityRenderState.isSleeping = livingEntity.isSleeping();
            cameraState.entityRenderState.doesMobEffectBlockSky = livingEntity.hasEffect(MobEffects.BLINDNESS) || livingEntity.hasEffect(MobEffects.DARKNESS);
            cameraState.entityRenderState.isDeadOrDying = livingEntity.isDeadOrDying();
            cameraState.entityRenderState.hurtDir = livingEntity.getHurtDir();
            cameraState.entityRenderState.hurtTime = (float) livingEntity.hurtTime - cameraState.cameraEntityPartialTicks;
            cameraState.entityRenderState.deathTime = (float) livingEntity.deathTime + cameraState.cameraEntityPartialTicks;
            cameraState.entityRenderState.hurtDuration = livingEntity.hurtDuration;
        } else {
            cameraState.entityRenderState.isLiving = false;
            cameraState.entityRenderState.isSleeping = false;
            cameraState.entityRenderState.doesMobEffectBlockSky = false;
        }

        if (this.entity instanceof AbstractClientPlayer player) {
            cameraState.entityRenderState.isPlayer = true;
            ClientAvatarState avatarState = player.avatarState();
            cameraState.entityRenderState.backwardsInterpolatedWalkDistance = avatarState.getBackwardsInterpolatedWalkDistance(cameraState.cameraEntityPartialTicks);
            cameraState.entityRenderState.bob = avatarState.getInterpolatedBob(cameraState.cameraEntityPartialTicks);
        } else {
            cameraState.entityRenderState.isPlayer = false;
        }

        cameraState.hudFov = this.hudFov;
    }

    private void tickFov() {
        float targetFovModifier;
        if (this.minecraft.getCameraEntity() instanceof AbstractClientPlayer player) {
            Options options = this.minecraft.options;
            boolean firstPerson = options.getCameraType().isFirstPerson();
            float effectScale = options.fovEffectScale().get().floatValue();
            targetFovModifier = player.getFieldOfViewModifier(firstPerson, effectScale);
        } else {
            targetFovModifier = 1.0F;
        }

        this.oldFovModifier = this.fovModifier;
        this.fovModifier += (targetFovModifier - this.fovModifier) * 0.5F;
        this.fovModifier = Mth.clamp(this.fovModifier, 0.1F, 1.5F);
    }

    private Matrix4f createProjectionMatrixForCulling() {
        float fovForCulling = Math.max(this.fov, (float) this.minecraft.options.fov().get());
        Matrix4f projection = new Matrix4f();
        return projection.perspective(fovForCulling * ((float) Math.PI / 180F), (float) this.minecraft.getWindow().getWidth() / (float) this.minecraft.getWindow().getHeight(), 0.05F, this.depthFar, RenderSystem.getDevice().getDeviceInfo().isZZeroToOne());
    }

    public Frustum getCullFrustum() {
        return this.cullFrustum;
    }

    private void prepareCullFrustum(final Matrix4fc modelViewMatrix, final Matrix4f projectionMatrixForCulling, final Vec3 cameraPos) {
        if (this.capturedFrustum != null && !this.captureFrustum) {
            this.cullFrustum = this.capturedFrustum;
        } else {
            this.cullFrustum = new Frustum(modelViewMatrix, projectionMatrixForCulling);
            this.cullFrustum.prepare(cameraPos.x(), cameraPos.y(), cameraPos.z());
        }

        if (this.captureFrustum) {
            this.capturedFrustum = this.cullFrustum;
            this.captureFrustum = false;
        }

    }

    public @Nullable Frustum getCapturedFrustum() {
        return this.capturedFrustum;
    }

    public void captureFrustum() {
        this.captureFrustum = true;
    }

    public void killFrustum() {
        this.capturedFrustum = null;
    }

    private float calculateFov(final float partialTicks) {
        if (this.isPanoramicMode) {
            return 90.0F;
        } else {
            float fov = (float) this.minecraft.options.fov().get() * Mth.lerp(partialTicks, this.oldFovModifier, this.fovModifier);
            fov = this.modifyFovBasedOnDeathOrFluid(partialTicks, fov);
            if (ClientRenderEvents.COMPUTE_FOV.hasListeners()) {
                fov = ClientRenderEvents.COMPUTE_FOV.post(new ClientRenderEvents.ComputeFov(this, partialTicks, fov)).fov();
            }

            return fov;
        }
    }

    private float calculateHudFov(final float partialTicks) {
        return this.modifyFovBasedOnDeathOrFluid(partialTicks, 70.0F);
    }

    private float modifyFovBasedOnDeathOrFluid(final float partialTicks, float fov) {
        if (this.entity instanceof LivingEntity cameraEntity && cameraEntity.isDeadOrDying()) {
            float duration = Math.min((float) cameraEntity.deathTime + partialTicks, 20.0F);
            fov /= (1.0F - 500.0F / (duration + 500.0F)) * 2.0F + 1.0F;
        }

        FogType state = this.getFluidInCamera();
        if (state == FogType.LAVA || state == FogType.WATER) {
            float effectScale = this.minecraft.options.fovEffectScale().get().floatValue();
            fov *= Mth.lerp(effectScale, 1.0F, 0.85714287F);
        }

        return fov;
    }

    private void alignWithEntity(final float partialTicks) {
        if (this.entity.isPassenger()
                && this.entity.getVehicle() instanceof Minecart minecart
                && minecart.getBehavior() instanceof NewMinecartBehavior behavior
                && behavior.cartHasPosRotLerp()) {
            Vec3 positionOffset = minecart.getPassengerRidingPosition(this.entity).subtract(minecart.position()).subtract(this.entity.getVehicleAttachmentPoint(minecart)).add(new Vec3(0.0, Mth.lerp(partialTicks, this.eyeHeightOld, this.eyeHeight), 0.0));
            this.setRotation(this.entity.getViewYRot(partialTicks), this.entity.getViewXRot(partialTicks));
            this.setPosition(behavior.getCartLerpPosition(partialTicks).add(positionOffset));
        } else {
            this.setRotation(this.entity.getViewYRot(partialTicks), this.entity.getViewXRot(partialTicks));
            this.setPosition(Mth.lerp(partialTicks, this.entity.xo, this.entity.getX()), Mth.lerp(partialTicks, this.entity.yo, this.entity.getY()) + (double) Mth.lerp(partialTicks, this.eyeHeightOld, this.eyeHeight), Mth.lerp(partialTicks, this.entity.zo, this.entity.getZ()));
        }

        this.detached = !this.minecraft.options.getCameraType().isFirstPerson();
        if (this.detached) {
            if (this.minecraft.options.getCameraType().isMirrored()) {
                this.setRotation(this.yRot + 180.0F, -this.xRot);
            }

            float cameraDistance = 4.0F;
            float cameraScale = 1.0F;
            if (this.entity instanceof LivingEntity living) {
                cameraScale = living.getScale();
                cameraDistance = (float) living.getAttributeValue(Attributes.CAMERA_DISTANCE);
            }

            float mountScale = cameraScale;
            float mountDistance = cameraDistance;
            if (this.entity.isPassenger() && this.entity.getVehicle() instanceof LivingEntity mount) {
                mountScale = mount.getScale();
                mountDistance = (float) mount.getAttributeValue(Attributes.CAMERA_DISTANCE);
            }

            this.move(-this.getMaxZoom(Math.max(cameraScale * cameraDistance, mountScale * mountDistance)), 0.0F, 0.0F);
        } else if (this.entity instanceof LivingEntity livingEntity && livingEntity.isSleeping()) {
            Direction bedOrientation = livingEntity.getBedOrientation();
            this.setRotation(bedOrientation != null ? bedOrientation.toYRot() - 180.0F : 0.0F, 0.0F);
            this.move(0.0F, 0.15F, 0.0F);
        }

        if (!this.isPanoramicMode && ClientRenderEvents.COMPUTE_CAMERA.hasListeners()) {
            ClientRenderEvents.ComputeCamera event = ClientRenderEvents.COMPUTE_CAMERA.post(
                    new ClientRenderEvents.ComputeCamera(this, partialTicks, this.yRot, this.xRot, 0.0F)
            );
            if (event.yaw() != this.yRot || event.pitch() != this.xRot || event.roll() != 0.0F) {
                this.setRotation(event.yaw(), event.pitch(), event.roll());
            }
        }
    }

    private float getMaxZoom(float cameraDist) {
        for (int i = 0; i < 8; ++i) {
            float offsetX = (float) ((i & 1) * 2 - 1);
            float offsetY = (float) ((i >> 1 & 1) * 2 - 1);
            float offsetZ = (float) ((i >> 2 & 1) * 2 - 1);
            Vec3 from = this.position.add(offsetX * 0.1F, offsetY * 0.1F, offsetZ * 0.1F);
            Vec3 to = from.add((new Vec3(this.forwards)).scale(-cameraDist));
            HitResult hitResult = this.level.clip(new ClipContext(from, to, Block.VISUAL, Fluid.NONE, this.entity));
            if (hitResult.getType() != Type.MISS) {
                float distSq = (float) hitResult.getLocation().distanceToSqr(this.position);
                if (distSq < Mth.square(cameraDist)) {
                    cameraDist = Mth.sqrt(distSq);
                }
            }
        }

        return cameraDist;
    }

    public boolean isPanoramicMode() {
        return this.isPanoramicMode;
    }

    public float getFov() {
        return this.fov;
    }

    private void setupPerspective(final float zNear, final float zFar, final float fov, final float width, final float height) {
        this.projection.setupPerspective(zNear, zFar, fov, width, height);
    }

    private void setupOrtho(final float zNear, final float zFar, final float width, final float height, final boolean invertY) {
        this.projection.setupOrtho(zNear, zFar, width, height, invertY);
    }

    protected void move(final float forwards, final float up, final float right) {
        Vector3f offset = (new Vector3f(right, up, -forwards)).rotate(this.rotation);
        this.setPosition(new Vec3(this.position.x + (double) offset.x, this.position.y + (double) offset.y, this.position.z + (double) offset.z));
    }

    protected void setRotation(final float yRot, final float xRot) {
        this.setRotation(yRot, xRot, 0.0F);
    }

    protected void setRotation(final float yRot, final float xRot, final float roll) {
        this.xRot = xRot;
        this.yRot = yRot;
        this.rotation.rotationYXZ((float) Math.PI - yRot * ((float) Math.PI / 180F), -xRot * ((float) Math.PI / 180F), -roll * ((float) Math.PI / 180F));
        FORWARDS.rotate(this.rotation, this.forwards);
        UP.rotate(this.rotation, this.up);
        LEFT.rotate(this.rotation, this.left);
        this.matrixPropertiesDirty |= 3;
    }

    protected void setPosition(final double x, final double y, final double z) {
        this.setPosition(new Vec3(x, y, z));
    }

    protected void setPosition(final Vec3 position) {
        this.position = position;
        this.blockPosition.set(position.x, position.y, position.z);
    }

    public Vec3 position() {
        return this.position;
    }

    public BlockPos blockPosition() {
        return this.blockPosition;
    }

    public float xRot() {
        return this.xRot;
    }

    public float yRot() {
        return this.yRot;
    }

    public float yaw() {
        return Mth.wrapDegrees(this.yRot());
    }

    public Quaternionf rotation() {
        return this.rotation;
    }

    public Matrix4f getViewRotationMatrix(final Matrix4f dest) {
        if ((this.matrixPropertiesDirty & 1) != 0) {
            Quaternionf inverseRotation = this.rotation().conjugate(new Quaternionf());
            this.cachedViewRotMatrix.rotation(inverseRotation);
            this.matrixPropertiesDirty &= -2;
        }

        return dest.set(this.cachedViewRotMatrix);
    }

    public Matrix4f getViewRotationProjectionMatrix(final Matrix4f dest) {
        long projectionVersion = this.projection.getMatrixVersion();
        if ((this.matrixPropertiesDirty & 2) != 0 || this.lastProjectionVersion != this.projection.getMatrixVersion()) {
            this.getViewRotationMatrix(this.cachedViewRotMatrix);
            this.projection.getMatrix(this.cachedViewRotProjMatrix);
            this.cachedViewRotProjMatrix.mul(this.cachedViewRotMatrix);
            this.matrixPropertiesDirty &= -3;
            this.lastProjectionVersion = projectionVersion;
        }

        return dest.set(this.cachedViewRotProjMatrix);
    }

    public @Nullable Entity entity() {
        return this.entity;
    }

    public void setEntity(final Entity entity) {
        this.entity = entity;
    }

    public boolean isInitialized() {
        return this.initialized;
    }

    public boolean isDetached() {
        return this.detached;
    }

    public EnvironmentAttributeProbe attributeProbe() {
        return this.attributeProbe;
    }

    public NearPlane getNearPlane(final float fov) {
        double aspectRatio = (double) this.projection.width() / (double) this.projection.height();
        double planeHeight = Math.tan(fov * ((float) Math.PI / 180F) / 2.0) * (double) this.projection.zNear();
        double planeWidth = planeHeight * aspectRatio;
        Vec3 forwardsVec3 = (new Vec3(this.forwards)).scale(this.projection.zNear());
        Vec3 leftVec3 = (new Vec3(this.left)).scale(planeWidth);
        Vec3 upVec3 = (new Vec3(this.up)).scale(planeHeight);
        return new NearPlane(forwardsVec3, leftVec3, upVec3);
    }

    public FogType getFluidInCamera() {
        if (!this.initialized) {
            return FogType.NONE;
        } else {
            FluidState fluidState1 = this.level.getFluidState(this.blockPosition);
            if (fluidState1.is(FluidTags.WATER) && this.position.y < (double) ((float) this.blockPosition.getY() + fluidState1.getHeightForCamera(this.level, this.blockPosition))) {
                return FogType.WATER;
            } else {
                NearPlane plane = this.getNearPlane((float) this.minecraft.options.fov().get());

                for (Vec3 point : Arrays.asList(plane.forward, plane.getTopLeft(), plane.getTopRight(), plane.getBottomLeft(), plane.getBottomRight())) {
                    Vec3 offsetPos = this.position.add(point);
                    BlockPos checkPos = BlockPos.containing(offsetPos);
                    FluidState fluidState = this.level.getFluidState(checkPos);
                    if (fluidState.is(FluidTags.LAVA)) {
                        if (offsetPos.y <= (double) (fluidState.getHeightForCamera(this.level, checkPos) + (float) checkPos.getY())) {
                            return FogType.LAVA;
                        }
                    } else {
                        BlockState state = this.level.getBlockState(checkPos);
                        if (state.is(Blocks.POWDER_SNOW)) {
                            return FogType.POWDER_SNOW;
                        }
                    }
                }

                return FogType.NONE;
            }
        }
    }

    public Vector3fc forwardVector() {
        return this.forwards;
    }

    public Vector3fc panoramicForwards() {
        return this.panoramicForwards;
    }

    public Vector3fc upVector() {
        return this.up;
    }

    public Vector3fc leftVector() {
        return this.left;
    }

    public void reset() {
        this.level = null;
        this.entity = null;
        this.attributeProbe.reset();
        this.initialized = false;
    }

    public void setLevel(final @Nullable ClientLevel level) {
        this.level = level;
    }

    public void enablePanoramicMode() {
        this.isPanoramicMode = true;
        this.panoramicForwards.set(this.forwards);
    }

    public void disablePanoramicMode() {
        this.isPanoramicMode = false;
    }

    public static class NearPlane {
        private final Vec3 forward;
        private final Vec3 left;
        private final Vec3 up;

        private NearPlane(final Vec3 forward, final Vec3 left, final Vec3 up) {
            this.forward = forward;
            this.left = left;
            this.up = up;
        }

        public Vec3 getTopLeft() {
            return this.forward.add(this.up).add(this.left);
        }

        public Vec3 getTopRight() {
            return this.forward.add(this.up).subtract(this.left);
        }

        public Vec3 getBottomLeft() {
            return this.forward.subtract(this.up).add(this.left);
        }

        public Vec3 getBottomRight() {
            return this.forward.subtract(this.up).subtract(this.left);
        }

        public Vec3 getPointOnPlane(final float x, final float y) {
            return this.forward.add(this.up.scale(y)).subtract(this.left.scale(x));
        }
    }
}