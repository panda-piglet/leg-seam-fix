package com.piglet.legseamfix.mixin;

import com.piglet.legseamfix.internal.LegSeamFixMarker;
import java.util.function.UnaryOperator;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Carries the Leg Seam Fix marker on a fixed player root {@link PartDefinition}
 * and propagates it through baking and mesh transforms onto the resulting {@link ModelPart}.
 */
@Mixin(PartDefinition.class)
public abstract class PartDefinitionMixin implements LegSeamFixMarker {
    @Unique
    private boolean legSeamFix$fixed;

    @Override
    public boolean legSeamFix$isFixed() {
        return this.legSeamFix$fixed;
    }

    @Override
    public void legSeamFix$markFixed() {
        this.legSeamFix$fixed = true;
    }

    @Inject(method = "bake(II)Lnet/minecraft/client/model/geom/ModelPart;", at = @At("RETURN"))
    private void legSeamFix$propagateToModelPart(
        final int texScaleX,
        final int texScaleY,
        final CallbackInfoReturnable<ModelPart> cir
    ) {
        if (this.legSeamFix$fixed) {
            ((LegSeamFixMarker) (Object) cir.getReturnValue()).legSeamFix$markFixed();
        }
    }

    @Inject(method = "transformed(Ljava/util/function/UnaryOperator;)Lnet/minecraft/client/model/geom/builders/PartDefinition;", at = @At("RETURN"))
    private void legSeamFix$propagateOnTransformed(
        final UnaryOperator<PartPose> function,
        final CallbackInfoReturnable<PartDefinition> cir
    ) {
        if (this.legSeamFix$fixed) {
            ((LegSeamFixMarker) (Object) cir.getReturnValue()).legSeamFix$markFixed();
        }
    }

    @Inject(method = "transformCubes(Ljava/util/function/UnaryOperator;)Lnet/minecraft/client/model/geom/builders/PartDefinition;", at = @At("RETURN"))
    private void legSeamFix$propagateOnTransformCubes(
        final UnaryOperator<CubeDefinition> transformer,
        final CallbackInfoReturnable<PartDefinition> cir
    ) {
        if (this.legSeamFix$fixed) {
            ((LegSeamFixMarker) (Object) cir.getReturnValue()).legSeamFix$markFixed();
        }
    }
}
