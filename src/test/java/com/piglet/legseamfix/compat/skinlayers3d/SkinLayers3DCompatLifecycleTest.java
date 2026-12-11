package com.piglet.legseamfix.compat.skinlayers3d;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.piglet.legseamfix.core.LegSeamParameters;
import dev.tr7zw.skinlayers.SkinLayersModBase;
import dev.tr7zw.skinlayers.accessor.ModelPartInjector;
import dev.tr7zw.skinlayers.api.Mesh;
import dev.tr7zw.skinlayers.api.OffsetProvider;
import dev.tr7zw.skinlayers.versionless.config.Config;
import java.io.InputStream;
import java.util.Optional;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Live Skin Layers 3D (1.12.0-mc26.4) compatibility tests executing against the real
 * {@link OffsetProvider}, {@link ModelPartInjector}, {@link Config}, and JAR bytecode ABI.
 *
 * <p>Executed by Gradle's {@code compatTest} task (isolated from the primary zero-dependency
 * {@code test} task).
 */
@Tag("skinlayers3d-compat")
class SkinLayers3DCompatLifecycleTest {
    private static final float TOL = 1.0E-4F;

    @BeforeEach
    void resetConfig() {
        SkinLayersModBase.config = new Config();
    }

    @Test
    void realSkinLayers3DJarPassesAbiProbeAndRejectsUnverifiedOrAlteredAbi() {
        ClassLoader cl = SkinLayers3DCompatLifecycleTest.class.getClassLoader();

        // State 2: verified 1.12.0 + real JAR bytecode
        SkinLayers3DMixinPlugin.GateDecision enabled = SkinLayers3DMixinPlugin.evaluate(Optional.of("1.12.0"), cl);
        assertEquals(SkinLayers3DMixinPlugin.GateState.ENABLED, enabled.state(), enabled.detail());
        assertTrue(enabled.enabled());

        // State 3a: unverified version
        SkinLayers3DMixinPlugin.GateDecision unverified = SkinLayers3DMixinPlugin.evaluate(Optional.of("1.12.1"), cl);
        assertEquals(SkinLayers3DMixinPlugin.GateState.DISABLED_UNVERIFIED_VERSION, unverified.state());
        assertFalse(unverified.enabled());

        // State 3b: simulated ABI break (hiding ModelPartInjector class resource)
        ClassLoader brokenAbiLoader = new ClassLoader(cl) {
            @Override
            public InputStream getResourceAsStream(final String name) {
                if ("dev/tr7zw/skinlayers/accessor/ModelPartInjector.class".equals(name)) {
                    return null;
                }
                return super.getResourceAsStream(name);
            }
        };
        SkinLayers3DMixinPlugin.GateDecision broken = SkinLayers3DMixinPlugin.evaluate(Optional.of("1.12.0"), brokenAbiLoader);
        assertEquals(SkinLayers3DMixinPlugin.GateState.DISABLED_ABI_MISMATCH, broken.state());
        assertFalse(broken.enabled());
    }

    @Test
    void realOffsetProviderWrapperAppliesExactWorldBoundsAndPreservesPoseStackBalance() {
        FakeInjector jacket = new FakeInjector();
        FakeInjector rightPants = new FakeInjector();
        FakeInjector leftPants = new FakeInjector();
        FakeMesh jacketMesh = new FakeMesh();
        FakeMesh rightMesh = new FakeMesh();
        FakeMesh leftMesh = new FakeMesh();

        jacket.setInjectedMesh(jacketMesh, OffsetProvider.BODY);
        rightPants.setInjectedMesh(rightMesh, OffsetProvider.RIGHT_LEG);
        leftPants.setInjectedMesh(leftMesh, OffsetProvider.LEFT_LEG);

        boolean applied = SkinLayers3DCompat.applyToInjectors(
            jacket, rightPants, leftPants, LegSeamParameters.C1B, 1.15F, 1.05F
        );
        assertTrue(applied);

        // Default 3D/3D keeps jacket provider unwrapped and wraps both pants once
        assertSame(OffsetProvider.BODY, jacket.getOffsetProvider());
        assertInstanceOf(OffsetProviderWrapper.class, rightPants.getOffsetProvider());
        assertInstanceOf(OffsetProviderWrapper.class, leftPants.getOffsetProvider());
        assertSame(OffsetProvider.RIGHT_LEG, ((OffsetProviderWrapper) rightPants.getOffsetProvider()).delegate());
        assertSame(OffsetProvider.LEFT_LEG, ((OffsetProviderWrapper) leftPants.getOffsetProvider()).delegate());

        // Execute real OffsetProvider.applyOffset on real MC PoseStack and verify exact world bounds & pose balance
        float[] jWorld = renderWithProvider(0.0F, 0.0F, 4.0F, 12.0F, 2.0F, jacket.getOffsetProvider(), jacketMesh);
        float[] rWorld = renderWithProvider(-1.9F, 12.0F, 2.0F, 12.0F, 2.0F, rightPants.getOffsetProvider(), rightMesh);
        float[] lWorld = renderWithProvider(1.9F, 12.0F, 2.0F, 12.0F, 2.0F, leftPants.getOffsetProvider(), leftMesh);

        assertEquals(-4.2000F, jWorld[0], TOL);
        assertEquals(4.2000F, jWorld[1], TOL);
        assertEquals(2.3000F, jWorld[5], TOL);

        assertEquals(-4.1980F, rWorld[0], TOL);
        assertEquals(-0.0005F, rWorld[1], TOL);
        assertEquals(11.7930F, rWorld[2], TOL);
        assertEquals(24.2130F, rWorld[3], TOL);
        assertEquals(2.2980F, rWorld[5], TOL);

        assertEquals(0.0005F, lWorld[0], TOL);
        assertEquals(4.1980F, lWorld[1], TOL);
        assertEquals(2.2980F, lWorld[5], TOL);
    }

    @Test
    void wrapperIsStrictlyIdempotentWithZeroCumulativeDriftAcrossManyFrames() {
        FakeInjector jacket = new FakeInjector();
        FakeInjector rightPants = new FakeInjector();
        FakeInjector leftPants = new FakeInjector();
        FakeMesh mesh = new FakeMesh();

        jacket.setInjectedMesh(mesh, OffsetProvider.BODY);
        rightPants.setInjectedMesh(mesh, OffsetProvider.RIGHT_LEG);
        leftPants.setInjectedMesh(mesh, OffsetProvider.LEFT_LEG);

        // First call
        SkinLayers3DCompat.applyToInjectors(jacket, rightPants, leftPants, LegSeamParameters.C1B, 1.15F, 1.05F);
        OffsetProvider firstRight = rightPants.getOffsetProvider();
        Matrix4f firstMatrix = capturePoseMatrix(firstRight, mesh);

        // 50 repeated calls WITHOUT Skin Layers 3D resetting providers (worst-case double-invocation stress test)
        for (int i = 0; i < 50; i++) {
            SkinLayers3DCompat.applyToInjectors(jacket, rightPants, leftPants, LegSeamParameters.C1B, 1.15F, 1.05F);
            assertSame(firstRight, rightPants.getOffsetProvider(), "Wrapper must not re-wrap or nest on frame " + i);
            assertSame(OffsetProvider.RIGHT_LEG, OffsetProviderWrapper.unwrap(rightPants.getOffsetProvider()));
        }

        // 50 repeated frames WITH Skin Layers 3D resetting providers every frame (normal render loop)
        for (int i = 0; i < 50; i++) {
            rightPants.setInjectedMesh(mesh, OffsetProvider.RIGHT_LEG);
            leftPants.setInjectedMesh(mesh, OffsetProvider.LEFT_LEG);
            SkinLayers3DCompat.applyToInjectors(jacket, rightPants, leftPants, LegSeamParameters.C1B, 1.15F, 1.05F);
            Matrix4f currentMatrix = capturePoseMatrix(rightPants.getOffsetProvider(), mesh);
            assertTrue(firstMatrix.equals(currentMatrix, 1.0E-6F), "Cumulative drift detected on frame " + i);
        }
    }

    @Test
    void multiPlayerIsolationLodTransitionsAndConfigReloadLeaveNoStaleState() {
        // Shared ModelPartInjector set simulating single PlayerModel reused across players/frames
        FakeInjector jacket = new FakeInjector();
        FakeInjector rightPants = new FakeInjector();
        FakeInjector leftPants = new FakeInjector();
        FakeMesh skinA = new FakeMesh();
        FakeMesh skinB = new FakeMesh();

        // 1. Player A (close, 3D Jacket + 3D Pants, default 1.15/1.05)
        jacket.setInjectedMesh(skinA, OffsetProvider.BODY);
        rightPants.setInjectedMesh(skinA, OffsetProvider.RIGHT_LEG);
        leftPants.setInjectedMesh(skinA, OffsetProvider.LEFT_LEG);
        SkinLayers3DCompat.applyToInjectors(jacket, rightPants, leftPants, LegSeamParameters.C1B, 1.15F, 1.05F);
        assertInstanceOf(OffsetProviderWrapper.class, rightPants.getOffsetProvider());

        // 2. Player B (beyond LOD distance > 14 blocks -> Skin Layers 3D clears all injected meshes)
        jacket.setInjectedMesh(null, null);
        rightPants.setInjectedMesh(null, null);
        leftPants.setInjectedMesh(null, null);
        assertFalse(SkinLayers3DCompat.applyToInjectors(jacket, rightPants, leftPants, LegSeamParameters.C1B, 1.15F, 1.05F));
        assertNull(jacket.getOffsetProvider());
        assertNull(rightPants.getOffsetProvider());
        assertNull(leftPants.getOffsetProvider());

        // 3. Player C (3D Jacket + 2D Pants at critical s=1.124 -> jacket wrapped!)
        SkinLayersModBase.config.baseVoxelSize = 1.124F;
        jacket.setInjectedMesh(skinB, OffsetProvider.BODY);
        rightPants.setInjectedMesh(null, null);
        leftPants.setInjectedMesh(null, null);
        assertTrue(SkinLayers3DCompat.applyToInjectors(jacket, rightPants, leftPants, LegSeamParameters.C1B, 1.124F, 1.05F));
        assertInstanceOf(OffsetProviderWrapper.class, jacket.getOffsetProvider());
        float[] jCrit = renderWithProvider(0.0F, 0.0F, 4.0F, 12.0F, 2.0F, jacket.getOffsetProvider(), skinB);
        assertEquals(2.2500F, jCrit[5], TOL);

        // 4. Config slider changed live back to s=1.15 WITHOUT resetting jacket -> cleanly unwraps to raw BODY!
        SkinLayersModBase.config.baseVoxelSize = 1.15F;
        assertFalse(SkinLayers3DCompat.applyToInjectors(jacket, rightPants, leftPants, LegSeamParameters.C1B, 1.15F, 1.05F));
        assertSame(OffsetProvider.BODY, jacket.getOffsetProvider());

        // 5. Third-party custom OffsetProvider must NEVER be overwritten
        OffsetProvider thirdPartyProvider = (stack, mesh) -> stack.translate(0.1F, 0.0F, 0.0F);
        rightPants.setInjectedMesh(skinB, thirdPartyProvider);
        leftPants.setInjectedMesh(skinB, OffsetProvider.LEFT_LEG);
        SkinLayers3DCompat.applyToInjectors(jacket, rightPants, leftPants, LegSeamParameters.C1B, 1.15F, 1.05F);
        assertSame(thirdPartyProvider, rightPants.getOffsetProvider(), "Custom third-party OffsetProvider must remain untouched");
        assertInstanceOf(OffsetProviderWrapper.class, leftPants.getOffsetProvider());
    }

    private static Matrix4f capturePoseMatrix(final OffsetProvider provider, final FakeMesh mesh) {
        PoseStack stack = new PoseStack();
        stack.pushPose();
        provider.applyOffset(stack, mesh);
        Matrix4f copy = new Matrix4f(stack.last().pose());
        stack.popPose();
        assertTrue(stack.isEmpty(), "OffsetProviderWrapper must preserve PoseStack push/pop balance");
        return copy;
    }

    private static float[] renderWithProvider(
        final float pivotXMu,
        final float pivotYMu,
        final float halfXMu,
        final float heightMu,
        final float halfZMu,
        final OffsetProvider provider,
        final FakeMesh mesh
    ) {
        PoseStack stack = new PoseStack();
        stack.pushPose();
        stack.translate(pivotXMu / 16.0F, pivotYMu / 16.0F, 0.0F);
        provider.applyOffset(stack, mesh);
        stack.translate(mesh.x / 16.0F, mesh.y / 16.0F, mesh.z / 16.0F);

        float minX = Float.POSITIVE_INFINITY, maxX = Float.NEGATIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
        for (float x : new float[]{-halfXMu, halfXMu}) {
            for (float y : new float[]{0.0F, heightMu}) {
                for (float z : new float[]{-halfZMu, halfZMu}) {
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
        assertTrue(stack.isEmpty(), "PoseStack must remain balanced");
        return new float[]{minX, maxX, minY, maxY, minZ, maxZ};
    }

    private static final class FakeInjector implements ModelPartInjector {
        private Mesh mesh;
        private OffsetProvider provider;

        @Override
        public void setInjectedMesh(final Mesh mesh, final OffsetProvider offsetProvider) {
            this.mesh = mesh;
            this.provider = offsetProvider;
        }

        @Override
        public boolean isVisible() {
            return true;
        }

        @Override
        public Mesh getInjectedMesh() {
            return this.mesh;
        }

        @Override
        public OffsetProvider getOffsetProvider() {
            return this.provider;
        }

        @Override
        public void prepareTranslateAndRotate(final PoseStack poseStack) {
        }
    }

    private static final class FakeMesh implements Mesh {
        float x;
        float y;
        float z;

        @Override
        public void setVisible(final boolean visible) {
        }

        @Override
        public boolean isVisible() {
            return true;
        }

        @Override
        public void setPosition(final float x, final float y, final float z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public void setRotation(final float x, final float y, final float z) {
        }

        @Override
        public void copyFrom(final ModelPart modelPart) {
        }

        @Override
        public void loadPose(final PartPose partPose) {
        }

        @Override
        public void render(final PoseStack poseStack, final VertexConsumer vertexConsumer, final int light, final int overlay) {
        }

        @Override
        public void render(final ModelPart vanillaModel, final PoseStack poseStack, final VertexConsumer vertexConsumer, final int light, final int overlay, final float red, final float green, final float blue, final float alpha) {
        }

        @Override
        public void render(final ModelPart vanillaModel, final PoseStack poseStack, final VertexConsumer vertexConsumer, final int light, final int overlay, final int color) {
        }

        @Override
        public void reset() {
            this.x = 0.0F;
            this.y = 0.0F;
            this.z = 0.0F;
        }
    }
}
