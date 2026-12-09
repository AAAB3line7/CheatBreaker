# Android FPS 优化进度与思路（2026-12-09）

> 用于在会话中断后继续。设备：Xiaomi 24117RK2CC（Adreno 750），Zalith Launcher 2.9.2，
> Krypton Wrapper（NG-GL4ES）OpenGL ES 3.2 → OpenGL 3.1，Fast Render 已开启，无光影包。

## 已完成并发布

### build 9（已发布 v1.8.9-android-2026.12.08-9，commit 6422af6）
- FontRenderer：`CHAR_SET` + `CHAR_INDEX[65536]` O(1) 查表替代 3 处线性 `indexOf`。
- FontRenderer：删除缓存命中路径每次的 `glGetFloat(GL_CURRENT_COLOR)` GPU 同步。
- Notification：缓存小写标题。
- GUI 打开时跳过每 tick 重复的 `getMouseOver` 射线追踪；Frustum 复用；
  `chunksToUpdate` 双集合轮换；实体 `BlockPos.MutableBlockPos` 复用。

### build 10（已构建并交付，用户已在 Hypixel 实测通过，未发布）
交付：`/storage/emulated/0/Download/OpenCheatBreaker-1.8.9.jar`
sha256 `94e43f9335e68b1e79b5d5ebe5097aae0673179ba010fea7bbbcca25db05c4cc`
启动标记 `[OCB-PATCH] build 2026-12-09-10 (LWJGL OpenAL)`。
- EntityRenderer：Android 上跳过 `ofSmoothFps` 触发的每帧 `glFinish()`。
- ControllerMouseHelper：Android 不启动原始鼠标轮询线程池（原来每次重载设置都会新建
  CPU 核数大小的线程池且泄漏）；桌面改为单线程调度器。
- StaffNametagsMod / TeamManager：复用 float buffer，不再对每个实体每帧
  `BufferUtils.createFloatBuffer(3)`。
- Minecraft.runTick：Android 上渲染阶段本帧会执行时，跳过 tick 的重复射线追踪。
- EntityRenderer.getMouseOver：复用静态 Predicate。
- Notification：按屏幕尺寸/GUI 缩放缓存 `ScaledResolution`。

## build 11（已构建，待用户测试/发布）

### build 11 内容
- **Render Regions 强制开启**（`Minecraft.startGame`，Android 且驱动支持 VBO Regions）：
  地形按 256x256 区域用 `glMultiDrawArrays` 批量提交；视频设置仍可运行时关闭
  （关闭会 `renderGlobal.loadRenderers()`）。注意：每次启动会重新强制开启。
- **`VboRenderList` 区域排序**：不透明层（SOLID/CUTOUT/CUTOUT_MIPPED）按
  (regionX, regionZ) 排序，每区域一次 multi-draw；半透明层保持由远到近。
- **Sodium 风格方块面剔除**（`RenderChunk.rebuildChunk` + `isFullyOccluded`）：
  不透明满方块且六邻居均为不透明满方块时，整块跳过模型渲染；邻居检查顺序
  UP→DOWN→N/S→W/E，常见可见方块第 1 次检查即退出。瓦片实体仍先处理，visGraph 仍标记。
- **`BlockModelRenderer`**：
  - `BlockIntEvent` 改为线程本地复用（原来每方块 new + `Optional.ofNullable` 分配）。
  - `renderModelSmooth/Flat` 的每面 `blockPos.offset()` 改为复用
    `RenderEnv.offsetPos`（原来每个面分配一个 BlockPos）。
- **`RenderEnv`**：新增 `offsetPos`（每 WorldRenderer/线程独立）。

### 上一轮（build 10，已构建并实测通过）
- `Minecraft.startGame`：Android 且驱动支持 VBO Regions（OpenGL 1.4 + VBO）时强制
  `gameSettings.ofRenderRegions = true`。Krypton 支持（GL 3.1, Adreno 750）。
  视频设置里仍可随时关闭（关闭会 `renderGlobal.loadRenderers()`）。
  注意：每次启动会重新强制开启，用户关闭只在本次会话生效。
- `VboRenderList.renderChunkLayer`：区域模式下对非 TRANSLUCENT 层按
  (regionX, regionZ) 排序，使每个区域只发一次 `glMultiDrawArrays`；
  半透明层保持由远到近顺序。依据：`VboRegion.finishDraw` 用一次 multi-draw
  提交整个区域的区块，非区域模式每区块约 11 次 GL 调用。
- `Start.java` 标记尚未提升（仍为 build 10）。

## 优化模组思路整合矩阵（build 12）

| 来源模组 | 思路 | 本项目对应实现 | 状态 |
|---|---|---|---|
| Sodium | 区域化地形批次提交 | `VboRegion` + `glMultiDrawArrays` | ✅ build 11 |
| Sodium | 方块面剔除 | `RenderChunk.isFullyOccluded` | ✅ build 11 |
| Sodium | AO 邻域数据复用 | `AmbientOcclusionFace` 复用 mutable BlockPos | ✅ build 12 |
| Sodium | 避免每帧 `glGet*` 同步 | `checkGLError`/FontRenderer `glGetFloat` | ✅ build 8/9 |
| Sodium | 紧凑顶点格式（20B） | `WorldRenderer` 28B/顶点 | ⏳ 全链路改动，风险高 |
| Lithium | 减少每 tick 分配 | `World.rayTraceBlocks` 循环零分配 | ✅ build 12 |
| Lithium | 实体碰撞优化 | `World.getCollidingBoundingBoxes` | ⏳ 需可变 AABB/列表池，注意重入 |
| Lithium | AI/寻路优化 | `EntityLivingBase` AI | ❌ 大改，收益不确定 |
| Phosphor / Starlight | 光照引擎重写 | 1.8.9 光照引擎 | ⏳ 大工程，先评估 |
| Hydrogen / FerriteCore | 内存压缩 | 方块状态/模型去重 | ❌ 收益偏内存而非帧率 |
| BadOptimizations | 去掉系统调用 | `Minecraft.getSystemTime()` | ✅ build 12 |
| BadOptimizations | 日志/字符串热路径 | 各处 | ⏳ 持续 |
| ImmediatelyFast | 立即模式批处理 | `Gui`/`GuiIngame` 绘制 | ⏳ HUD 批处理方案已记录 |
| Exordium | HUD 帧缓冲缓存 | `GuiIngame` | ⏳ 与世界缓存同理但更复杂 |
| Entity Culling | 实体遮挡剔除 | `RenderManager.shouldRender` | ⏳ 需要遮挡结构 |
| C2ME | 区块生成多线程 | 集成服务器区块生成 | ❌ 超大工程 |
| Krypton | 网络栈优化 | Netty | ❌ 非帧率 |
| OptiFine | 区域渲染/智能动画/块更新 | `Config` 选项 | ✅ 部分已强制开启 |

### build 13 内容（本工作树）
- `StaffNametagsMod` / `TeamManager`：每帧 `BufferUtils.createIntBuffer(16)`（直接内存）
  → 复用字段缓冲。
- `EventBus.handleEvent`：去掉每次分发的捕获 lambda（forEach → 增强 for，保持 COW 快照语义）。
- `RendererLivingEntity.renderName`：`getStringWidth` 由两次计算改为一次。

### Vulkan 实验分支
- 分支 `vulkan-experiment`（从 build 12 提交分出），提交 `fc8f065`。
- 含 `com.cheatbreaker.client.util.VulkanProbe`（反射探测 LWJGL Vulkan 绑定、
  `vkEnumerateInstanceVersion`、Vulkan loader 路径）与 `docs/vulkan-experiment.md`
  （结论：1.8.9 固定管线无法低成本移植 Vulkan；现实路径是启动器侧 Zink/GL4ES，
  代码侧做 Zink 友好优化）。main 分支未包含该探测。

### build 12 内容
- `Minecraft.getSystemTime()`：`Sys.getTime()/getTimerResolution()`（每次 2 次 JNI）
  → `System.nanoTime()/1000000`（单调毫秒，语义一致）。
- `BlockModelRenderer.AmbientOcclusionFace`：每个面 ~10 个 `BlockPos` 分配
  → 7 个复用的 `MutableBlockPos`（每个 RenderEnv/线程独立）。
- `World.rayTraceBlocks`：每体素步的 `Vec3` + `BlockPos` 分配 → 局部 double 坐标，
  仅在碰撞命中/不可碰撞结果需要逃逸时才创建 `Vec3`/`BlockPos`。
- `EntityRenderer.renderRainSnow`：每帧 441 列的世界查询（群系/降水高度）
  → 按列缓存，移动或每 10 tick 刷新。
- `TextureMap.updateAnimations`：无动画精灵时直接返回（避免每 tick 绑定纹理）。
- build 11 的全部内容（区域渲染、区域排序、面剔除、事件/偏移位置复用）。

## 待做/思路清单（按优先级）

1. **构建 build 11 并让用户测试**：重点看地形是否有缝隙/闪烁、是否有崩溃
   （若 `glMultiDrawArrays` 在某些驱动不可用，`OpenGlHelper.vboRegions` 已有能力检查；
   不支持时 `useVbo()` 会回退）。
2. **HUD 事件对象复用**：`GuiIngame` / `EntityRenderer` 每帧 new 多个 Event
   （ScaledResolutionEvent3/5/7、StringFloatIntEvent、FloatEvent1/2/3/6、
   SimpleEvent46/47/49 等）。EventBus 已按 class 缓存 handler；可改为可复用的
   mutable 事件实例（仅同步分发，风险低）。
3. **雨雪渲染节流**：`EntityRenderer.renderRainSnow` 在雨中是 441 列 ×
   `getBiomeGenForCoords` + `getPrecipitationHeight` 每帧重建几何。可考虑
   缓存高度/群系列结果若干 tick，或隔帧重建到 display list。
4. **主 Framebuffer 全屏 blit**：`Minecraft.runGameLoop` 末尾
   `framebufferMc.framebufferRender(...)` 每帧一次全屏拷贝；无后处理时理论上可直绘。
   改动深、风险高，先评估。
5. **`GlStateManager` 未缓存项排查**：矩阵操作无法缓存，但可检查 `setupFog`、
   `RenderHelper` 是否每帧重复设置相同雾/光照参数。
6. **GUI 打开卡顿**：日志 `[OCB-TIMING] setWorldAndResolution ... 21ms`、
   `drawScreen MainMenuScreen=303ms`（首帧）、`drawScreen GuiMultiplayer=72ms`。
   可在这些屏幕的 init/draw 中找出热点（资源加载/字体/控件）。
7. **`TextureMap.updateAnimations`**：每 tick 遍历动画精灵；可评估
   `ofSmartAnimations` 在 Android 上默认开启的价值（当前 11 个动画精灵，收益小）。
8. **实体渲染矩阵调用**：每个模型部件 push/rotate/pop + display list。
   可考虑把仅含平移的部件合并；风险中等。
9. **VAO 用于区块/区域绘制**：GLES3 支持 VAO，可把每区域每层的
   `setupArrayPointers` 5 次调用降为一次 VAO 绑定。需保持 GLES2 回退。

## 构建与交付命令

```bash
cd "/data/user/0/ai.antigem/files/home/projects/\$TMPDIR/cheatbreaker"
# gradlew 可执行位可能丢失，用 sh 调用
JAVA_HOME=/data/user/0/ai.antigem/files/usr/lib/jvm/java-25-openjdk sh ./gradlew jar releaseZip --offline
# 产物
# build/libs/OpenCheatBreaker-1.8.9.jar
# build/distributions/OpenCheatBreaker-1.8.9.zip
cp build/libs/OpenCheatBreaker-1.8.9.jar /storage/emulated/0/Download/OpenCheatBreaker-1.8.9.jar
cp build/distributions/OpenCheatBreaker-1.8.9.zip /storage/emulated/0/Download/OpenCheatBreaker-1.8.9.zip
```

## 注意事项
- 不要修改/覆盖 `/data/user/0/ai.antigem/files/home/CheatBreakerNeo-1.8.9.jar`、
  `/data/user/0/ai.antigem/files/home/OpenCheatBreaker-1.8.9.jar`。
- 已发布的 build 8/9 不要动；新 release 用新 tag。
- 用户确认无 bug 后才发布（提交 → push fork/main → gh release create）。
