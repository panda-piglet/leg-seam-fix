package com.piglet.legseamfix.mixin;

import com.piglet.legseamfix.core.LegSeamGeometry;
import com.piglet.legseamfix.internal.LegSeamFixMarker;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerCapeModel;
import net.minecraft.client.model.player.PlayerEarsModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Enables standing leg rotation clearing only for {@link PlayerModel} instances baked from
 * a Leg Seam Fix-transformed player skin layer ({@code ModelLayers.PLAYER} / {@code PLAYER_SLIM}),
 * leaving armor {@link PlayerModel} instances, cape/ears models, and custom third-party models untouched.
 */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin extends HumanoidModel<AvatarRenderState> implements LegSeamFixMarker {
    @Unique
    private boolean legSeamFix$fixed;

    protected PlayerModelMixin(final ModelPart root) {
        super(root);
    }

    @Override
    public boolean legSeamFix$isFixed() {
        return this.legSeamFix$fixed;
    }

    @Override
    public void legSeamFix$markFixed() {
        this.legSeamFix$fixed = true;
    }

    @Inject(method = "<init>(Lnet/minecraft/client/model/geom/ModelPart;Z)V", at = @At("TAIL"))
    private void legSeamFix$detectFixedSkinRoot(final ModelPart root, final boolean slim, final CallbackInfo ci) {
        if (((LegSeamFixMarker) (Object) root).legSeamFix$isFixed()
            && !((Object) this instanceof PlayerCapeModel)
            && !((Object) this instanceof PlayerEarsModel)) {
            this.legSeamFix$fixed = true;
        }
    }

    @Inject(
        method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/model/HumanoidModel;setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V",
            shift = At.Shift.AFTER
        )
    )
    private void legSeamFix$clearStandingLegRotation(final AvatarRenderState state, final CallbackInfo ci) {
        if (this.legSeamFix$fixed && !state.isPassenger) {
            LegSeamGeometry.clearVanillaStandingLegRotation(this.rightLeg, this.leftLeg);
        }
    }
}
