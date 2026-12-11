package com.piglet.legseamfix.mixin;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.PartDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PartDefinition.class)
public interface PartDefinitionAccessor {
    @Accessor("partPose")
    PartPose legSeamFix$getPartPose();
}
