# Development & Verification Guide

## Requirements

- **JDK**: Java 25 (e.g., OpenJDK 25 / GraalVM 25 LTS)
- **Minecraft**: `26.4` / `26.4.1` (unobfuscated Mojang names; compiled against `26.4.1`, single unified JAR verified on both `26.4` and `26.4.1`)
- **Fabric Loader**: `0.20.1`+
- **Fabric Loom**: `1.20.1` (`net.fabricmc.fabric-loom`)
- **Gradle**: `9.9.3` (via included Gradle Wrapper)

## Build & Test Commands

```bash
# Run primary unit + Fabric Loader Mixin integration tests (WITHOUT Skin Layers 3D on runtime classpath)
./gradlew test

# Run isolated Skin Layers 3D compatibility, lifecycle, PoseStack, and real-JAR bytecode ABI tests
./gradlew compatTest

# Run all verification suites and assemble the installable client JAR (output in build/libs/)
./gradlew check build
```

## Module Layout

| Component | Package | Responsibility |
| --- | --- | --- |
| `LegSeamParameters` | `core` | Unified C1b + W1 geometric constants, vanilla torso/leg dimensions, and UV-preserving `(minX, growX)` derivation. |
| `LegSeamGeometry` | `core` | Non-invasive `CubeDefinition` transformation preserving `PartPose`, child parts, and UVs; exact `±0.005F` leg rotation clearing. |
| `LegSeamFixMarker` | `internal` | Internal marker propagated along `PartDefinition -> ModelPart -> PlayerModel`. |
| `LayerDefinitionsMixin`, `PartDefinitionMixin`, `ModelPartMixin`, `PlayerModelMixin` | `mixin` | Core Mixins (`leg_seam_fix.mixins.json`, `required = true`), zero third-party references. |
| `SkinLayers3DGeometry` | `compat.skinlayers3d` | Pure math solver mapping core separation constraints onto live 2D/3D/single-side Skin Layers 3D states. |
| `OffsetProviderWrapper` | `compat.skinlayers3d` | Immutable, idempotent `OffsetProvider` wrapper applying pre-delegate `PoseStack` transforms. |
| `SkinLayers3DCompat` | `compat.skinlayers3d` | Live-state adapter with third-party `OffsetProvider` preservation and runtime `LinkageError` circuit breaker. |
| `SkinLayers3DMixinPlugin` | `compat.skinlayers3d` | Three-state `IMixinConfigPlugin` (absent / verified `1.12.0` + ASM ABI probe / safe disable with warning). |
| `SkinLayers3DMixin` | `compat.skinlayers3d.mixin` | Optional Mixin (`leg_seam_fix.compat.skinlayers3d.mixins.json`, `required = false`, `priority = 1500`, `TAIL`). |

## Optional Compile-Only Dependency

Skin Layers 3D (`1.12.0-mc26.4`, officially supporting both `26.4` and `26.4.1`) is referenced in `build.gradle.kts` strictly as a pinned `compileOnly` Modrinth Maven coordinate (`maven.modrinth:3dskinlayers:FkP6Rsat`). It is never included in the output JAR and is excluded from the primary `:test` runtime classpath so absent-mod isolation is verified on every build.

## Geometry Verification Script

Run the standalone pure-Python 3D torso/leg coplanarity and armor-clearance verification script (standard library only):

```bash
python scripts/verify_geometry.py
```
