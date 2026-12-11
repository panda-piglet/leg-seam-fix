package com.piglet.legseamfix.mixin;

import com.piglet.legseamfix.internal.LegSeamFixMarker;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Carries the propagated Leg Seam Fix marker on a baked player root {@link ModelPart}.
 */
@Mixin(ModelPart.class)
public abstract class ModelPartMixin implements LegSeamFixMarker {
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
}
