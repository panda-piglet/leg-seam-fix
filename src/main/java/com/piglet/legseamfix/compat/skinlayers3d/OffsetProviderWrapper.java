package com.piglet.legseamfix.compat.skinlayers3d;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.tr7zw.skinlayers.api.Mesh;
import dev.tr7zw.skinlayers.api.OffsetProvider;
import java.util.Objects;

/**
 * Immutable, idempotent {@link OffsetProvider} wrapper that applies Leg Seam Fix's
 * PoseStack adjustment immediately before delegating to Skin Layers 3D's original
 * {@link OffsetProvider}.
 *
 * <p>Does not push/pop the {@link PoseStack} and does not mutate any cached mesh vertices.
 */
public final class OffsetProviderWrapper implements OffsetProvider {
    private final OffsetProvider delegate;
    private final SkinLayers3DGeometry.AffineTransform transform;

    public OffsetProviderWrapper(
        final OffsetProvider delegate,
        final SkinLayers3DGeometry.AffineTransform transform
    ) {
        this.delegate = unwrap(Objects.requireNonNull(delegate, "delegate"));
        this.transform = Objects.requireNonNull(transform, "transform");
    }

    @Override
    public void applyOffset(final PoseStack stack, final Mesh mesh) {
        this.transform.applyToPoseStack(stack);
        this.delegate.applyOffset(stack, mesh);
    }

    public OffsetProvider delegate() {
        return this.delegate;
    }

    public SkinLayers3DGeometry.AffineTransform transform() {
        return this.transform;
    }

    /**
     * Unwraps any existing {@link OffsetProviderWrapper} to guarantee at most single-level wrapping.
     */
    public static OffsetProvider unwrap(final OffsetProvider provider) {
        OffsetProvider current = provider;
        while (current instanceof OffsetProviderWrapper wrapped) {
            current = wrapped.delegate;
        }
        return current;
    }
}
