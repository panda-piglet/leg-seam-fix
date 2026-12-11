package com.piglet.legseamfix.internal;

/**
 * Internal marker propagated along {@code PartDefinition -> ModelPart -> PlayerModel}
 * so every model baked from a fixed player layer receives paired standing-rotation clearing.
 */
public interface LegSeamFixMarker {
    boolean legSeamFix$isFixed();

    void legSeamFix$markFixed();
}
