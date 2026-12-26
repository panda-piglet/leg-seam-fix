# Leg Seam Fix

[简体中文](README.zh-CN.md)

A lightweight, client-only Fabric mod for **Minecraft Java Edition 26.4 / 26.4.1** that eliminates asymmetric skin texture bleeding down the inner seam between a player's legs (`MC-260884` / `MC-157970`), while staying faithful to vanilla silhouettes, UV mapping, animations, and armor rendering.

---

## What It Fixes

In vanilla Minecraft, the player's left and right legs slightly overlap along the centerline and carry a tiny standing rotation (`±0.005 rad`) to prevent flat coplanar Z-fighting. Because the two front faces intersect at an angle across the center seam, any skin with different colors on the left and right inner leg edges displays thin, stray strips of the opposite leg's texture bleeding across the midline—on both the base leg layer and the pants outer layer.

Leg Seam Fix adjusts only the inner leg boundaries and standing leg micro-rotations on player skin models so left and right legs stay cleanly separated without altering your skin file, outer body silhouette, or animation feel.

---

## Features

- **Clean leg midline on asymmetric skins**: Removes cross-leg texture bleeding on both the base layer and the pants outer layer (`WIDE` and `SLIM` models).
- **Waist Z-fighting protection**: Keeps the pants outer layer cleanly separated behind the jacket overlay at the waist.
- **Vanilla Fidelity**: Preserves vanilla outer leg silhouettes, leg pivots, UV mapping, riding poses, and walking/sprinting/sneaking/swimming animations—no skin editing required.
- **Full player rendering coverage**: Works on local players, remote players, vanilla Mannequins, standard player-rendered server fake players, inventory previews, and the skin customization preview widget.
- **Strict isolation**: Does not modify player armor models, armor trims, enchantment glint, capes, ears, piglins, zombies, armor stands, hitboxes, networking, or server logic.
- **Zero runtime dependencies**: Client-only Fabric mod—**no Fabric API required**.
- **Optional Skin Layers 3D compatibility**: Automatically adapts 3D pants and mixed 2D/3D waist configurations when a verified version of **Skin Layers 3D** is installed, without bundling or requiring it.

---

## Requirements & Compatibility

- **Minecraft**: Java Edition `26.4` / `26.4.1` (single unified JAR; see [Releases](https://github.com/panda-piglet/leg-seam-fix/releases) for the `26.3` port)
- **Mod Loader**: Fabric Loader `>= 0.20.1`
- **Java**: Java `25`
- **Environment**: **Client-only** (not needed on servers)
- **Required Dependencies**: None (Fabric API is **not** required)
- **Optional Compatibility**:
  - **Skin Layers 3D** (`skinlayers3d`) `1.12.0-mc26.4` (Fabric, officially supports `26.4` & `26.4.1`) — verified target. If Skin Layers 3D is not installed, the compatibility module is not loaded. If an unverified or ABI-changed version is detected, the compatibility module disables itself with a single warning to prevent crashes (visual compatibility on unverified versions is not guaranteed).
- **Other Mods**: Compatibility with third-party player animation, custom entity model, or shader mods other than Skin Layers 3D `1.12.0-mc26.4` has **not** been formally verified yet.

---

## Downloads & Installation

| Minecraft Version | Release | Branch | Download |
| --- | --- | --- | --- |
| **26.4 / 26.4.1** *(unified JAR)* | [`v0.1.0+26.4-26.4.1`](https://github.com/panda-piglet/leg-seam-fix/releases/tag/v0.1.0%2B26.4-26.4.1) *(Latest)* | `main` | [`leg-seam-fix-0.1.0+26.4-26.4.1.jar`](https://github.com/panda-piglet/leg-seam-fix/releases/download/v0.1.0%2B26.4-26.4.1/leg-seam-fix-0.1.0%2B26.4-26.4.1.jar) |
| **26.3** | [`v0.1.0+26.3`](https://github.com/panda-piglet/leg-seam-fix/releases/tag/v0.1.0%2B26.3) | `mc/26.3` | [`leg-seam-fix-0.1.0+26.3.jar`](https://github.com/panda-piglet/leg-seam-fix/releases/download/v0.1.0%2B26.3/leg-seam-fix-0.1.0%2B26.3.jar) |

1. Install **Fabric Loader** (`>= 0.20.1`) for your Minecraft version (`26.4`, `26.4.1`, or `26.3`).
2. Download the matching `.jar` from [GitHub Releases](https://github.com/panda-piglet/leg-seam-fix/releases) and place it into your client's `.minecraft/mods/` folder.
3. Launch the game. No configuration file or extra library is needed.

---

## Known Limitations

- **Sub-pixel close-up hairline**: At very close camera distances and certain viewing angles, a hairline seam roughly one screen pixel wide may occasionally be visible between the player's legs. To prevent leg mesh intersection and inner-face depth conflicts while walking, Leg Seam Fix preserves an extremely small geometric clearance between the two legs. Depending on camera alignment and rasterization sampling, this clearance can momentarily expose the background or the inner leg face. The current implementation intentionally avoids dynamic pose-shifting closure in order to preserve animation stability and third-party mod compatibility.
- **Scope**: Only player-model skin layers (players, Mannequins, and player-rendered fake players) are modified. Non-player humanoids (such as piglins and zombies) and vanilla armor models are intentionally left untouched.
- **Large Skin Layers 3D voxel sizes**: When using Skin Layers 3D with very large `baseVoxelSize` values (e.g. `>= 1.20`), 3D pants naturally extend beyond vanilla leggings just as they do without Leg Seam Fix; Leg Seam Fix does not alter vanilla armor bounds.

---

## Technical Documentation

For an in-depth explanation of the vanilla leg intersection geometry, the C1b + W1 design, the optional Skin Layers 3D compatibility architecture, design trade-offs, and a Minecraft version-migration checklist, see:

- [Technical Architecture & Design](docs/ARCHITECTURE.md)
- [Development & Verification Guide](docs/DEVELOPMENT.md)

---

## Building from Source

Requires **Java 25**.

```bash
./gradlew check build
```

- `./gradlew test` runs unit tests and Fabric Loader + Mixin integration tests **without** Skin Layers 3D on the runtime classpath.
- `./gradlew compatTest` runs isolated Skin Layers 3D compatibility, lifecycle, `PoseStack`, and bytecode ABI probe tests against the pinned compile-only target.
- Built JARs are written to `build/libs/`.

---

## Issue Reporting

Found a visual regression or compatibility issue? Please open an issue on the [GitHub Issue Tracker](https://github.com/panda-piglet/leg-seam-fix/issues) and include:

1. Minecraft version, Fabric Loader version, and Leg Seam Fix version.
2. Graphics backend (`Vulkan` / `OpenGL`), `Improved Transparency` setting, and whether Skin Layers 3D (plus its exact version/config) or other player-rendering mods are installed.
3. A short description of the pose/angle and, if possible, a screenshot using a neutral or test skin.

---

## License

Licensed under the [MIT License](LICENSE).
