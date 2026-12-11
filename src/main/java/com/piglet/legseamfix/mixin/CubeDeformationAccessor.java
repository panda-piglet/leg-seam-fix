package com.piglet.legseamfix.mixin;

import net.minecraft.client.model.geom.builders.CubeDeformation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CubeDeformation.class)
public interface CubeDeformationAccessor {
    @Accessor("growX")
    float legSeamFix$getGrowX();

    @Accessor("growY")
    float legSeamFix$getGrowY();

    @Accessor("growZ")
    float legSeamFix$getGrowZ();
}
