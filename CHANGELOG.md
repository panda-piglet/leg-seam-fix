# Changelog

All notable user-facing changes to **Leg Seam Fix** (Minecraft 26.3 branch) will be documented in this file.

## [0.1.0-dev.1+26.3] - 2026-12-12

### Added
- Ported **Leg Seam Fix `0.1.0`** to **Minecraft Java Edition 26.3** (Java 25, Fabric Loader `>= 0.20.1`, zero Fabric API dependency).
- Preserved the full C1b + W1 leg seam and waist Z-fighting fix (`WIDE` and `SLIM` player models, local/remote players, Mannequins, player-rendered fake players, inventory previews, and skin preview widget), with strict armor and non-player entity isolation.
- Adapted non-invasive `PartDefinition` cube rebuilding for Minecraft 26.3 (which does not include Minecraft 26.4's `PartDefinition.transformCubes` helper) while preserving all third-party child parts and vanilla UVs.
- Added optional, zero-hard-dependency compatibility for **Skin Layers 3D `1.12.0-mc26.3`** (Fabric) with automatic safe fallback on unverified versions.
