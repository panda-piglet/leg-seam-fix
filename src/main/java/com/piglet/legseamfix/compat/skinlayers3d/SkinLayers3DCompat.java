package com.piglet.legseamfix.compat.skinlayers3d;

import com.piglet.legseamfix.core.LegSeamParameters;
import dev.tr7zw.skinlayers.SkinLayersModBase;
import dev.tr7zw.skinlayers.accessor.ModelPartInjector;
import dev.tr7zw.skinlayers.api.Mesh;
import dev.tr7zw.skinlayers.api.OffsetProvider;
import dev.tr7zw.skinlayers.versionless.config.Config;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.model.geom.ModelPart;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runtime adapter bridging Leg Seam Fix's unified geometry parameters to Skin Layers 3D's
 * per-frame injected 3D overlay {@link OffsetProvider}s.
 *
 * <p>Loaded strictly when {@link SkinLayers3DMixinPlugin} enables the optional compatibility
 * mixin. Never touches cached 3D mesh vertices, global {@code MeshTransformerProvider},
 * armor models, or custom third-party {@link OffsetProvider} implementations.
 */
public final class SkinLayers3DCompat {
    private static final Logger LOGGER = LoggerFactory.getLogger(LegSeamParameters.MOD_ID);
    private static final AtomicBoolean DISABLED_AFTER_ERROR = new AtomicBoolean(false);

    private SkinLayers3DCompat() {
    }

    public static void applyToModelParts(
        final ModelPart jacket,
        final ModelPart rightPants,
        final ModelPart leftPants
    ) {
        if (DISABLED_AFTER_ERROR.get()) {
            return;
        }
        try {
            Config config = SkinLayersModBase.config;
            if (config == null) {
                return;
            }
            applyToInjectors(
                (ModelPartInjector) (Object) jacket,
                (ModelPartInjector) (Object) rightPants,
                (ModelPartInjector) (Object) leftPants,
                LegSeamParameters.active(),
                config.baseVoxelSize,
                config.bodyVoxelWidthSize
            );
        } catch (LinkageError | RuntimeException ex) {
            if (DISABLED_AFTER_ERROR.compareAndSet(false, true)) {
                LOGGER.warn(
                    "[LegSeamFix] Disabled Skin Layers 3D compatibility module due to runtime incompatibility ({}). "
                        + "Core 2D fix remains active, but 3D visual compatibility is not guaranteed.",
                    ex.toString()
                );
            }
        }
    }

    /**
     * Package-private entry point operating directly on {@link ModelPartInjector} instances
     * so unit tests can exercise live wrapper idempotency, multi-player isolation, LOD fallback,
     * and config changes without requiring full client rendering bootstrap.
     */
    static boolean applyToInjectors(
        final ModelPartInjector jacketInj,
        final ModelPartInjector rightPantsInj,
        final ModelPartInjector leftPantsInj,
        final LegSeamParameters params,
        final float baseVoxelSize,
        final float bodyVoxelWidthSize
    ) {
        if (!SkinLayers3DGeometry.isValidVoxelConfig(baseVoxelSize, bodyVoxelWidthSize)) {
            return false;
        }

        final Mesh jacketMesh = jacketInj.getInjectedMesh();
        final Mesh rightMesh = rightPantsInj.getInjectedMesh();
        final Mesh leftMesh = leftPantsInj.getInjectedMesh();

        final OffsetProvider jacketCurrent = jacketInj.getOffsetProvider();
        final OffsetProvider rightCurrent = rightPantsInj.getOffsetProvider();
        final OffsetProvider leftCurrent = leftPantsInj.getOffsetProvider();

        final boolean jacket3D = jacketMesh != null && jacketCurrent != null;
        final boolean rightPants3D = rightMesh != null && rightCurrent != null;
        final boolean leftPants3D = leftMesh != null && leftCurrent != null;

        if (!jacket3D && !rightPants3D && !leftPants3D) {
            return false;
        }

        final SkinLayers3DGeometry.CompatPlan plan = SkinLayers3DGeometry.computePlan(
            params,
            baseVoxelSize,
            bodyVoxelWidthSize,
            jacket3D,
            rightPants3D,
            leftPants3D
        );

        boolean wrappedAny = false;
        if (jacket3D) {
            wrappedAny |= applyPartTransform(jacketInj, jacketMesh, jacketCurrent, OffsetProvider.BODY, plan.jacketTransform());
        }
        if (rightPants3D) {
            wrappedAny |= applyPartTransform(rightPantsInj, rightMesh, rightCurrent, OffsetProvider.RIGHT_LEG, plan.rightPantsTransform());
        }
        if (leftPants3D) {
            wrappedAny |= applyPartTransform(leftPantsInj, leftMesh, leftCurrent, OffsetProvider.LEFT_LEG, plan.leftPantsTransform());
        }

        return wrappedAny;
    }

    private static boolean applyPartTransform(
        final ModelPartInjector injector,
        final Mesh mesh,
        final OffsetProvider current,
        final OffsetProvider expectedVanillaProvider,
        final SkinLayers3DGeometry.AffineTransform transform
    ) {
        final OffsetProvider base = OffsetProviderWrapper.unwrap(current);
        // Never overwrite a non-standard third-party OffsetProvider
        if (base != expectedVanillaProvider) {
            return false;
        }

        if (transform.isIdentity()) {
            // If previously wrapped in the same frame/state and no longer needed, cleanly restore delegate
            if (current instanceof OffsetProviderWrapper) {
                injector.setInjectedMesh(mesh, base);
            }
            return false;
        }

        if (current instanceof OffsetProviderWrapper existing && existing.transform().equals(transform)) {
            // Already wrapped with the exact same immutable transform — idempotent no-op
            return true;
        }

        injector.setInjectedMesh(mesh, new OffsetProviderWrapper(base, transform));
        return true;
    }
}
