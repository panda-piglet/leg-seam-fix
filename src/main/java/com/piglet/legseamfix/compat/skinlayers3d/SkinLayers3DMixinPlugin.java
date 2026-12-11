package com.piglet.legseamfix.compat.skinlayers3d;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Conditional Mixin gate for optional Skin Layers 3D compatibility.
 *
 * <p>Implements three-state isolation without referencing any {@code dev.tr7zw.skinlayers.*}
 * class symbols directly (preventing premature class loading when Skin Layers 3D is absent):
 * <ol>
 *   <li>Not installed -> silently disabled, zero compat classes loaded.</li>
 *   <li>Verified version ({@value #VERIFIED_VERSION}) with matching bytecode ABI -> enabled.</li>
 *   <li>Unverified version or changed ABI -> disabled with a single clear warning, preventing crashes.</li>
 * </ol>
 */
public final class SkinLayers3DMixinPlugin implements IMixinConfigPlugin {
    public static final String SKINLAYERS3D_MOD_ID = "skinlayers3d";
    public static final String VERIFIED_VERSION = "1.12.0";

    private static final Logger LOGGER = LoggerFactory.getLogger("leg_seam_fix");

    private static final String OFFSET_PROVIDER_CLASS = "dev/tr7zw/skinlayers/api/OffsetProvider";
    private static final String MODEL_PART_INJECTOR_CLASS = "dev/tr7zw/skinlayers/accessor/ModelPartInjector";
    private static final String MOD_BASE_CLASS = "dev/tr7zw/skinlayers/versionless/ModBase";
    private static final String SKIN_LAYERS_MOD_BASE_CLASS = "dev/tr7zw/skinlayers/SkinLayersModBase";
    private static final String CONFIG_CLASS = "dev/tr7zw/skinlayers/versionless/config/Config";

    private static final AtomicBoolean LOGGED_DECISION = new AtomicBoolean(false);

    private boolean compatEnabled;

    @Override
    public void onLoad(final String mixinPackage) {
        Optional<String> detectedVersion = FabricLoader.getInstance()
            .getModContainer(SKINLAYERS3D_MOD_ID)
            .map(container -> container.getMetadata().getVersion().getFriendlyString());

        GateDecision decision = evaluate(detectedVersion, SkinLayers3DMixinPlugin.class.getClassLoader());
        this.compatEnabled = decision.enabled();

        if (LOGGED_DECISION.compareAndSet(false, true)) {
            switch (decision.state()) {
                case ABSENT -> {
                    // Silent no-op when Skin Layers 3D is not installed
                }
                case ENABLED -> LOGGER.info(
                    "[LegSeamFix] Enabled optional Skin Layers 3D compatibility module (detected version '{}').",
                    decision.detectedVersion()
                );
                case DISABLED_UNVERIFIED_VERSION -> LOGGER.warn(
                    "[LegSeamFix] Detected unverified Skin Layers 3D version '{}' (verified target: '{}'). "
                        + "Disabling Skin Layers 3D compatibility module to avoid crashes; visual compatibility on this version is not guaranteed.",
                    decision.detectedVersion(),
                    VERIFIED_VERSION
                );
                case DISABLED_ABI_MISMATCH -> LOGGER.warn(
                    "[LegSeamFix] Skin Layers 3D version '{}' failed bytecode ABI verification ({}). "
                        + "Disabling Skin Layers 3D compatibility module safely; visual compatibility is not guaranteed.",
                    decision.detectedVersion(),
                    decision.detail()
                );
            }
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(final String targetClassName, final String mixinClassName) {
        return this.compatEnabled;
    }

    @Override
    public void acceptTargets(final Set<String> myTargets, final Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(final String targetClassName, final ClassNode targetClass, final String mixinClassName, final IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(final String targetClassName, final ClassNode targetClass, final String mixinClassName, final IMixinInfo mixinInfo) {
    }

    /**
     * Evaluates whether Skin Layers 3D compatibility should activate, using pure bytecode
     * inspection (via {@link ClassReader}) so no third-party classes are initialized.
     */
    static GateDecision evaluate(final Optional<String> detectedVersion, final ClassLoader classLoader) {
        if (detectedVersion.isEmpty()) {
            return new GateDecision(GateState.ABSENT, false, null, "not installed");
        }

        String version = detectedVersion.get();
        if (!VERIFIED_VERSION.equals(version)) {
            return new GateDecision(
                GateState.DISABLED_UNVERIFIED_VERSION,
                false,
                version,
                "version mismatch (expected " + VERIFIED_VERSION + ")"
            );
        }

        Optional<String> abiError = probeRequiredAbi(classLoader);
        if (abiError.isPresent()) {
            return new GateDecision(GateState.DISABLED_ABI_MISMATCH, false, version, abiError.get());
        }

        return new GateDecision(GateState.ENABLED, true, version, "ok");
    }

    static Optional<String> probeRequiredAbi(final ClassLoader classLoader) {
        // 1. OffsetProvider
        Optional<ClassSummary> offsetProvider = readClass(classLoader, OFFSET_PROVIDER_CLASS);
        if (offsetProvider.isEmpty()) {
            return Optional.of("missing class " + OFFSET_PROVIDER_CLASS);
        }
        String offsetProviderDesc = "L" + OFFSET_PROVIDER_CLASS + ";";
        if (!offsetProvider.get().hasField("BODY", offsetProviderDesc)
            || !offsetProvider.get().hasField("LEFT_LEG", offsetProviderDesc)
            || !offsetProvider.get().hasField("RIGHT_LEG", offsetProviderDesc)
            || !offsetProvider.get().hasMethod("applyOffset", "(Lcom/mojang/blaze3d/vertex/PoseStack;Ldev/tr7zw/skinlayers/api/Mesh;)V")) {
            return Optional.of("incompatible members on " + OFFSET_PROVIDER_CLASS);
        }

        // 2. ModelPartInjector
        Optional<ClassSummary> injector = readClass(classLoader, MODEL_PART_INJECTOR_CLASS);
        if (injector.isEmpty()) {
            return Optional.of("missing class " + MODEL_PART_INJECTOR_CLASS);
        }
        if (!injector.get().hasMethod("getInjectedMesh", "()Ldev/tr7zw/skinlayers/api/Mesh;")
            || !injector.get().hasMethod("getOffsetProvider", "()Ldev/tr7zw/skinlayers/api/OffsetProvider;")
            || !injector.get().hasMethod("setInjectedMesh", "(Ldev/tr7zw/skinlayers/api/Mesh;Ldev/tr7zw/skinlayers/api/OffsetProvider;)V")) {
            return Optional.of("incompatible members on " + MODEL_PART_INJECTOR_CLASS);
        }

        // 3. ModBase + SkinLayersModBase
        Optional<ClassSummary> modBase = readClass(classLoader, MOD_BASE_CLASS);
        if (modBase.isEmpty()) {
            return Optional.of("missing class " + MOD_BASE_CLASS);
        }
        if (!modBase.get().hasField("config", "L" + CONFIG_CLASS + ";")) {
            return Optional.of("missing config field on " + MOD_BASE_CLASS);
        }
        Optional<ClassSummary> slModBase = readClass(classLoader, SKIN_LAYERS_MOD_BASE_CLASS);
        if (slModBase.isEmpty() || !MOD_BASE_CLASS.equals(slModBase.get().superName)) {
            return Optional.of("missing or altered " + SKIN_LAYERS_MOD_BASE_CLASS);
        }

        // 4. Config
        Optional<ClassSummary> config = readClass(classLoader, CONFIG_CLASS);
        if (config.isEmpty()) {
            return Optional.of("missing class " + CONFIG_CLASS);
        }
        if (!config.get().hasField("baseVoxelSize", "F")
            || !config.get().hasField("bodyVoxelWidthSize", "F")) {
            return Optional.of("missing voxel size fields on " + CONFIG_CLASS);
        }

        return Optional.empty();
    }

    private static Optional<ClassSummary> readClass(final ClassLoader classLoader, final String internalName) {
        if (classLoader == null) {
            return Optional.empty();
        }
        try (InputStream stream = classLoader.getResourceAsStream(internalName + ".class")) {
            if (stream == null) {
                return Optional.empty();
            }
            ClassReader reader = new ClassReader(stream);
            ClassSummary summary = new ClassSummary();
            reader.accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public void visit(
                    final int version,
                    final int access,
                    final String name,
                    final String signature,
                    final String superName,
                    final String[] interfaces
                ) {
                    summary.superName = superName;
                }

                @Override
                public FieldVisitor visitField(
                    final int access,
                    final String name,
                    final String descriptor,
                    final String signature,
                    final Object value
                ) {
                    summary.fields.put(name, descriptor);
                    return null;
                }

                @Override
                public MethodVisitor visitMethod(
                    final int access,
                    final String name,
                    final String descriptor,
                    final String signature,
                    final String[] exceptions
                ) {
                    summary.methods.add(name + descriptor);
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return Optional.of(summary);
        } catch (IOException | IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    enum GateState {
        ABSENT,
        ENABLED,
        DISABLED_UNVERIFIED_VERSION,
        DISABLED_ABI_MISMATCH
    }

    record GateDecision(GateState state, boolean enabled, String detectedVersion, String detail) {
    }

    private static final class ClassSummary {
        String superName;
        final Map<String, String> fields = new HashMap<>();
        final Set<String> methods = new HashSet<>();

        boolean hasField(final String name, final String descriptor) {
            return descriptor.equals(this.fields.get(name));
        }

        boolean hasMethod(final String name, final String descriptor) {
            return this.methods.contains(name + descriptor);
        }
    }
}
