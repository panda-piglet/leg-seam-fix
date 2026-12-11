package com.piglet.legseamfix.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.piglet.legseamfix.core.LegSeamGeometry;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Intercepts only the two {@code PlayerModel.createMesh} calls inside
 * {@code LayerDefinitions.createRoots()} ({@code ModelLayers.PLAYER} and
 * {@code ModelLayers.PLAYER_SLIM}), leaving {@code AdultPiglinModel},
 * {@code PlayerCapeModel}, {@code PlayerEarsModel}, player armor layers,
 * and all non-player humanoid models completely untouched.
 */
@Mixin(LayerDefinitions.class)
public abstract class LayerDefinitionsMixin {
    @WrapOperation(
        method = "createRoots",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/model/player/PlayerModel;createMesh(Lnet/minecraft/client/model/geom/builders/CubeDeformation;Z)Lnet/minecraft/client/model/geom/builders/MeshDefinition;"
        )
    )
    private static MeshDefinition legSeamFix$adjustPlayerLegMesh(
        final CubeDeformation scale,
        final boolean slim,
        final Operation<MeshDefinition> original
    ) {
        MeshDefinition mesh = original.call(scale, slim);
        LegSeamGeometry.applyToPlayerMesh(mesh, slim);
        return mesh;
    }
}
