# Changelog

All notable user-facing changes to **Leg Seam Fix** will be documented in this file.

## [0.1.0+26.4-26.4.1] - 2026-12-27

### Changed
- Expanded official Minecraft support to a **single unified JAR** for **Minecraft Java Edition `26.4` and `26.4.1`** (`fabric.mod.json`: `"minecraft": ["=26.4", "=26.4.1"]`), built and verified against Minecraft `26.4.1` (Java 25, Fabric Loader `>= 0.20.1`, zero Fabric API dependency).
- Confirmed via full client JAR diff that all player model, geometry, animation, Mixin target, armor, preview, and rendering/depth pipeline classes are byte-for-byte identical between `26.4` and `26.4.1`; zero core code or parameter changes were required.
- Confirmed **Skin Layers 3D `1.12.0-mc26.4`** (Modrinth `FkP6Rsat`) officially targets both `26.4` and `26.4.1` with identical ABI, keeping optional compatibility and safe fallback intact.

## [0.1.0+26.4] - 2026-12-11

### Added
- Client-only Fabric mod for **Minecraft Java Edition 26.4** (Java 25, Fabric Loader `>= 0.20.1`, zero Fabric API dependency).
- Fixes player leg midline texture bleeding (`MC-260884` / `MC-157970`) on both `WIDE` and `SLIM` player models while preserving vanilla outer leg silhouettes, pivots, UV coordinates, and animations.
- Prevents waist-level Z-fighting between the jacket overlay and pants overlay while keeping vanilla jacket geometry untouched.
- Covers local players, remote players, vanilla Mannequins, standard player-rendered server fake players, inventory previews, and the skin preview widget while keeping player armor models, capes, ears, and non-player humanoids completely untouched.
- Optional, zero-hard-dependency compatibility for **Skin Layers 3D `1.12.0-mc26.4`** (Fabric), adapting 3D pants midline spacing, waist front/back and outer-hip clearance, mixed 2D/3D layer toggles, single-side 3D pants, and 3D/2D LOD transitions with safe automatic fallback on unverified versions.
