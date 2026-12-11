package com.piglet.legseamfix.compat.skinlayers3d;

import com.mojang.blaze3d.vertex.PoseStack;
import com.piglet.legseamfix.core.LegSeamParameters;

/**
 * Pure geometric constraint solver mapping Leg Seam Fix's core separation rules
 * onto Skin Layers 3D's live 3D/2D mixed outer-layer rendering state.
 *
 * <p>Resolves three documented 3D conflicts without mutating cached mesh vertices:
 * <ol>
 *   <li>3D left/right pants midline overlap ({@code ±0.40 mu} unmodified -> strictly separated at {@code ±pantsEpsilon}).</li>
 *   <li>Waist front/back Z coplanarity between jacket and pants across 3D/3D, 2D/3D, and 3D/2D modes.</li>
 *   <li>Waist outer-hip X coplanarity against both jacket outer edge and vanilla torso ({@code ±4.0 mu}).</li>
 * </ol>
 */
public final class SkinLayers3DGeometry {
    // Skin Layers 3D hardcoded leg/body half-extents before OffsetProvider scaling (in mu)
    public static final float SL3D_LEG_LOCAL_HALF_X = 2.0F;
    public static final float SL3D_LEG_LOCAL_HALF_Z = 2.0F;
    public static final float SL3D_BODY_LOCAL_HALF_X = 4.0F;
    public static final float SL3D_BODY_LOCAL_HALF_Z = 2.0F;
    public static final float SL3D_HEIGHT_SCALING = 1.035F;
    public static final float SL3D_Y_OFFSET_MU = -0.2F;

    private static final float COPLANAR_GUARD_TOLERANCE = 1.0E-6F;
    private static final float IDENTITY_TOLERANCE = 1.0E-6F;

    private SkinLayers3DGeometry() {
    }

    /**
     * Computes exact per-part affine transforms for the current frame's actual 3D injection state.
     * Returns identity transforms whenever no adjustment is required.
     */
    public static CompatPlan computePlan(
        final LegSeamParameters params,
        final float baseVoxelSize,
        final float bodyVoxelWidthSize,
        final boolean jacket3D,
        final boolean rightPants3D,
        final boolean leftPants3D
    ) {
        if (!isValidVoxelConfig(baseVoxelSize, bodyVoxelWidthSize)
            || (!jacket3D && !rightPants3D && !leftPants3D)) {
            return CompatPlan.IDENTITY;
        }

        final float waistDepthEps = params.waistDepthEpsilon();
        final float waistOuterEps = params.waistOuterEpsilon();
        final float pants2dHalfZ = params.pants2dHalfZ();
        final float pants2dOuterX = LegSeamParameters.VANILLA_PANTS_OUTER_X;

        final boolean any2dPants = !rightPants3D || !leftPants3D;
        final boolean any3dPants = rightPants3D || leftPants3D;

        // 1. Effective jacket bounds.
        //    Only nudge 3D jacket if mixed with at least one 2D pants layer AND within waist epsilon.
        float jacketOuterX;
        float jacketHalfZ;
        AffineTransform jacketTransform = AffineTransform.IDENTITY;
        if (jacket3D) {
            float rawJacketOuterX = SL3D_BODY_LOCAL_HALF_X * bodyVoxelWidthSize;
            float rawJacketHalfZ = SL3D_BODY_LOCAL_HALF_Z * baseVoxelSize;
            jacketOuterX = rawJacketOuterX;
            jacketHalfZ = rawJacketHalfZ;

            if (any2dPants) {
                if (waistDepthEps > 0.0F && Math.abs(jacketHalfZ - pants2dHalfZ) < waistDepthEps - COPLANAR_GUARD_TOLERANCE) {
                    jacketHalfZ = pants2dHalfZ + waistDepthEps;
                }
                if (waistOuterEps > 0.0F && Math.abs(jacketOuterX - pants2dOuterX) < waistOuterEps - COPLANAR_GUARD_TOLERANCE) {
                    jacketOuterX = pants2dOuterX + waistOuterEps;
                }
            }

            float jacketScaleX = jacketOuterX / rawJacketOuterX;
            float jacketScaleZ = jacketHalfZ / rawJacketHalfZ;
            jacketTransform = AffineTransform.of(0.0F, jacketScaleX, jacketScaleZ);
        } else {
            jacketOuterX = LegSeamParameters.VANILLA_JACKET_OUTER_X;
            jacketHalfZ = LegSeamParameters.VANILLA_JACKET_HALF_Z;
        }

        if (!any3dPants) {
            return new CompatPlan(jacketTransform, AffineTransform.IDENTITY, AffineTransform.IDENTITY);
        }

        // 2. 3D pants target world bounds.
        final float rawPantsHalfX = SL3D_LEG_LOCAL_HALF_X * baseVoxelSize;
        final float rawPantsHalfZ = SL3D_LEG_LOCAL_HALF_Z * baseVoxelSize;
        final float innerTarget = params.pantsEpsilon();

        float outerTarget = LegSeamParameters.VANILLA_LEG_PIVOT_X + rawPantsHalfX;
        if (waistOuterEps > 0.0F && Math.abs(outerTarget - jacketOuterX) < waistOuterEps - COPLANAR_GUARD_TOLERANCE) {
            outerTarget = jacketOuterX - waistOuterEps;
        }
        // Prevent 3D pants outer face from becoming coplanar with vanilla torso X = ±4.0 (e.g., baseVoxelSize = 1.050)
        if (waistOuterEps > 0.0F
            && Math.abs(outerTarget - LegSeamParameters.VANILLA_BODY_OUTER_X) < waistOuterEps - COPLANAR_GUARD_TOLERANCE) {
            outerTarget = LegSeamParameters.VANILLA_BODY_OUTER_X + waistOuterEps;
        }

        float targetHalfZ = rawPantsHalfZ;
        if (waistDepthEps > 0.0F && Math.abs(rawPantsHalfZ - jacketHalfZ) < waistDepthEps - COPLANAR_GUARD_TOLERANCE) {
            // Protect minimum slider values (e.g. baseVoxelSize = 1.001 -> 2.002) from collapsing onto base leg Z = 2.0
            float availableFromBase = jacketHalfZ - LegSeamParameters.VANILLA_BASE_HALF_Z;
            float effectiveEps = Math.min(waistDepthEps, 0.5F * availableFromBase);
            if (effectiveEps > 0.0F) {
                targetHalfZ = jacketHalfZ - effectiveEps;
            }
        }

        // Right leg (pivot -1.9): leg-local X in [-(outerTarget - 1.9), +(1.9 - innerTarget)]
        float rightLocalMinX = -(outerTarget - LegSeamParameters.VANILLA_LEG_PIVOT_X);
        float rightLocalMaxX = LegSeamParameters.VANILLA_LEG_PIVOT_X - innerTarget;
        float rightShiftXMu = 0.5F * (rightLocalMinX + rightLocalMaxX);
        float halfWidthX = 0.5F * (rightLocalMaxX - rightLocalMinX);

        float pantsScaleX = halfWidthX / rawPantsHalfX;
        float pantsScaleZ = targetHalfZ / rawPantsHalfZ;

        AffineTransform rightTransform = rightPants3D
            ? AffineTransform.of(rightShiftXMu, pantsScaleX, pantsScaleZ)
            : AffineTransform.IDENTITY;
        AffineTransform leftTransform = leftPants3D
            ? AffineTransform.of(-rightShiftXMu, pantsScaleX, pantsScaleZ)
            : AffineTransform.IDENTITY;

        return new CompatPlan(jacketTransform, rightTransform, leftTransform);
    }

    public static boolean isValidVoxelConfig(final float baseVoxelSize, final float bodyVoxelWidthSize) {
        return Float.isFinite(baseVoxelSize)
            && Float.isFinite(bodyVoxelWidthSize)
            && baseVoxelSize > 1.0F
            && bodyVoxelWidthSize > 1.0F;
    }

    /**
     * Immutable pre-delegate PoseStack transform (in model units for X translation, unitless for X/Z scale).
     */
    public record AffineTransform(float shiftXMu, float scaleX, float scaleZ) {
        public static final AffineTransform IDENTITY = new AffineTransform(0.0F, 1.0F, 1.0F);

        public static AffineTransform of(final float shiftXMu, final float scaleX, final float scaleZ) {
            if (Math.abs(shiftXMu) <= IDENTITY_TOLERANCE
                && Math.abs(scaleX - 1.0F) <= IDENTITY_TOLERANCE
                && Math.abs(scaleZ - 1.0F) <= IDENTITY_TOLERANCE) {
                return IDENTITY;
            }
            return new AffineTransform(shiftXMu, scaleX, scaleZ);
        }

        public boolean isIdentity() {
            return this == IDENTITY
                || (Math.abs(this.shiftXMu) <= IDENTITY_TOLERANCE
                && Math.abs(this.scaleX - 1.0F) <= IDENTITY_TOLERANCE
                && Math.abs(this.scaleZ - 1.0F) <= IDENTITY_TOLERANCE);
        }

        /**
         * Applies translation (converted from mu to block units via {@code / 16.0F}) followed by
         * non-uniform X/Z scale to {@code stack}, without pushing or popping pose entries.
         */
        public void applyToPoseStack(final PoseStack stack) {
            if (isIdentity()) {
                return;
            }
            if (Math.abs(this.shiftXMu) > IDENTITY_TOLERANCE) {
                stack.translate(this.shiftXMu / 16.0F, 0.0F, 0.0F);
            }
            if (Math.abs(this.scaleX - 1.0F) > IDENTITY_TOLERANCE
                || Math.abs(this.scaleZ - 1.0F) > IDENTITY_TOLERANCE) {
                stack.scale(this.scaleX, 1.0F, this.scaleZ);
            }
        }
    }

    public record CompatPlan(
        AffineTransform jacketTransform,
        AffineTransform rightPantsTransform,
        AffineTransform leftPantsTransform
    ) {
        public static final CompatPlan IDENTITY = new CompatPlan(
            AffineTransform.IDENTITY,
            AffineTransform.IDENTITY,
            AffineTransform.IDENTITY
        );

        public boolean isIdentity() {
            return this.jacketTransform.isIdentity()
                && this.rightPantsTransform.isIdentity()
                && this.leftPantsTransform.isIdentity();
        }
    }
}
