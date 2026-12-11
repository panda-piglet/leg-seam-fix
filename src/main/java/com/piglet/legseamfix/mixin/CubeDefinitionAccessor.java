package com.piglet.legseamfix.mixin;

import java.util.Set;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeDefinition;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.core.Direction;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CubeDefinition.class)
public interface CubeDefinitionAccessor {
    @Accessor("comment")
    @Nullable String legSeamFix$getComment();

    @Accessor("origin")
    Vector3fc legSeamFix$getOrigin();

    @Accessor("dimensions")
    Vector3fc legSeamFix$getDimensions();

    @Accessor("grow")
    CubeDeformation legSeamFix$getGrow();

    @Accessor("mirror")
    boolean legSeamFix$isMirror();

    @Accessor("texCoord")
    UVPair legSeamFix$getTexCoord();

    @Accessor("texScale")
    UVPair legSeamFix$getTexScale();

    @Accessor("visibleFaces")
    Set<Direction> legSeamFix$getVisibleFaces();
}
