package com.piglet.legseamfix.core;

import com.piglet.legseamfix.internal.LegSeamFixMarker;
import com.piglet.legseamfix.mixin.CubeDeformationAccessor;
import com.piglet.legseamfix.mixin.CubeDefinitionAccessor;
import com.piglet.legseamfix.mixin.PartDefinitionAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import org.joml.Vector3fc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Applies the C1b + W1 player leg geometry fix non-invasively to player {@link MeshDefinition}s
 * and clears vanilla standing leg micro-rotations on marked skin {@code PlayerModel} instances.
 */
public final class LegSeamGeometry {
    private static final Logger LOGGER = LoggerFactory.getLogger(LegSeamParameters.MOD_ID);
    private static final float FLOAT_TOLERANCE = 1.0E-6F;
    private static final AtomicBoolean LOGGED_INITIALIZATION = new AtomicBoolean(false);

    private LegSeamGeometry() {
    }

    public static boolean applyToPlayerMesh(final MeshDefinition mesh, final boolean slim) {
        return applyToPlayerMesh(mesh, slim, LegSeamParameters.active());
    }

    public static boolean applyToPlayerMesh(
        final MeshDefinition mesh,
        final boolean slim,
        final LegSeamParameters params
    ) {
        PartDefinition root = mesh.getRoot();
        PartDefinition rightLeg = root.getChild("right_leg");
        PartDefinition leftLeg = root.getChild("left_leg");
        if (rightLeg == null || leftLeg == null) {
            logSkip(slim, "missing right_leg or left_leg part");
            return false;
        }

        PartDefinition rightPants = rightLeg.getChild("right_pants");
        PartDefinition leftPants = leftLeg.getChild("left_pants");
        if (rightPants == null || leftPants == null) {
            logSkip(slim, "missing right_pants or left_pants child part");
            return false;
        }

        if (!isVanillaLegPose(((PartDefinitionAccessor) rightLeg).legSeamFix$getPartPose(), true)
            || !isVanillaLegPose(((PartDefinitionAccessor) leftLeg).legSeamFix$getPartPose(), false)
            || !isVanillaZeroPose(((PartDefinitionAccessor) rightPants).legSeamFix$getPartPose())
            || !isVanillaZeroPose(((PartDefinitionAccessor) leftPants).legSeamFix$getPartPose())) {
            logSkip(slim, "non-vanilla leg or pants PartPose detected (leaving third-party modification intact)");
            return false;
        }

        TransformResult newRightLeg = transformMatchingVanillaCube(rightLeg, 0.0F, params.rightBase(), 0.0F);
        TransformResult newLeftLeg = transformMatchingVanillaCube(leftLeg, 0.0F, params.leftBase(), 0.0F);
        TransformResult newRightPants = transformMatchingVanillaCube(
            rightPants, LegSeamParameters.VANILLA_PANTS_GROW, params.rightPants(), params.pantsGrowZ()
        );
        TransformResult newLeftPants = transformMatchingVanillaCube(
            leftPants, LegSeamParameters.VANILLA_PANTS_GROW, params.leftPants(), params.pantsGrowZ()
        );

        if (!newRightLeg.matched() || !newLeftLeg.matched() || !newRightPants.matched() || !newLeftPants.matched()) {
            logSkip(slim, "one or more vanilla 4x12x4 leg/pants cubes were already altered by another mod");
            return false;
        }

        // Update leg parts first (preserving their children), then update pants children on the updated leg parts.
        PartDefinition installedRightLeg = root.addOrReplaceChild("right_leg", newRightLeg.part());
        installedRightLeg.addOrReplaceChild("right_pants", newRightPants.part());

        PartDefinition installedLeftLeg = root.addOrReplaceChild("left_leg", newLeftLeg.part());
        installedLeftLeg.addOrReplaceChild("left_pants", newLeftPants.part());

        ((LegSeamFixMarker) root).legSeamFix$markFixed();

        if (LOGGED_INITIALIZATION.compareAndSet(false, true)) {
            LOGGER.info("[LegSeamFix] Initialized player leg seam geometry fix (WIDE/SLIM).");
        }
        return true;
    }

    /**
     * Clears only the exact vanilla {@code ±0.005F} standing leg yaw/roll written by
     * {@code HumanoidModel.setupAnim}, preserving riding poses and non-vanilla animation angles.
     */
    public static void clearVanillaStandingLegRotation(final ModelPart rightLeg, final ModelPart leftLeg) {
        final float duck = LegSeamParameters.VANILLA_DUCK_WALK_ROTATION;
        if (rightLeg.yRot == duck) {
            rightLeg.yRot = 0.0F;
        }
        if (leftLeg.yRot == -duck) {
            leftLeg.yRot = 0.0F;
        }
        if (rightLeg.zRot == duck) {
            rightLeg.zRot = 0.0F;
        }
        if (leftLeg.zRot == -duck) {
            leftLeg.zRot = 0.0F;
        }
    }

    private static TransformResult transformMatchingVanillaCube(
        final PartDefinition part,
        final float expectedGrow,
        final LegSeamParameters.BoxHorizontalSpec spec,
        final float targetGrowZ
    ) {
        PartDefinitionAccessor access = (PartDefinitionAccessor) part;
        List<CubeDefinition> existingCubes = access.legSeamFix$getCubes();
        List<CubeDefinition> rebuiltCubes = new ArrayList<>(existingCubes.size());
        boolean matched = false;
        for (CubeDefinition cube : existingCubes) {
            if (!matched && matchesVanillaLegCube(cube, expectedGrow)) {
                matched = true;
                rebuiltCubes.add(rebuildCubeWithSpec(cube, spec, targetGrowZ));
            } else {
                rebuiltCubes.add(cube);
            }
        }
        PartDefinition transformed = PartDefinitionAccessor.legSeamFix$create(rebuiltCubes, access.legSeamFix$getPartPose());
        return new TransformResult(transformed, matched);
    }

    private static boolean matchesVanillaLegCube(final CubeDefinition cube, final float expectedGrow) {
        CubeDefinitionAccessor access = (CubeDefinitionAccessor) (Object) cube;
        Vector3fc origin = access.legSeamFix$getOrigin();
        Vector3fc dim = access.legSeamFix$getDimensions();
        CubeDeformationAccessor grow = (CubeDeformationAccessor) access.legSeamFix$getGrow();

        return !access.legSeamFix$isMirror()
            && approx(origin.x(), LegSeamParameters.VANILLA_BOX_MIN_X)
            && approx(origin.y(), LegSeamParameters.VANILLA_BOX_MIN_Y)
            && approx(origin.z(), LegSeamParameters.VANILLA_BOX_MIN_Z)
            && approx(dim.x(), LegSeamParameters.VANILLA_BOX_WIDTH)
            && approx(dim.y(), LegSeamParameters.VANILLA_BOX_HEIGHT)
            && approx(dim.z(), LegSeamParameters.VANILLA_BOX_DEPTH)
            && approx(grow.legSeamFix$getGrowX(), expectedGrow)
            && approx(grow.legSeamFix$getGrowY(), expectedGrow)
            && approx(grow.legSeamFix$getGrowZ(), expectedGrow);
    }

    private static CubeDefinition rebuildCubeWithSpec(
        final CubeDefinition original,
        final LegSeamParameters.BoxHorizontalSpec spec,
        final float targetGrowZ
    ) {
        CubeDefinitionAccessor access = (CubeDefinitionAccessor) (Object) original;
        Vector3fc origin = access.legSeamFix$getOrigin();
        Vector3fc dim = access.legSeamFix$getDimensions();
        CubeDeformationAccessor oldGrow = (CubeDeformationAccessor) access.legSeamFix$getGrow();

        CubeDeformation newGrow = new CubeDeformation(
            spec.growX(),
            oldGrow.legSeamFix$getGrowY(),
            targetGrowZ
        );

        return new CubeDefinition(
            access.legSeamFix$getComment(),
            access.legSeamFix$getTexCoord().u(),
            access.legSeamFix$getTexCoord().v(),
            spec.minX(),
            origin.y(),
            origin.z(),
            dim.x(),
            dim.y(),
            dim.z(),
            newGrow,
            access.legSeamFix$isMirror(),
            access.legSeamFix$getTexScale().u(),
            access.legSeamFix$getTexScale().v(),
            access.legSeamFix$getVisibleFaces()
        );
    }

    private static boolean isVanillaLegPose(final PartPose pose, final boolean rightLeg) {
        float expectedX = rightLeg ? -LegSeamParameters.VANILLA_LEG_PIVOT_X : LegSeamParameters.VANILLA_LEG_PIVOT_X;
        return approx(pose.x(), expectedX)
            && approx(pose.y(), LegSeamParameters.VANILLA_LEG_PIVOT_Y)
            && approx(pose.z(), LegSeamParameters.VANILLA_LEG_PIVOT_Z)
            && approx(pose.xRot(), 0.0F)
            && approx(pose.yRot(), 0.0F)
            && approx(pose.zRot(), 0.0F)
            && approx(pose.xScale(), 1.0F)
            && approx(pose.yScale(), 1.0F)
            && approx(pose.zScale(), 1.0F);
    }

    private static boolean isVanillaZeroPose(final PartPose pose) {
        return approx(pose.x(), 0.0F)
            && approx(pose.y(), 0.0F)
            && approx(pose.z(), 0.0F)
            && approx(pose.xRot(), 0.0F)
            && approx(pose.yRot(), 0.0F)
            && approx(pose.zRot(), 0.0F)
            && approx(pose.xScale(), 1.0F)
            && approx(pose.yScale(), 1.0F)
            && approx(pose.zScale(), 1.0F);
    }

    private static boolean approx(final float a, final float b) {
        return Math.abs(a - b) <= FLOAT_TOLERANCE;
    }

    private static void logSkip(final boolean slim, final String reason) {
        LOGGER.warn("[LegSeamFix] Skipped {} player layer transform: {}", slim ? "SLIM" : "WIDE", reason);
    }

    private record TransformResult(PartDefinition part, boolean matched) {
    }
}
