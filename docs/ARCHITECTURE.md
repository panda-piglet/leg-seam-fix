# Leg Seam Fix — Technical Architecture & Design

This document explains the root cause of vanilla player leg seam texture bleeding in **Minecraft Java Edition 26.3**, how Leg Seam Fix resolves it without breaking animations, waist overlays, or armor, how optional **Skin Layers 3D** compatibility is isolated, and what to re-verify when migrating to future Minecraft releases.

---

## 1. Root Cause in Vanilla Minecraft 26.3

### 1.1 Leg Geometry Overlap

In `HumanoidModel.createMesh` and `PlayerModel.createMesh` (Minecraft 26.3):
- Right leg pivot is `(-1.9, 12.0, 0.0)` mu; left leg pivot is `(+1.9, 12.0, 0.0)` mu (`1 mu = 1/16` block before player `0.9375` entity scale).
- Each base leg box is `4 × 12 × 4` mu (`min = (-2, 0, -2)`), so in axis-aligned pose:
  - `right_leg` spans world `X ∈ [-3.9, +0.1]`
  - `left_leg` spans world `X ∈ [-0.1, +3.9]`
  - Base leg overlap across `X = 0` is **`0.20 mu`**.
- Each pants overlay child (`right_pants`, `left_pants`) uses `CubeDeformation(0.25F)` (`4.5 × 12.5 × 4.5` mu), giving:
  - `right_pants` spans world `X ∈ [-4.15, +0.35]`
  - `left_pants` spans world `X ∈ [-0.35, +4.15]`
  - Pants overlay overlap across `X = 0` is **`0.70 mu`**.

### 1.2 Role of Mojang's `±0.005 rad` Standing Micro-Rotation

In `HumanoidModel.setupAnim` (introduced in 23w06a/23w07a for `MC-12729` / `MC-182699` / `MC-259797` and still present in 26.3), non-passenger standing legs receive:

```java
rightLeg.yRot =  0.005F;  leftLeg.yRot = -0.005F;
rightLeg.zRot =  0.005F;  leftLeg.zRot = -0.005F;
```

This `±0.2865°` rotation breaks strict coplanarity between overlapping front/back/bottom faces so they do not Z-fight. However, tilting two overlapping front planes causes them to **cross cleanly along `X = 0`** so that on `-X`, `left_leg` sits slightly in front of `right_leg`, and on `+X`, `right_leg` sits slightly in front of `left_leg` (`~0.060 mu` cross-over per side at mid-thigh). On any asymmetric skin, this produces stable sub-texel color stripes bleeding across the midline (`MC-260884` / `MC-157970`).

Simply deleting `±0.005F` without fixing leg geometry causes severe coplanar Z-fighting on overlapping leg faces—and even after fixing leg X overlap, deleting `±0.005F` exposes a secondary coplanarity at the waist between `jacket` and `pants`.

---

## 2. Core Fix Architecture (C1b + W1)

### 2.1 C1b: Strictly Nested Inner-X Separation

Leg Seam Fix keeps vanilla outer silhouettes (`±3.9 mu` base, `±4.15 mu` pants), leg pivots (`±1.9 mu`), and integer box dimensions `(4, 12, 4)` untouched—preserving **100% identical UV coordinates**. Only the inner X boundary is pulled back using anisotropic `CubeDeformation` (`growX`) and shifted `minX`:

- `right_leg`: world `X ∈ [-3.9000, -0.0020]` (`BASE_EPSILON = 0.002F`)
- `left_leg`: world `X ∈ [+0.0020, +3.9000]`
- `right_pants`: world `X ∈ [-4.1500, -0.0005]` (`PANTS_EPSILON = 0.0005F`)
- `left_pants`: world `X ∈ [+0.0005, +4.1500]`

This satisfies the strict nesting chain:

$$-0.0020 < -0.0005 < 0 < +0.0005 < +0.0020$$

which simultaneously guarantees:
1. No overlap between `right_leg` and `left_leg` (`0.0040 mu` gap).
2. No overlap between `right_pants` and `left_pants` (`0.0010 mu` gap).
3. No cross-leg base/pants overlap (`0.0025 mu` clearance).
4. Same-leg `pants` inner face stays `0.0015 mu` outside `base` inner face so walking poses never Z-fight on exposed inner thighs.

### 2.2 W1: Waist Z-Depth Separation

In standing pose with `yRot = zRot = 0`, vanilla `jacket` (`Y ∈ [-0.25, 12.25]`, `Z ∈ [-2.25, +2.25]`) and vanilla `pants` (`Y ∈ [11.75, 24.25]`, `Z ∈ [-2.25, +2.25]`) share a `0.50 mu`-tall strictly coplanar strip at `Z = ±2.25`.

Scheme **W1** reduces only `pants` Z deformation from `0.25F` to `0.248F` (`WAIST_DEPTH_EPSILON = 0.002F`), placing `pants` front/back at `Z = ±2.248`:
- Breaks jacket/pants front and back coplanarity cleanly while leaving `body` and `jacket` 100% vanilla.
- Preserves vanilla UVs and increases standing/sprinting leggings clearance slightly.

### 2.3 Scoped Isolation & Marker Propagation

To avoid touching armor models, piglins, zombies, armor stands, capes, or ears:
1. `LayerDefinitionsMixin` wraps **only** the two `PlayerModel.createMesh` calls inside `LayerDefinitions.createRoots()` (`ModelLayers.PLAYER` and `ModelLayers.PLAYER_SLIM`).
2. `LegSeamGeometry.applyToPlayerMesh` validates vanilla `PartPose` and `4×12×4` cube definitions before rebuilding only the matching leg/pants cubes via `PartDefinitionAccessor` (since Minecraft 26.3 does not yet provide 26.4's `PartDefinition.transformCubes` helper) and reinstalling via `PartDefinition.addOrReplaceChild`, preserving third-party child parts and skipping altered pivots.
3. An internal `LegSeamFixMarker` propagates along `PartDefinition -> ModelPart -> PlayerModel` (excluding `PlayerCapeModel` and `PlayerEarsModel`).
4. `PlayerModelMixin` clears only the exact `±0.005F` leg `yRot`/`zRot` values after `HumanoidModel.setupAnim` when marked and `!state.isPassenger`—preserving riding angles and custom third-party animation values.
5. `PlayerSkinWidget` (`Model.Simple`) receives the fixed baked mesh directly and never runs `HumanoidModel.setupAnim` (stays at `0.0F` rotation naturally).

---

## 3. Optional Skin Layers 3D Compatibility Architecture

### 3.1 Why an Adapter Is Needed

Within `renderDistanceLOD` (default `14` blocks), **Skin Layers 3D `1.12.0-mc26.3`** intercepts `ModelPart.render` (`priority = 300`, `ci.cancel()`) on overlay parts and renders its own 3D voxel mesh built with hardcoded `(8, 12, 4)` / `(4, 12, 4)` dimensions scaled via `OffsetProvider` (`baseVoxelSize = 1.15`, `bodyVoxelWidthSize = 1.05`, `heightScaling = 1.035`).

Because 3D pants bypass 2D `ModelPart.Cube` geometry while still inheriting Leg Seam Fix's cleared `yRot = zRot = 0` parent leg rotation, unmodified `C1b + W1 + Skin Layers 3D` re-introduces 10 exposed strictly coplanar face pairs:
- Waist front/back at `Z = ±(2 · baseVoxelSize)` (4 pairs, for all slider values).
- Waist outer hips at `X = ±4.20` (2 pairs, because default `4 × 1.05 == 1.9 + 2 × 1.15 == 4.20`).
- Left/right 3D pants midline overlap of `0.80 mu` (`[-4.20, +0.40]` vs `[-0.40, +4.20]`, 4 coplanar faces).

### 3.2 Separation of Core Constraints vs. Adapter

```text
com.piglet.legseamfix
├── core/
│   ├── LegSeamParameters          # Shared geometric epsilons & vanilla torso/leg bounds
│   └── LegSeamGeometry            # Core 2D mesh transform & ±0.005F rotation clearing
├── internal/
│   └── LegSeamFixMarker           # Model isolation marker
├── mixin/                         # Core Mixins (leg_seam_fix.mixins.json, required=true)
└── compat/skinlayers3d/
    ├── SkinLayers3DGeometry       # Pure math: maps core constraints to live 3D/2D states
    ├── OffsetProviderWrapper      # Immutable, idempotent PoseStack wrapper
    ├── SkinLayers3DCompat         # Live-state adapter + LinkageError circuit breaker
    ├── SkinLayers3DMixinPlugin    # 3-state version + ASM bytecode ABI gate
    └── mixin/
        └── SkinLayers3DMixin      # Optional Mixin (required=false, priority=1500, TAIL)
```

Key properties:
- **Zero hard dependency**: `skinlayers3d` is referenced strictly as pinned `compileOnly` (`maven.modrinth:3dskinlayers:Dt9uLOmM`) and never bundled.
- **Three-state Mixin gate (`SkinLayers3DMixinPlugin`)**:
  1. Not installed → silently skipped; zero compat classes loaded.
  2. Verified `1.12.0` + ASM bytecode ABI probe passes → enabled.
  3. Unverified version or ABI mismatch → disabled with a single `WARN` log; no crash.
- **Idempotent `PoseStack` wrapping**: `SkinLayers3DMixin` (`priority = 1500`, `TAIL` of `PlayerModel.setupAnim`) runs strictly after Skin Layers 3D's `PlayerModelMixin` (default `priority = 1000`, `TAIL`). It reads the live `ModelPartInjector` state and wraps only standard `OffsetProvider.RIGHT_LEG` / `LEFT_LEG` / `BODY` instances (preserving any third-party custom `OffsetProvider`), without mutating cached 3D meshes or claiming the global `MeshTransformerProvider` singleton.
- **Mixed 2D/3D & boundary protection**: Covers `2D/2D`, `2D/3D`, `3D/3D`, `3D/2D`, and single-side 3D pants; avoids vanilla torso `±4.0 mu` coplanarity (`baseVoxelSize = 1.050`), protects minimum slider `baseVoxelSize = 1.001` from collapsing onto `Z = ±2.0`, and nudges `3D Jacket` outward by `0.002 mu` only when mixed with `2D Pants` inside the `< 0.002 mu` critical zone (e.g. `baseVoxelSize = 1.124` or `bodyVoxelWidthSize = 1.0375`).

---

## 4. Design Trade-Offs & Known Limitations

For axis-aligned, symmetric, separate-pivot rectangular boxes (`right_leg` + `right_pants` and `left_leg` + `left_pants`), avoiding both standing pants overlap (`pants ≤ 0`) and walking inner-face Z-fighting (`base < pants`) implies a strict inequality:

$$x_{\max}(\text{right\_leg}) < x_{\max}(\text{right\_pants}) \le 0 \le x_{\min}(\text{left\_pants}) < x_{\min}(\text{left\_leg})$$

Consequently, a tiny physical gap (`0.0040 mu` between base legs; `0.0010 mu` between pants) is inherent to static box geometry. At very close range (`~0.4–1.0` blocks) and specific alignments, point-sampled rasterization can occasionally render a ~1-pixel hairline between the legs. Dynamic pose-dependent leg shifting (`ModelPart.x` closure when standing) was evaluated and intentionally deferred for `0.1.0` to avoid introducing runtime state transitions and potential conflicts with third-party animation mods.

---

## 5. Related Projects

- **No Leg Indent** (`1.19.2–1.20.1`, MIT, discontinued): Historically addressed the leg overlap/indent (`MC-42`) by shifting leg pivots outward from `±1.9 mu` to `±2.0 mu` so both legs aligned flush with the `±4.0 mu` torso width. While that approach removes base-leg overlap, it alters the vanilla player outer leg silhouette (`±3.9 -> ±4.0 mu`), leaves the `+0.25 mu` pants overlay still overlapping across `X = 0`, and does not address Minecraft 26.3's `±0.005F` waist Z-fighting or Skin Layers 3D's 3D voxel geometry.
- **Leg Seam Fix's approach**: Leg Seam Fix is a **100% independent clean-room implementation** (reusing no code from No Leg Indent or other mods). It strictly preserves Mojang's `±1.9 mu` pivots and `±3.9 / ±4.15 mu` outer leg silhouettes (Vanilla Fidelity), resolves base-leg, pants-overlay, and waist coplanarity together via C1b + W1, and provides an isolated optional adapter for Skin Layers 3D.

---

## 6. Minecraft Version Migration Checklist

When porting Leg Seam Fix to a future Minecraft release, re-verify the following source points:

1. **`HumanoidModel.createMesh` & `PlayerModel.createMesh`**:
   - Leg pivots (`±1.9, 12, 0`), leg box origin `(-2, 0, -2)` and dimensions `(4, 12, 4)`, pants deformation (`0.25F`), jacket bounds (`[-4.25, 4.25] × [-0.25, 12.25] × [-2.25, 2.25]`), and child part names (`right_leg`, `left_leg`, `right_pants`, `left_pants`).
2. **`HumanoidModel.setupAnim` & `PlayerModel.setupAnim`**:
   - Whether `±0.005F` leg `yRot`/`zRot` values, method descriptors (`AvatarRenderState` / `HumanoidRenderState`), or passenger handling changed.
3. **`LayerDefinitions.createRoots`**:
   - Exact `PlayerModel.createMesh` call sites for `ModelLayers.PLAYER` and `ModelLayers.PLAYER_SLIM` (confirm `AdultPiglinModel` and armor layers remain outside those call sites).
4. **`PartDefinition` & `ModelPart`**:
   - Check `bake(...)`, `transformed(...)`, `transformCubes(...)`, and `CubeDefinition` / `CubeDeformation` field names referenced by accessor mixins.
5. **Skin Layers 3D (if updating verified compat version)**:
   - Re-verify `PlayerModelMixin` injection priority/target, `ModelPartInjector`, `OffsetProvider`, `ModBase.config`, and `Config` field descriptors in the new target JAR before updating `SkinLayers3DMixinPlugin.VERIFIED_VERSION` and `skinlayers3d_modrinth_version`.

---

## Appendix: Exact Core & Compat Equations

### A.1 Core 2D UV-Preserving Derivation (`LegSeamParameters.deriveSpec`)

For a leg box of width $W = 4.0$, pivot $p = \pm 1.9$, target outer edge $E_{\text{out}}$ (`3.9` base, `4.15` pants), and inner inset $\varepsilon$ (`0.002` base, `0.0005` pants):
- Right leg target local X: $[l_{\min}, l_{\max}] = [-(E_{\text{out}} - 1.9),\; 1.9 - \varepsilon]$
- $\text{growX} = \frac{(l_{\max} - l_{\min}) - W}{2}$, $\quad \text{minX} = \frac{l_{\min} + l_{\max}}{2} - \frac{W}{2}$
- Baked local X equals $[\text{minX} - \text{growX},\; \text{minX} + W + \text{growX}] = [l_{\min},\; l_{\max}]$, while `ModelPart.Cube` computes UVs strictly from unmodified $W = 4.0$.

### A.2 Skin Layers 3D Pre-Delegate `PoseStack` Transform

With live `baseVoxelSize` $= s$, `bodyVoxelWidthSize` $= w$, target 3D pants bounds $[-E_{\text{out}}, -\varepsilon_p]$ (right leg) and target half-depth $Z_t$:

$$c_x = 1.9 - \frac{E_{\text{out}} + \varepsilon_p}{2}, \quad h_x = \frac{E_{\text{out}} - \varepsilon_p}{2}, \quad k_x = \frac{h_x}{2s}, \quad k_z = \frac{Z_t}{2s}$$

Applying `stack.translate(±cx / 16.0F, 0, 0)` and `stack.scale(kx, 1.0F, kz)` immediately before delegating to Skin Layers 3D's `OffsetProvider.applyOffset(stack, mesh)` maps the 3D pants mesh cleanly to world `[-E_out, -ε_p]` / `[+ε_p, +E_out]` and `Z ∈ [-Z_t, +Z_t]` while keeping Y scaling (`1.035F`) and Y offset (`-0.2F`) untouched.
