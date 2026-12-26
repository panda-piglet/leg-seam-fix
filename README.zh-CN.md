# Leg Seam Fix

[English](README.md)

一个面向 **Minecraft Java Edition 26.4 / 26.4.1** 的轻量级纯客户端 Fabric 模组，用于修复原版玩家双腿内侧接缝处的皮肤纹理越界问题（`MC-260884` / `MC-157970`），同时严格保持原版轮廓、UV 映射、动画手感与盔甲渲染。

---

## 修复了什么问题？

在原版 Minecraft 中，玩家左右双腿在中线附近存在轻微几何重叠，同时原版动画会对站姿双腿施加微小的 `±0.005 rad` 偏航与侧倾来回避平面 Z-fighting。由于两腿正面在中线处以微小夹角相交，使用左右不对称的皮肤时，双腿内侧接缝处就会出现细长的异色竖条（基础层与裤腿外层均可能受影响）。

Leg Seam Fix 仅针对玩家皮肤模型调整双腿内侧边界与站姿微旋转，使左右双腿保持干净分离，无需修改原始皮肤文件，也不会改变角色外侧轮廓或原版动画语义。

---

## 主要特性

- **消除不对称皮肤双腿纹理越界**：同时修复基础层与裤腿外层，完整支持 `WIDE`（宽臂）与 `SLIM`（细臂）两种玩家模型。
- **腰部外层深度防闪烁**：保持裤腿外层稳定位于外套外层内侧，避免腰部交叠区产生 Z-fighting。
- **原版保真（Vanilla Fidelity）**：保留原版双腿外侧轮廓、枢轴位置、UV 坐标映射以及站立、行走、冲刺、潜行、骑乘与游泳动画，不修改原始皮肤文件。
- **覆盖标准玩家渲染路径**：同时作用于本地玩家、远程玩家、原版 Mannequin 假人、使用标准玩家渲染路径的服务端假人、物品栏预览以及皮肤自定义预览组件。
- **严格隔离非目标对象**：不修改玩家盔甲模型、盔甲纹饰、附魔光效、披风、耳朵、猪灵、僵尸、盔甲架，也不触及碰撞箱、网络协议或服务端逻辑。
- **零运行依赖**：纯客户端模组，**不依赖 Fabric API**，无需任何配置界面或配置文件。
- **Skin Layers 3D 可选兼容**：检测到已验证版本的 **Skin Layers 3D** 时自动适配 3D 裤腿及 2D/3D 混合腰部配置；未安装时不加载任何兼容代码。

---

## 环境要求与兼容性

- **Minecraft**：Java Edition `26.4` / `26.4.1`（同一份 JAR 同时支持两个版本；`26.3` 版本见 [Releases](https://github.com/panda-piglet/leg-seam-fix/releases)）
- **加载器**：Fabric Loader `>= 0.20.1`
- **Java**：Java `25`
- **运行环境**：**仅客户端**（服务端无需安装）
- **必需依赖**：无（**不需要** Fabric API）
- **可选兼容**：
  - **Skin Layers 3D**（`skinlayers3d`）`1.12.0-mc26.4`（Fabric，官方同时支持 `26.4` 与 `26.4.1`）— 首版验证目标。未安装时兼容模块不会加载；若检测到未经验证或接口已变更的版本，兼容模块会自动关闭并输出一次警告以避免崩溃（此时不保证该未知版本的视觉兼容效果）。
- **其他模组**：除 Skin Layers 3D `1.12.0-mc26.4` 之外的第三方玩家动画、自定义实体模型或光影模组尚未完成正式兼容性验证。

---

## 下载与安装方式

| Minecraft 版本 | 发行版本 | 对应分支 | 下载链接 |
| --- | --- | --- | --- |
| **26.4 / 26.4.1**（单 JAR 统一版） | [`v0.1.0+26.4-26.4.1`](https://github.com/panda-piglet/leg-seam-fix/releases/tag/v0.1.0%2B26.4-26.4.1)（最新） | `main` | [`leg-seam-fix-0.1.0+26.4-26.4.1.jar`](https://github.com/panda-piglet/leg-seam-fix/releases/download/v0.1.0%2B26.4-26.4.1/leg-seam-fix-0.1.0%2B26.4-26.4.1.jar) |
| **26.3** | [`v0.1.0+26.3`](https://github.com/panda-piglet/leg-seam-fix/releases/tag/v0.1.0%2B26.3) | `mc/26.3` | [`leg-seam-fix-0.1.0+26.3.jar`](https://github.com/panda-piglet/leg-seam-fix/releases/download/v0.1.0%2B26.3/leg-seam-fix-0.1.0%2B26.3.jar) |

1. 为对应的 Minecraft 版本（`26.4`、`26.4.1` 或 `26.3`）安装 **Fabric Loader**（`>= 0.20.1`）。
2. 前往 [GitHub Releases](https://github.com/panda-piglet/leg-seam-fix/releases) 下载对应版本的 `.jar` 文件并放入客户端 `.minecraft/mods/` 目录。
3. 启动游戏即可生效，无需额外依赖或手动配置。

---

## 已知局限

- **极近距离下的单像素细线**：在极近距离及特定观察角度下，双腿之间偶尔可能出现约一个屏幕像素宽的细线。当前实现为了避免双腿网格相交及行走时的内侧面深度冲突，在两腿之间保留了极小的几何间隙；该现象可能与间隙的光栅化采样、背景透出或内侧面可见有关（具体像素来源尚待进一步实机确认）。目前优先保障动画稳定性与第三方模组兼容性，因此未采用动态闭合方案。
- **作用范围边界**：当前仅作用于玩家皮肤模型（真人玩家、Mannequin 与标准玩家渲染路径的假人），不会修改猪灵、僵尸等非玩家人形生物或原版盔甲模型。
- **Skin Layers 3D 大体素尺寸设置**：当用户在 Skin Layers 3D 中将 `baseVoxelSize` 调至较大值（如 `>= 1.20`）时，3D 裤腿本身会超出原版护腿模型，该行为与未安装本模组时一致，本模组不修改原版盔甲尺寸。

---

## 技术文档

如需了解原版双腿相交原理、C1b + W1 修复机制、Skin Layers 3D 可选兼容架构、设计取舍及后续版本迁移核查点，请参阅：

- [技术架构与设计说明（英文）](docs/ARCHITECTURE.md)
- [开发与验证指南（英文）](docs/DEVELOPMENT.md)

---

## 从源码构建

需要 **Java 25**。

```bash
./gradlew check build
```

- `./gradlew test` 在**不包含** Skin Layers 3D 的运行类路径下运行单元测试与 Fabric Mixin 集成测试。
- `./gradlew compatTest` 使用锁定的编译期目标运行独立的 Skin Layers 3D 兼容、生命周期、`PoseStack` 与字节码 ABI 探测测试。
- 构建产物输出至 `build/libs/`。

---

## 问题反馈

如遇到渲染回归或兼容性问题，请前往 [GitHub Issues](https://github.com/panda-piglet/leg-seam-fix/issues) 提交反馈，并尽量附带：

1. Minecraft 版本、Fabric Loader 版本与 Leg Seam Fix 版本。
2. 图形后端（`Vulkan` / `OpenGL`）、`Improved Transparency` 开关状态，以及是否安装了 Skin Layers 3D（含具体版本号与配置）或其他玩家渲染类模组。
3. 触发姿势/观察角度说明，如方便请附带中性或测试皮肤的截图。

---

## 开源许可

本项目采用 [MIT License](LICENSE) 开源。
