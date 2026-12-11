package com.piglet.legseamfix.core;

/**
 * Centralized geometric constants, micro-gap parameters, and shared boundary constraints
 * for Leg Seam Fix.
 *
 * <p>Uses the verified C1b + W1 parameters ({@code BASE_EPSILON = 0.002F},
 * {@code PANTS_EPSILON = 0.0005F}, {@code WAIST_DEPTH_EPSILON = 0.002F}), preserving vanilla
 * outer X silhouettes (±3.9 mu base, ±4.15 mu pants), leg pivots (±1.9 mu), torso/jacket
 * geometry, and box dimensions (4x12x4) so UV coordinates remain 100% identical to vanilla.
 *
 * <p>Core 2D geometry and optional third-party rendering adapters share these unified
 * geometric constraints while keeping rendering adaptation strictly isolated.
 */
public final class LegSeamParameters {
    public static final String MOD_ID = "leg_seam_fix";

    // Verified C1b micro-gap parameters (in model units, 1 mu = 1/16 block before player 0.9375 scale)
    public static final float BASE_EPSILON = 0.002F;
    public static final float PANTS_EPSILON = 0.0005F;

    // Verified W1 waist separation parameters (Z front/back and outer-hip lateral separation)
    public static final float WAIST_DEPTH_EPSILON = 0.002F;
    public static final float WAIST_OUTER_EPSILON = 0.002F;

    // Verified Minecraft 26.4 vanilla player torso & leg constants
    public static final float VANILLA_BODY_OUTER_X = 4.0F;
    public static final float VANILLA_BODY_HALF_Z = 2.0F;
    public static final float VANILLA_JACKET_GROW = 0.25F;
    public static final float VANILLA_JACKET_OUTER_X = VANILLA_BODY_OUTER_X + VANILLA_JACKET_GROW; // 4.25F
    public static final float VANILLA_JACKET_HALF_Z = VANILLA_BODY_HALF_Z + VANILLA_JACKET_GROW;   // 2.25F

    public static final float VANILLA_LEG_PIVOT_X = 1.9F;
    public static final float VANILLA_LEG_PIVOT_Y = 12.0F;
    public static final float VANILLA_LEG_PIVOT_Z = 0.0F;
    public static final float VANILLA_BOX_MIN_X = -2.0F;
    public static final float VANILLA_BOX_MIN_Y = 0.0F;
    public static final float VANILLA_BOX_MIN_Z = -2.0F;
    public static final float VANILLA_BOX_WIDTH = 4.0F;
    public static final float VANILLA_BOX_HEIGHT = 12.0F;
    public static final float VANILLA_BOX_DEPTH = 4.0F;
    public static final float VANILLA_BASE_HALF_Z = VANILLA_BOX_DEPTH * 0.5F;                       // 2.0F
    public static final float VANILLA_BASE_OUTER_X = VANILLA_LEG_PIVOT_X + VANILLA_BOX_WIDTH * 0.5F; // 3.9F
    public static final float VANILLA_PANTS_GROW = 0.25F;
    public static final float VANILLA_PANTS_OUTER_X = VANILLA_BASE_OUTER_X + VANILLA_PANTS_GROW;    // 4.15F
    public static final float VANILLA_DUCK_WALK_ROTATION = 0.005F;

    public static final LegSeamParameters C1B = new LegSeamParameters("c1b", BASE_EPSILON, PANTS_EPSILON, WAIST_DEPTH_EPSILON);

    private final String name;
    private final float baseEpsilon;
    private final float pantsEpsilon;
    private final float waistDepthEpsilon;
    private final BoxHorizontalSpec rightBase;
    private final BoxHorizontalSpec leftBase;
    private final BoxHorizontalSpec rightPants;
    private final BoxHorizontalSpec leftPants;

    public LegSeamParameters(
        final String name,
        final float baseEpsilon,
        final float pantsEpsilon,
        final float waistDepthEpsilon
    ) {
        if (!(baseEpsilon > pantsEpsilon && pantsEpsilon > 0.0F)) {
            throw new IllegalArgumentException(
                "Parameters must satisfy 0 < pantsEpsilon < baseEpsilon (got base=" + baseEpsilon + ", pants=" + pantsEpsilon + ")"
            );
        }
        if (!(waistDepthEpsilon >= 0.0F && waistDepthEpsilon < VANILLA_PANTS_GROW)) {
            throw new IllegalArgumentException(
                "Parameters must satisfy 0 <= waistDepthEpsilon < " + VANILLA_PANTS_GROW + " (got " + waistDepthEpsilon + ")"
            );
        }
        this.name = name;
        this.baseEpsilon = baseEpsilon;
        this.pantsEpsilon = pantsEpsilon;
        this.waistDepthEpsilon = waistDepthEpsilon;
        this.rightBase = deriveSpec(VANILLA_LEG_PIVOT_X, VANILLA_BASE_OUTER_X, baseEpsilon, true);
        this.leftBase = deriveSpec(VANILLA_LEG_PIVOT_X, VANILLA_BASE_OUTER_X, baseEpsilon, false);
        this.rightPants = deriveSpec(VANILLA_LEG_PIVOT_X, VANILLA_PANTS_OUTER_X, pantsEpsilon, true);
        this.leftPants = deriveSpec(VANILLA_LEG_PIVOT_X, VANILLA_PANTS_OUTER_X, pantsEpsilon, false);
    }

    /**
     * Derives UV-preserving {@code (minX, growX)} for a {@code width = 4.0} box so its baked
     * local vertices map cleanly to world {@code [-outerX, -epsilon]} (right leg) or
     * {@code [+epsilon, +outerX]} (left leg).
     */
    public static BoxHorizontalSpec deriveSpec(
        final float pivotX,
        final float outerX,
        final float epsilon,
        final boolean rightLeg
    ) {
        float worldMinX = rightLeg ? -outerX : epsilon;
        float worldMaxX = rightLeg ? -epsilon : outerX;
        float signedPivotX = rightLeg ? -pivotX : pivotX;
        float localMinEdge = worldMinX - signedPivotX;
        float localMaxEdge = worldMaxX - signedPivotX;
        float growX = (localMaxEdge - localMinEdge - VANILLA_BOX_WIDTH) * 0.5F;
        float minX = (localMinEdge + localMaxEdge) * 0.5F - VANILLA_BOX_WIDTH * 0.5F;
        return new BoxHorizontalSpec(minX, growX, worldMinX, worldMaxX);
    }

    /**
     * Returns the fixed production geometry parameter set (C1b + W1).
     */
    public static LegSeamParameters active() {
        return C1B;
    }

    public String name() {
        return this.name;
    }

    public float baseEpsilon() {
        return this.baseEpsilon;
    }

    public float pantsEpsilon() {
        return this.pantsEpsilon;
    }

    public float waistDepthEpsilon() {
        return this.waistDepthEpsilon;
    }

    public float waistOuterEpsilon() {
        return WAIST_OUTER_EPSILON;
    }

    public float pantsGrowZ() {
        return VANILLA_PANTS_GROW - this.waistDepthEpsilon;
    }

    public float pants2dHalfZ() {
        return VANILLA_BASE_HALF_Z + pantsGrowZ();
    }

    public BoxHorizontalSpec rightBase() {
        return this.rightBase;
    }

    public BoxHorizontalSpec leftBase() {
        return this.leftBase;
    }

    public BoxHorizontalSpec rightPants() {
        return this.rightPants;
    }

    public BoxHorizontalSpec leftPants() {
        return this.leftPants;
    }

    public record BoxHorizontalSpec(float minX, float growX, float expectedWorldMinX, float expectedWorldMaxX) {
        public float bakedLocalMinX() {
            return this.minX - this.growX;
        }

        public float bakedLocalMaxX() {
            return this.minX + VANILLA_BOX_WIDTH + this.growX;
        }
    }
}
