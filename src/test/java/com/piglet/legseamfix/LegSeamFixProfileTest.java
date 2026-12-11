package com.piglet.legseamfix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.piglet.legseamfix.core.LegSeamParameters;
import org.joml.Matrix3d;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

class LegSeamFixProfileTest {
    private static final float TOL = 1.0E-6F;

    @Test
    void activeParametersAreFixedToApprovedC1bPlusW1AndIgnoreLegacyDevProperties() {
        System.setProperty("leg_seam_fix.preset", "c1");
        System.setProperty("leg_seam_fix.waist_epsilon", "0.0");
        System.setProperty("leg_seam_fix.debug", "true");
        try {
            LegSeamParameters params = LegSeamParameters.active();
            assertEquals("c1b", params.name());
            assertEquals(0.002F, params.baseEpsilon(), TOL);
            assertEquals(0.0005F, params.pantsEpsilon(), TOL);
            assertEquals(0.002F, params.waistDepthEpsilon(), TOL);
            assertEquals(0.248F, params.pantsGrowZ(), TOL);
        } finally {
            System.clearProperty("leg_seam_fix.preset");
            System.clearProperty("leg_seam_fix.waist_epsilon");
            System.clearProperty("leg_seam_fix.debug");
        }
    }

    @Test
    void customMathematicalTestParametersStillDeriveCorrectBounds() {
        LegSeamParameters alt = new LegSeamParameters("test-wide", 0.004F, 0.001F, 0.004F);
        assertEquals(0.004F, alt.baseEpsilon(), TOL);
        assertEquals(0.001F, alt.pantsEpsilon(), TOL);
        assertEquals(0.004F, alt.waistDepthEpsilon(), TOL);
        assertEquals(0.246F, alt.pantsGrowZ(), TOL);
    }

    @Test
    void invalidEpsilonOrderingOrWaistDepthIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new LegSeamParameters("bad1", 0.001F, 0.001F, 0.002F));
        assertThrows(IllegalArgumentException.class, () -> new LegSeamParameters("bad2", 0.001F, 0.002F, 0.002F));
        assertThrows(IllegalArgumentException.class, () -> new LegSeamParameters("bad3", 0.002F, 0.0F, 0.002F));
        assertThrows(IllegalArgumentException.class, () -> new LegSeamParameters("bad4", 0.002F, 0.0005F, -0.001F));
        assertThrows(IllegalArgumentException.class, () -> new LegSeamParameters("bad5", 0.002F, 0.0005F, 0.25F));
    }

    @Test
    void formulaDerivesExactVanillaOuterNestedInnerAndWaistZBounds() {
        LegSeamParameters wideTest = new LegSeamParameters("test-wide", 0.004F, 0.001F, 0.002F);
        for (LegSeamParameters profile : new LegSeamParameters[]{LegSeamParameters.C1B, wideTest}) {
            float pivot = LegSeamParameters.VANILLA_LEG_PIVOT_X;
            float eb = profile.baseEpsilon();
            float ep = profile.pantsEpsilon();
            float wz = profile.waistDepthEpsilon();

            // Right base: world [-3.9, -eb]
            assertEquals(-3.9F, -pivot + profile.rightBase().bakedLocalMinX(), TOL);
            assertEquals(-eb, -pivot + profile.rightBase().bakedLocalMaxX(), TOL);

            // Left base: world [+eb, +3.9]
            assertEquals(eb, pivot + profile.leftBase().bakedLocalMinX(), TOL);
            assertEquals(3.9F, pivot + profile.leftBase().bakedLocalMaxX(), TOL);

            // Right pants: world [-4.15, -ep]
            assertEquals(-4.15F, -pivot + profile.rightPants().bakedLocalMinX(), TOL);
            assertEquals(-ep, -pivot + profile.rightPants().bakedLocalMaxX(), TOL);

            // Left pants: world [+ep, +4.15]
            assertEquals(ep, pivot + profile.leftPants().bakedLocalMinX(), TOL);
            assertEquals(4.15F, pivot + profile.leftPants().bakedLocalMaxX(), TOL);

            // Strict X nesting: -eb < -ep < 0 < +ep < +eb
            assertTrue(-eb < -ep && -ep < 0.0F && 0.0F < ep && ep < eb);

            // W1 waist Z separation: jacket at ±2.25, pants at ±(2.25 - wz)
            assertEquals(0.25F - wz, profile.pantsGrowZ(), TOL);
            assertTrue(wz > 0.0F && (2.0F + profile.pantsGrowZ()) < 2.25F);
        }
    }

    @Test
    void c1bPlusW1MaintainsPositiveArmorClearanceAcrossAllPoses() {
        LegSeamParameters p = LegSeamParameters.C1B;
        double[][] poses = {
            // xRot, skinYRot, skinZRot, armorYRot, armorZRot, zOffset
            {0.0, 0.0, 0.0, 0.005, 0.005, 0.0},          // standing
            {0.5, 0.0, 0.0, 0.005, 0.005, 0.0},          // walk
            {1.4, 0.0, 0.0, 0.005, 0.005, 0.0},          // sprint max
            {0.0, 0.0, 0.0, 0.005, 0.005, 4.0},          // sneak idle
            {0.6, 0.0, 0.0, 0.005, 0.005, 4.0},          // sneak walk
            {0.3, 0.0, 0.0, 0.005, 0.005, 0.0},          // swim
            {-1.4137167, Math.PI / 10.0, 0.07853982, Math.PI / 10.0, 0.07853982, 0.0} // riding
        };

        for (double[] pose : poses) {
            double leggingsClearance = minClearanceInsideVanillaArmor(
                p.rightPants(), 0.25, p.pantsGrowZ(), 0.4, pose[0], pose[1], pose[2], pose[3], pose[4], pose[5]
            );
            double bootsClearance = minClearanceInsideVanillaArmor(
                p.rightPants(), 0.25, p.pantsGrowZ(), 0.9, pose[0], pose[1], pose[2], pose[3], pose[4], pose[5]
            );
            assertTrue(leggingsClearance > 0.08, "Expected >0.08 leggings clearance, got " + leggingsClearance);
            assertTrue(bootsClearance > 0.58, "Expected >0.58 boots clearance, got " + bootsClearance);
        }
    }

    private static double minClearanceInsideVanillaArmor(
        final LegSeamParameters.BoxHorizontalSpec pantsSpec,
        final double pantsGrowY,
        final double pantsGrowZ,
        final double armorGrow,
        final double xRot,
        final double skinYRot,
        final double skinZRot,
        final double armorYRot,
        final double armorZRot,
        final double zOffset
    ) {
        Matrix3d rSkin = new Matrix3d().rotationZYX(skinZRot, skinYRot, xRot);
        Matrix3d rArmorInv = new Matrix3d().rotationZYX(armorZRot, armorYRot, xRot).transpose();
        Vector3d pivot = new Vector3d(-LegSeamParameters.VANILLA_LEG_PIVOT_X, 12.0, zOffset);

        double[] xs = {pantsSpec.bakedLocalMinX(), pantsSpec.bakedLocalMaxX()};
        double[] ys = {-pantsGrowY, 12.0 + pantsGrowY};
        double[] zs = {-2.0 - pantsGrowZ, 2.0 + pantsGrowZ};

        double aMinX = -2.0 - armorGrow, aMaxX = 2.0 + armorGrow;
        double aMinY = -armorGrow, aMaxY = 12.0 + armorGrow;
        double aMinZ = -2.0 - armorGrow, aMaxZ = 2.0 + armorGrow;

        double minClr = Double.POSITIVE_INFINITY;
        for (double u : xs) {
            for (double v : ys) {
                for (double w : zs) {
                    Vector3d world = new Vector3d(u, v, w).mul(rSkin).add(pivot);
                    Vector3d inArmor = world.sub(pivot).mul(rArmorInv);
                    minClr = Math.min(minClr, inArmor.x - aMinX);
                    minClr = Math.min(minClr, aMaxX - inArmor.x);
                    minClr = Math.min(minClr, inArmor.y - aMinY);
                    minClr = Math.min(minClr, aMaxY - inArmor.y);
                    minClr = Math.min(minClr, inArmor.z - aMinZ);
                    minClr = Math.min(minClr, aMaxZ - inArmor.z);
                }
            }
        }
        return minClr;
    }
}
