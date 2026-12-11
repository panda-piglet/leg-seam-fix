package com.piglet.legseamfix;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.piglet.legseamfix.core.LegSeamGeometry;
import com.piglet.legseamfix.core.LegSeamParameters;
import com.piglet.legseamfix.internal.LegSeamFixMarker;
import net.fabricmc.loader.api.FabricLoader;
import java.util.Map;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.player.PlayerCapeModel;
import net.minecraft.client.model.player.PlayerEarsModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Unit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Live Fabric Loader + Mixin integration tests running against Minecraft 26.4 model classes.
 */
class LegSeamFixMixinIntegrationTest {
    private static final float TOL = 1.0E-5F;
    private static Map<ModelLayerLocation, LayerDefinition> roots;
    private static EntityModelSet modelSet;

    @BeforeAll
    static void setUp() {
        roots = LayerDefinitions.createRoots();
        modelSet = new EntityModelSet(roots);
    }

    @Test
    void wideAndSlimPlayerLayersReceiveExactC1bPlusW1GeometryAndIdenticalVanillaUVs() {
        LegSeamParameters profile = LegSeamParameters.active();

        ModelPart wideRoot = modelSet.bakeLayer(ModelLayers.PLAYER);
        ModelPart slimRoot = modelSet.bakeLayer(ModelLayers.PLAYER_SLIM);
        assertTrue(((LegSeamFixMarker) (Object) wideRoot).legSeamFix$isFixed(), "WIDE root must be marked fixed");
        assertTrue(((LegSeamFixMarker) (Object) slimRoot).legSeamFix$isFixed(), "SLIM root must be marked fixed");

        // Compare against unpatched PlayerModel.createMesh (LayerDefinitionsMixin only hooks createRoots)
        ModelPart vanillaWide = LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, false), 64, 64).bakeRoot();
        ModelPart vanillaSlim = LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, true), 64, 64).bakeRoot();
        assertFalse(((LegSeamFixMarker) (Object) vanillaWide).legSeamFix$isFixed(), "Direct PlayerModel.createMesh must remain unmarked");

        verifyPlayerRoot(wideRoot, vanillaWide, profile);
        verifyPlayerRoot(slimRoot, vanillaSlim, profile);

        // WIDE and SLIM leg vertices must be identical
        assertSameLegGeometry(wideRoot.getChild("right_leg"), slimRoot.getChild("right_leg"));
        assertSameLegGeometry(wideRoot.getChild("left_leg"), slimRoot.getChild("left_leg"));
        assertSameLegGeometry(wideRoot.getChild("right_leg").getChild("right_pants"), slimRoot.getChild("right_leg").getChild("right_pants"));
        assertSameLegGeometry(wideRoot.getChild("left_leg").getChild("left_pants"), slimRoot.getChild("left_leg").getChild("left_pants"));
    }

    @Test
    void jacketAndPantsFrontBackFacesAreStrictlySeparatedWhileJacketRemainsVanilla() {
        LegSeamParameters profile = LegSeamParameters.active();
        for (ModelLayerLocation loc : new ModelLayerLocation[]{ModelLayers.PLAYER, ModelLayers.PLAYER_SLIM}) {
            ModelPart root = modelSet.bakeLayer(loc);
            ModelPart body = root.getChild("body");
            ModelPart jacket = body.getChild("jacket");
            ModelPart rPants = root.getChild("right_leg").getChild("right_pants");
            ModelPart lPants = root.getChild("left_leg").getChild("left_pants");

            // Body and Jacket must remain 100% vanilla
            assertLocalBounds(body, -4.0F, 4.0F, 0.0F, 12.0F, -2.0F, 2.0F);
            assertLocalBounds(jacket, -4.25F, 4.25F, -0.25F, 12.25F, -2.25F, 2.25F);

            // Pants Z must sit strictly inside Jacket Z = ±2.25 by waistDepthEpsilon (W1)
            float expectedPantsHalfZ = 2.0F + profile.pantsGrowZ();
            float[] rBounds = localBounds(rPants);
            float[] lBounds = localBounds(lPants);
            assertEquals(-expectedPantsHalfZ, rBounds[4], TOL);
            assertEquals(expectedPantsHalfZ, rBounds[5], TOL);
            assertEquals(-expectedPantsHalfZ, lBounds[4], TOL);
            assertEquals(expectedPantsHalfZ, lBounds[5], TOL);

            // Verify non-coplanarity at waist front (-Z) and back (+Z)
            assertEquals(profile.waistDepthEpsilon(), rBounds[4] - (-2.25F), TOL);
            assertEquals(profile.waistDepthEpsilon(), 2.25F - rBounds[5], TOL);
            assertEquals(profile.waistDepthEpsilon(), lBounds[4] - (-2.25F), TOL);
            assertEquals(profile.waistDepthEpsilon(), 2.25F - lBounds[5], TOL);
        }
    }

    @Test
    void playerSkinModelClearsStandingRotationWhilePreservingRidingAndCustomAnimations() {
        for (boolean slim : new boolean[]{false, true}) {
            ModelLayerLocation layer = slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER;
            PlayerModel model = new PlayerModel(modelSet.bakeLayer(layer), slim);
            assertTrue(((LegSeamFixMarker) (Object) model).legSeamFix$isFixed(), "Skin PlayerModel must inherit fixed marker");

            // Standing pose
            AvatarRenderState standing = new AvatarRenderState();
            standing.speedValue = 1.0F;
            model.setupAnim(standing);
            assertEquals(0.0F, model.rightLeg.yRot, TOL);
            assertEquals(0.0F, model.leftLeg.yRot, TOL);
            assertEquals(0.0F, model.rightLeg.zRot, TOL);
            assertEquals(0.0F, model.leftLeg.zRot, TOL);

            // Walking + crouching pose
            AvatarRenderState walkSneak = new AvatarRenderState();
            walkSneak.speedValue = 1.0F;
            walkSneak.walkAnimationPos = 3.0F;
            walkSneak.walkAnimationSpeed = 0.8F;
            walkSneak.isCrouching = true;
            model.setupAnim(walkSneak);
            assertEquals(0.0F, model.rightLeg.yRot, TOL);
            assertEquals(0.0F, model.leftLeg.yRot, TOL);
            assertEquals(0.0F, model.rightLeg.zRot, TOL);
            assertEquals(0.0F, model.leftLeg.zRot, TOL);
            assertEquals(4.0F, model.rightLeg.z, TOL);
            assertEquals(4.0F, model.leftLeg.z, TOL);

            // Riding pose must keep exact vanilla passenger leg angles
            AvatarRenderState riding = new AvatarRenderState();
            riding.speedValue = 1.0F;
            riding.isPassenger = true;
            model.setupAnim(riding);
            assertEquals(-1.4137167F, model.rightLeg.xRot, TOL);
            assertEquals((float) (Math.PI / 10.0), model.rightLeg.yRot, TOL);
            assertEquals(0.07853982F, model.rightLeg.zRot, TOL);
            assertEquals(-1.4137167F, model.leftLeg.xRot, TOL);
            assertEquals((float) (-Math.PI / 10.0), model.leftLeg.yRot, TOL);
            assertEquals(-0.07853982F, model.leftLeg.zRot, TOL);

            // Custom animation angles must not be overwritten
            model.rightLeg.yRot = 0.25F;
            model.leftLeg.yRot = -0.35F;
            model.rightLeg.zRot = 0.15F;
            model.leftLeg.zRot = -0.15F;
            LegSeamGeometry.clearVanillaStandingLegRotation(model.rightLeg, model.leftLeg);
            assertEquals(0.25F, model.rightLeg.yRot, TOL);
            assertEquals(-0.35F, model.leftLeg.yRot, TOL);
            assertEquals(0.15F, model.rightLeg.zRot, TOL);
            assertEquals(-0.15F, model.leftLeg.zRot, TOL);
        }
    }

    @Test
    void playerSkinWidgetSimpleModelReceivesFixedGeometryWithZeroLegRotation() {
        Model.Simple widePreview = new Model.Simple(modelSet.bakeLayer(ModelLayers.PLAYER), RenderTypes::entityTranslucent);
        Model.Simple slimPreview = new Model.Simple(modelSet.bakeLayer(ModelLayers.PLAYER_SLIM), RenderTypes::entityTranslucent);

        widePreview.setupAnim(Unit.INSTANCE);
        slimPreview.setupAnim(Unit.INSTANCE);

        for (Model.Simple preview : new Model.Simple[]{widePreview, slimPreview}) {
            assertTrue(((LegSeamFixMarker) (Object) preview.root()).legSeamFix$isFixed());
            ModelPart rightLeg = preview.root().getChild("right_leg");
            ModelPart leftLeg = preview.root().getChild("left_leg");
            assertEquals(0.0F, rightLeg.yRot, TOL);
            assertEquals(0.0F, rightLeg.zRot, TOL);
            assertEquals(0.0F, leftLeg.yRot, TOL);
            assertEquals(0.0F, leftLeg.zRot, TOL);
        }
    }

    @Test
    void playerArmorModelsRemainUnmarkedAndRetainVanillaGeometryAndRotation() {
        AvatarRenderState standing = new AvatarRenderState();
        standing.speedValue = 1.0F;

        ModelLayerLocation[] armorLayers = {
            ModelLayers.PLAYER_ARMOR.head(),
            ModelLayers.PLAYER_ARMOR.chest(),
            ModelLayers.PLAYER_ARMOR.legs(),
            ModelLayers.PLAYER_ARMOR.feet(),
            ModelLayers.PLAYER_SLIM_ARMOR.legs(),
            ModelLayers.PLAYER_SLIM_ARMOR.feet()
        };

        for (ModelLayerLocation armorLayer : armorLayers) {
            ModelPart root = modelSet.bakeLayer(armorLayer);
            assertFalse(((LegSeamFixMarker) (Object) root).legSeamFix$isFixed(), "Armor root must NOT be marked: " + armorLayer);

            PlayerModel armorModel = new PlayerModel(root, armorLayer.equals(ModelLayers.PLAYER_SLIM_ARMOR.legs()) || armorLayer.equals(ModelLayers.PLAYER_SLIM_ARMOR.feet()));
            assertFalse(((LegSeamFixMarker) (Object) armorModel).legSeamFix$isFixed(), "Armor PlayerModel must NOT be marked: " + armorLayer);

            armorModel.setupAnim(standing);
            assertEquals(0.005F, armorModel.rightLeg.yRot, TOL);
            assertEquals(-0.005F, armorModel.leftLeg.yRot, TOL);
            assertEquals(0.005F, armorModel.rightLeg.zRot, TOL);
            assertEquals(-0.005F, armorModel.leftLeg.zRot, TOL);
        }

        // Verify leggings & boots exact vanilla world X bounds ([-4.3, +0.5] and [-4.8, +1.0])
        ModelPart leggingsRoot = modelSet.bakeLayer(ModelLayers.PLAYER_ARMOR.legs());
        assertWorldXBounds(leggingsRoot.getChild("right_leg"), -1.9F, -4.3F, 0.5F);
        assertWorldXBounds(leggingsRoot.getChild("left_leg"), 1.9F, -0.5F, 4.3F);

        ModelPart bootsRoot = modelSet.bakeLayer(ModelLayers.PLAYER_ARMOR.feet());
        assertWorldXBounds(bootsRoot.getChild("right_leg"), -1.9F, -4.8F, 1.0F);
        assertWorldXBounds(bootsRoot.getChild("left_leg"), 1.9F, -1.0F, 4.8F);
    }

    @Test
    void nonTargetEntitiesCapeAndEarsRemainCompletelyUntouched() {
        ModelLayerLocation[] nonTargets = {
            ModelLayers.PIGLIN,
            ModelLayers.PIGLIN_BRUTE,
            ModelLayers.ZOMBIE,
            ModelLayers.SKELETON,
            ModelLayers.ARMOR_STAND,
            ModelLayers.PLAYER_CAPE,
            ModelLayers.PLAYER_EARS
        };

        for (ModelLayerLocation loc : nonTargets) {
            ModelPart root = modelSet.bakeLayer(loc);
            assertFalse(((LegSeamFixMarker) (Object) root).legSeamFix$isFixed(), "Non-target layer must NOT be marked: " + loc);
        }

        // Piglin calls PlayerModel.createMesh directly — verify its legs & pants remain exact vanilla
        ModelPart piglin = modelSet.bakeLayer(ModelLayers.PIGLIN);
        assertWorldXBounds(piglin.getChild("right_leg"), -1.9F, -3.9F, 0.1F);
        assertWorldXBounds(piglin.getChild("left_leg"), 1.9F, -0.1F, 3.9F);
        assertLocalBounds(piglin.getChild("right_leg").getChild("right_pants"), -2.25F, 2.25F, -0.25F, 12.25F, -2.25F, 2.25F);
        assertLocalBounds(piglin.getChild("left_leg").getChild("left_pants"), -2.25F, 2.25F, -0.25F, 12.25F, -2.25F, 2.25F);

        PlayerCapeModel cape = new PlayerCapeModel(modelSet.bakeLayer(ModelLayers.PLAYER_CAPE));
        PlayerEarsModel ears = new PlayerEarsModel(modelSet.bakeLayer(ModelLayers.PLAYER_EARS));
        assertFalse(((LegSeamFixMarker) (Object) cape).legSeamFix$isFixed());
        assertFalse(((LegSeamFixMarker) (Object) ears).legSeamFix$isFixed());
    }

    @Test
    void nonInvasiveTransformPreservesThirdPartyChildPartsAndSkipsAlteredPivots() {
        MeshDefinition meshWithExtra = PlayerModel.createMesh(CubeDeformation.NONE, false);
        meshWithExtra.getRoot().getChild("right_leg").addOrReplaceChild(
            "custom_mod_accessory",
            CubeListBuilder.create().texOffs(0, 0).addBox(-1.0F, 2.0F, -1.0F, 2.0F, 2.0F, 2.0F),
            PartPose.offset(0.0F, 5.0F, 0.0F)
        );
        assertTrue(LegSeamGeometry.applyToPlayerMesh(meshWithExtra, false, LegSeamParameters.C1B));
        ModelPart bakedWithExtra = LayerDefinition.create(meshWithExtra, 64, 64).bakeRoot();
        assertTrue(bakedWithExtra.getChild("right_leg").hasChild("custom_mod_accessory"));
        assertTrue(((LegSeamFixMarker) (Object) bakedWithExtra).legSeamFix$isFixed());

        MeshDefinition alteredPivotMesh = PlayerModel.createMesh(CubeDeformation.NONE, false);
        alteredPivotMesh.getRoot().addOrReplaceChild(
            "left_leg",
            CubeListBuilder.create().texOffs(16, 48).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F),
            PartPose.offset(2.0F, 12.0F, 0.0F)
        );
        assertFalse(LegSeamGeometry.applyToPlayerMesh(alteredPivotMesh, false, LegSeamParameters.C1B));
        ModelPart bakedAltered = LayerDefinition.create(alteredPivotMesh, 64, 64).bakeRoot();
        assertFalse(((LegSeamFixMarker) (Object) bakedAltered).legSeamFix$isFixed());
        assertEquals(2.0F, bakedAltered.getChild("left_leg").x, TOL);
    }

    @Test
    void coreRunsCleanlyWithoutSkinLayers3DInstalledAndNeverLoadsThirdPartyClasses() {
        assertFalse(FabricLoader.getInstance().isModLoaded("skinlayers3d"), "Core test suite must run without skinlayers3d");
        // Skin Layers 3D classes must be absent from runtime classpath (State 1 authenticity check)
        org.junit.jupiter.api.Assertions.assertThrows(
            ClassNotFoundException.class,
            () -> Class.forName("dev.tr7zw.skinlayers.api.OffsetProvider", false, getClass().getClassLoader())
        );

        // PlayerModel construction and animation must succeed with zero linkage error
        PlayerModel wideModel = new PlayerModel(modelSet.bakeLayer(ModelLayers.PLAYER), false);
        AvatarRenderState standing = new AvatarRenderState();
        standing.speedValue = 1.0F;
        wideModel.setupAnim(standing);
        assertEquals(0.0F, wideModel.rightLeg.yRot, TOL);
        assertEquals(0.0F, wideModel.leftLeg.yRot, TOL);
    }

    private static void verifyPlayerRoot(final ModelPart fixedRoot, final ModelPart vanillaRoot, final LegSeamParameters profile) {
        ModelPart rLeg = fixedRoot.getChild("right_leg");
        ModelPart lLeg = fixedRoot.getChild("left_leg");
        ModelPart rPants = rLeg.getChild("right_pants");
        ModelPart lPants = lLeg.getChild("left_pants");

        // Pivots preserved at ±1.9, 12, 0 and 0, 0, 0
        assertEquals(-1.9F, rLeg.x, TOL);
        assertEquals(12.0F, rLeg.y, TOL);
        assertEquals(0.0F, rLeg.z, TOL);
        assertEquals(1.9F, lLeg.x, TOL);
        assertEquals(12.0F, lLeg.y, TOL);
        assertEquals(0.0F, lLeg.z, TOL);
        assertEquals(0.0F, rPants.x, TOL);
        assertEquals(0.0F, lPants.x, TOL);

        // Exact expected world X bounds
        assertWorldXBounds(rLeg, -1.9F, -3.9F, -profile.baseEpsilon());
        assertWorldXBounds(lLeg, 1.9F, profile.baseEpsilon(), 3.9F);
        assertWorldXBounds(rPants, -1.9F, -4.15F, -profile.pantsEpsilon());
        assertWorldXBounds(lPants, 1.9F, profile.pantsEpsilon(), 4.15F);

        // Exact vanilla UV + Y invariance on all 4 parts; exact vanilla Z on base legs, W1 Z on pants
        assertVanillaUVAndYWithExpectedZDelta(rLeg, vanillaRoot.getChild("right_leg"), 0.0F);
        assertVanillaUVAndYWithExpectedZDelta(lLeg, vanillaRoot.getChild("left_leg"), 0.0F);
        assertVanillaUVAndYWithExpectedZDelta(rPants, vanillaRoot.getChild("right_leg").getChild("right_pants"), profile.waistDepthEpsilon());
        assertVanillaUVAndYWithExpectedZDelta(lPants, vanillaRoot.getChild("left_leg").getChild("left_pants"), profile.waistDepthEpsilon());
    }

    private static float[] localBounds(final ModelPart part) {
        ModelPart.Cube cube = part.getRandomCube(net.minecraft.util.RandomSource.create(0));
        float minX = Float.POSITIVE_INFINITY, maxX = Float.NEGATIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
        for (ModelPart.Polygon poly : cube.polygons) {
            for (ModelPart.Vertex v : poly.vertices()) {
                minX = Math.min(minX, v.x()); maxX = Math.max(maxX, v.x());
                minY = Math.min(minY, v.y()); maxY = Math.max(maxY, v.y());
                minZ = Math.min(minZ, v.z()); maxZ = Math.max(maxZ, v.z());
            }
        }
        return new float[]{minX, maxX, minY, maxY, minZ, maxZ};
    }

    private static void assertLocalBounds(final ModelPart part, final float minX, final float maxX, final float minY, final float maxY, final float minZ, final float maxZ) {
        float[] b = localBounds(part);
        assertEquals(minX, b[0], TOL);
        assertEquals(maxX, b[1], TOL);
        assertEquals(minY, b[2], TOL);
        assertEquals(maxY, b[3], TOL);
        assertEquals(minZ, b[4], TOL);
        assertEquals(maxZ, b[5], TOL);
    }

    private static void assertWorldXBounds(final ModelPart part, final float pivotX, final float expectedMinX, final float expectedMaxX) {
        float[] b = localBounds(part);
        assertEquals(expectedMinX, pivotX + b[0], TOL, "world minX mismatch");
        assertEquals(expectedMaxX, pivotX + b[1], TOL, "world maxX mismatch");
    }

    private static void assertVanillaUVAndYWithExpectedZDelta(final ModelPart fixedPart, final ModelPart vanillaPart, final float zInset) {
        ModelPart.Cube fCube = fixedPart.getRandomCube(net.minecraft.util.RandomSource.create(0));
        ModelPart.Cube vCube = vanillaPart.getRandomCube(net.minecraft.util.RandomSource.create(0));
        assertEquals(vCube.polygons.length, fCube.polygons.length);
        for (int i = 0; i < vCube.polygons.length; i++) {
            ModelPart.Vertex[] fv = fCube.polygons[i].vertices();
            ModelPart.Vertex[] vv = vCube.polygons[i].vertices();
            assertEquals(vv.length, fv.length);
            for (int j = 0; j < vv.length; j++) {
                assertEquals(vv[j].u(), fv[j].u(), 0.0F, "UV u changed on face " + i + " vertex " + j);
                assertEquals(vv[j].v(), fv[j].v(), 0.0F, "UV v changed on face " + i + " vertex " + j);
                assertEquals(vv[j].y(), fv[j].y(), TOL, "Y vertex changed on face " + i + " vertex " + j);
                float expectedZ = vv[j].z() < 0.0F ? vv[j].z() + zInset : vv[j].z() - zInset;
                assertEquals(expectedZ, fv[j].z(), TOL, "Z vertex mismatch on face " + i + " vertex " + j);
            }
        }
    }

    private static void assertSameLegGeometry(final ModelPart a, final ModelPart b) {
        ModelPart.Cube ca = a.getRandomCube(net.minecraft.util.RandomSource.create(0));
        ModelPart.Cube cb = b.getRandomCube(net.minecraft.util.RandomSource.create(0));
        assertEquals(ca.polygons.length, cb.polygons.length);
        for (int i = 0; i < ca.polygons.length; i++) {
            ModelPart.Vertex[] va = ca.polygons[i].vertices();
            ModelPart.Vertex[] vb = cb.polygons[i].vertices();
            for (int j = 0; j < va.length; j++) {
                assertEquals(va[j].x(), vb[j].x(), TOL);
                assertEquals(va[j].y(), vb[j].y(), TOL);
                assertEquals(va[j].z(), vb[j].z(), TOL);
                assertEquals(va[j].u(), vb[j].u(), 0.0F);
                assertEquals(va[j].v(), vb[j].v(), 0.0F);
            }
        }
    }
}
