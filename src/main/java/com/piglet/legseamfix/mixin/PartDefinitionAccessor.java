package com.piglet.legseamfix.mixin;

import java.util.List;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(PartDefinition.class)
public interface PartDefinitionAccessor {
    @Accessor("partPose")
    PartPose legSeamFix$getPartPose();

    @Accessor("cubes")
    List<CubeDefinition> legSeamFix$getCubes();

    @Invoker("<init>")
    static PartDefinition legSeamFix$create(final List<CubeDefinition> cubes, final PartPose partPose) {
        throw new AssertionError();
    }
}
