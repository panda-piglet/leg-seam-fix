package com.piglet.legseamfix.compat.skinlayers3d;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import com.piglet.legseamfix.core.LegSeamParameters;
import java.util.Optional;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

/**
 * Pure geometric, matrix-order, mixed-mode, and version-gate unit tests that run in the
 * primary test suite (with zero Skin Layers 3D runtime classpath dependency).
 */
class SkinLayers3DGeometryTest {
    private static final float TOL = 1.0E-4F;

    @Test
    void twoDOnlyModeReturnsPureIdentityAndDoesNothing() {
        SkinLayers3DGeometry.CompatPlan plan = SkinLayers3DGeometry.computePlan(
            LegSeamParameters.C1B, 1.15F, 1.05F, false, false, false
        );
        assertTrue(plan.isIdentity());
    }

    @Test
    void invalidVoxelConfigsSafelyReturnIdentity() {
        float[][] invalid = {
            {0.0F, 1.05F},
            {1.0F, 1.05F},
            {-1.15F, 1.05F},
            {Float.NaN, 1.05F},
            {Float.POSITIVE_INFINITY, 1.05F},
            {1.15F, 1.0F},
            {1.15F, Float.NaN}
        };
        for (float[] cfg : invalid) {
            assertTrue(
                SkinLayers3DGeometry.computePlan(LegSeamParameters.C1B, cfg[0], cfg[1], true, true, true).isIdentity(),
                "Invalid config must return identity: " + cfg[0] + ", " + cfg[1]
            );
        }
    }

    @Test
    void poseStackMatrixOrderAndUnitConversionProduceExactWorldBoundsAtDefaultConfig() {
        LegSeamParameters params = LegSeamParameters.C1B;
        float s = 1.15F;
        float w = 1.05F;
        SkinLayers3DGeometry.CompatPlan plan = SkinLayers3DGeometry.computePlan(params, s, w, true, true, true);

        // Default 3D/3D does not need to touch 3D jacket
        assertTrue(plan.jacketTransform().isIdentity());
        assertFalse(plan.rightPantsTransform().isIdentity());
        assertFalse(plan.leftPantsTransform().isIdentity());

        float[] jBounds = transformBoxViaPoseStack(
            0.0F, 0.0F, 4.0F, 12.0F, 2.0F, w, s, plan.jacketTransform()
        );
        float[] rBounds = transformBoxViaPoseStack(
            -LegSeamParameters.VANILLA_LEG_PIVOT_X, 12.0F, 2.0F, 12.0F, 2.0F, s, s, plan.rightPantsTransform()
        );
        float[] lBounds = transformBoxViaPoseStack(
            LegSeamParameters.VANILLA_LEG_PIVOT_X, 12.0F, 2.0F, 12.0F, 2.0F, s, s, plan.leftPantsTransform()
        );

        // 3D Jacket unchanged: [-4.20, +4.20] x [-0.207, +12.213] x [-2.30, +2.30]
        assertBounds(jBounds, -4.2000F, 4.2000F, -0.2070F, 12.2130F, -2.3000F, 2.3000F);

        // 3D Right Pants: [-4.198, -0.0005] x [+11.793, +24.213] x [-2.298, +2.298]
        assertBounds(rBounds, -4.1980F, -0.0005F, 11.7930F, 24.2130F, -2.2980F, 2.2980F);

        // 3D Left Pants: [+0.0005, +4.198] x [+11.793, +24.213] x [-2.298, +2.298]
        assertBounds(lBounds, 0.0005F, 4.1980F, 11.7930F, 24.2130F, -2.2980F, 2.2980F);

        // Strictly separated across midline (0.001 mu), nested outside base legs (±0.002), separated from jacket by 0.002
        assertEquals(0.0010F, lBounds[0] - rBounds[1], TOL);
        assertEquals(0.0020F, jBounds[5] - rBounds[5], TOL);
        assertEquals(0.0020F, Math.abs(rBounds[0] - jBounds[0]), TOL);
    }

    @Test
    void mixed3DJacketAnd2DPantsOnlyNudgesJacketAtCriticalCoplanarConfigs() {
        LegSeamParameters params = LegSeamParameters.C1B;

        // Default config (s=1.15 -> Z=2.30 vs 2D pants 2.248; w=1.05 -> X=4.20 vs 4.15): NO transform applied!
        SkinLayers3DGeometry.CompatPlan defaultMixed = SkinLayers3DGeometry.computePlan(params, 1.15F, 1.05F, true, false, false);
        assertTrue(defaultMixed.isIdentity(), "3D Jacket + 2D Pants at default config should apply zero transform");

        // Critical Z value selectable on slider: s = 1.124 -> 2s = 2.248 == core 2D pants halfZ
        SkinLayers3DGeometry.CompatPlan criticalZ = SkinLayers3DGeometry.computePlan(params, 1.124F, 1.05F, true, false, false);
        assertFalse(criticalZ.jacketTransform().isIdentity());
        float[] jCritZ = transformBoxViaPoseStack(0.0F, 0.0F, 4.0F, 12.0F, 2.0F, 1.05F, 1.124F, criticalZ.jacketTransform());
        assertEquals(2.2500F, jCritZ[5], TOL);
        assertEquals(0.0020F, jCritZ[5] - params.pants2dHalfZ(), TOL);
        assertEquals(4.2000F, jCritZ[1], TOL); // X untouched

        // Critical X value (manual json): w = 1.0375 -> 4w = 4.150 == 2D pants outer X
        SkinLayers3DGeometry.CompatPlan criticalX = SkinLayers3DGeometry.computePlan(params, 1.15F, 1.0375F, true, false, false);
        assertFalse(criticalX.jacketTransform().isIdentity());
        float[] jCritX = transformBoxViaPoseStack(0.0F, 0.0F, 4.0F, 12.0F, 2.0F, 1.0375F, 1.15F, criticalX.jacketTransform());
        assertEquals(4.1520F, jCritX[1], TOL);
        assertEquals(2.3000F, jCritX[5], TOL); // Z untouched
    }

    @Test
    void allMixedModesSingleSideAndCriticalBoundarySweepMaintainStrictSeparation() {
        LegSeamParameters params = LegSeamParameters.C1B;
        float[] sValues = {1.001F, 1.002F, 1.050F, 1.0505F, 1.051F, 1.100F, 1.123F, 1.124F, 1.1245F, 1.125F, 1.126F, 1.150F, 1.175F, 1.250F, 1.400F};
        float[] wValues = {1.001F, 1.037F, 1.0375F, 1.038F, 1.050F, 1.0625F, 1.150F, 1.400F};
        boolean[][] modes = {
            {false, false, false}, // 2D-J + 2D-P
            {false, true, true},   // 2D-J + 3D-P
            {true, true, true},    // 3D-J + 3D-P
            {true, false, false},  // 3D-J + 2D-P
            {true, true, false},   // 3D-J + R3D/L2D
            {true, false, true},   // 3D-J + R2D/L3D
            {false, true, false},  // 2D-J + R3D/L2D
            {false, false, true}   // 2D-J + R2D/L3D
        };

        for (boolean[] mode : modes) {
            boolean j3 = mode[0], r3 = mode[1], l3 = mode[2];
            for (float s : sValues) {
                for (float w : wValues) {
                    SkinLayers3DGeometry.CompatPlan plan = SkinLayers3DGeometry.computePlan(params, s, w, j3, r3, l3);

                    float[] jB = j3
                        ? transformBoxViaPoseStack(0.0F, 0.0F, 4.0F, 12.0F, 2.0F, w, s, plan.jacketTransform())
                        : new float[]{-4.25F, 4.25F, -0.25F, 12.25F, -2.25F, 2.25F};
                    float[] rB = r3
                        ? transformBoxViaPoseStack(-1.9F, 12.0F, 2.0F, 12.0F, 2.0F, s, s, plan.rightPantsTransform())
                        : new float[]{-4.15F, -params.pantsEpsilon(), 11.75F, 24.25F, -params.pants2dHalfZ(), params.pants2dHalfZ()};
                    float[] lB = l3
                        ? transformBoxViaPoseStack(1.9F, 12.0F, 2.0F, 12.0F, 2.0F, s, s, plan.leftPantsTransform())
                        : new float[]{params.pantsEpsilon(), 4.15F, 11.75F, 24.25F, -params.pants2dHalfZ(), params.pants2dHalfZ()};

                    // 1. Midline separation: right pants strictly left of X=0, left pants strictly right of X=0
                    assertEquals(-params.pantsEpsilon(), rB[1], TOL);
                    assertEquals(params.pantsEpsilon(), lB[0], TOL);
                    assertTrue(lB[0] - rB[1] >= 0.00099F, "Pants midline gap too small");

                    // 2. Strict nesting outside C1b base legs ([-3.9, -0.002], [+0.002, +3.9], Z=[-2, +2])
                    assertTrue(rB[0] <= -3.901F, "Right pants outer must stay outside base leg");
                    assertTrue(lB[1] >= 3.901F, "Left pants outer must stay outside base leg");
                    assertTrue(rB[5] >= 2.0009F && lB[5] >= 2.0009F, "Pants Z must stay outside base leg Z=2.0");
                    assertTrue(jB[5] >= 2.0019F, "Jacket Z must stay outside body Z=2.0");

                    // 3. Non-coplanarity between Jacket and Pants (front/back Z and outer hip X)
                    assertTrue(Math.abs(jB[5] - rB[5]) >= 0.00099F, "Jacket/RightPants Z coplanar at s=" + s + ", w=" + w);
                    assertTrue(Math.abs(jB[5] - lB[5]) >= 0.00099F, "Jacket/LeftPants Z coplanar at s=" + s + ", w=" + w);
                    assertTrue(Math.abs(jB[0] - rB[0]) >= 0.0019F, "Jacket/RightPants outer X coplanar at s=" + s + ", w=" + w);
                    assertTrue(Math.abs(jB[1] - lB[1]) >= 0.0019F, "Jacket/LeftPants outer X coplanar at s=" + s + ", w=" + w);

                    // 4. Non-coplanarity between 3D Pants outer X and vanilla torso body outer X (±4.0)
                    assertTrue(Math.abs(Math.abs(rB[0]) - 4.0F) >= 0.0019F, "RightPants/Body outer X coplanar at s=" + s);
                    assertTrue(Math.abs(Math.abs(lB[1]) - 4.0F) >= 0.0019F, "LeftPants/Body outer X coplanar at s=" + s);
                }
            }
        }
    }

    @Test
    void mixinPluginGateHandlesAbsentUnverifiedAndMissingAbiSafely() {
        ClassLoader noSl3dLoader = getClass().getClassLoader();

        // State 1: absent
        SkinLayers3DMixinPlugin.GateDecision absent = SkinLayers3DMixinPlugin.evaluate(Optional.empty(), noSl3dLoader);
        assertEquals(SkinLayers3DMixinPlugin.GateState.ABSENT, absent.state());
        assertFalse(absent.enabled());

        // State 3a: unverified version
        SkinLayers3DMixinPlugin.GateDecision unverified = SkinLayers3DMixinPlugin.evaluate(Optional.of("1.13.0"), noSl3dLoader);
        assertEquals(SkinLayers3DMixinPlugin.GateState.DISABLED_UNVERIFIED_VERSION, unverified.state());
        assertFalse(unverified.enabled());

        // State 3b: claims 1.12.0 but classes are missing / altered ABI
        SkinLayers3DMixinPlugin.GateDecision brokenAbi = SkinLayers3DMixinPlugin.evaluate(Optional.of("1.12.0"), noSl3dLoader);
        assertEquals(SkinLayers3DMixinPlugin.GateState.DISABLED_ABI_MISMATCH, brokenAbi.state());
        assertFalse(brokenAbi.enabled());
    }

    private static float[] transformBoxViaPoseStack(
        final float pivotXMu,
        final float pivotYMu,
        final float halfXMu,
        final float heightMu,
        final float halfZMu,
        final float sl3dScaleX,
        final float sl3dScaleZ,
        final SkinLayers3DGeometry.AffineTransform compatTransform
    ) {
        PoseStack stack = new PoseStack();
        stack.pushPose();
        // Parent part pivot translation
        stack.translate(pivotXMu / 16.0F, pivotYMu / 16.0F, 0.0F);
        // Leg Seam Fix pre-delegate transform
        compatTransform.applyToPoseStack(stack);
        // Skin Layers 3D OffsetProvider scale + CustomizableModelPart yOffset translation
        stack.scale(sl3dScaleX, SkinLayers3DGeometry.SL3D_HEIGHT_SCALING, sl3dScaleZ);
        stack.translate(0.0F, SkinLayers3DGeometry.SL3D_Y_OFFSET_MU / 16.0F, 0.0F);

        float minX = Float.POSITIVE_INFINITY, maxX = Float.NEGATIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;

        float[] xs = {-halfXMu, halfXMu};
        float[] ys = {0.0F, heightMu};
        float[] zs = {-halfZMu, halfZMu};
        for (float x : xs) {
            for (float y : ys) {
                for (float z : zs) {
                    Vector4f v = new Vector4f(x / 16.0F, y / 16.0F, z / 16.0F, 1.0F);
                    stack.last().pose().transform(v);
                    minX = Math.min(minX, v.x() * 16.0F);
                    maxX = Math.max(maxX, v.x() * 16.0F);
                    minY = Math.min(minY, v.y() * 16.0F);
                    maxY = Math.max(maxY, v.y() * 16.0F);
                    minZ = Math.min(minZ, v.z() * 16.0F);
                    maxZ = Math.max(maxZ, v.z() * 16.0F);
                }
            }
        }
        stack.popPose();
        return new float[]{minX, maxX, minY, maxY, minZ, maxZ};
    }

    private static void assertBounds(
        final float[] actual,
        final float minX,
        final float maxX,
        final float minY,
        final float maxY,
        final float minZ,
        final float maxZ
    ) {
        assertEquals(minX, actual[0], TOL, "minX");
        assertEquals(maxX, actual[1], TOL, "maxX");
        assertEquals(minY, actual[2], TOL, "minY");
        assertEquals(maxY, actual[3], TOL, "maxY");
        assertEquals(minZ, actual[4], TOL, "minZ");
        assertEquals(maxZ, actual[5], TOL, "maxZ");
    }
}
