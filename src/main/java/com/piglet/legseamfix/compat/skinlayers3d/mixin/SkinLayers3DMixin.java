package com.piglet.legseamfix.compat.skinlayers3d.mixin;

import com.piglet.legseamfix.compat.skinlayers3d.SkinLayers3DCompat;
import com.piglet.legseamfix.internal.LegSeamFixMarker;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Optional Skin Layers 3D compatibility mixin (loaded only when {@code SkinLayers3DMixinPlugin}
 * verifies a compatible Skin Layers 3D installation).
 *
 * <p>Lives in its own dedicated {@code .mixin} subpackage so Sponge Mixin's package ownership
 * rule never blocks loading {@link SkinLayers3DCompat}, {@code OffsetProviderWrapper}, or
 * {@code SkinLayers3DGeometry}.
 *
 * <p>Uses {@code priority = 1500} at {@code @At("TAIL")} of {@code PlayerModel.setupAnim}
 * so it executes strictly after Skin Layers 3D's {@code PlayerModelMixin} (default
 * {@code priority = 1000}, {@code @At("TAIL")}) has cleared previous frame injections and
 * populated the current frame's 3D {@code Mesh} and {@code OffsetProvider} bindings.
 */
@Mixin(value = PlayerModel.class, priority = 1500)
public abstract class SkinLayers3DMixin {
    @Shadow
    public ModelPart jacket;
    @Shadow
    public ModelPart leftPants;
    @Shadow
    public ModelPart rightPants;

    @Inject(
        method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V",
        at = @At("TAIL")
    )
    private void legSeamFix$adaptSkinLayers3DOffsets(final AvatarRenderState state, final CallbackInfo ci) {
        if (((LegSeamFixMarker) (Object) this).legSeamFix$isFixed()) {
            SkinLayers3DCompat.applyToModelParts(this.jacket, this.rightPants, this.leftPants);
        }
    }
}
