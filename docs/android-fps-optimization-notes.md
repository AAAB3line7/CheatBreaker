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

### build 15 内容（本工作树）
- **VAO 区块绘制**（待做清单第 9 项）：`OpenGlHelper.vaoSupported` 在启动时探测
  （GL30 可用则创建/绑定/删除一个 VAO 并检查 `glGetError`，失败回退；
  游戏目录放 `ocb-no-vao.on` 可强制关闭）。`VboRenderList` 非区域路径为每个
  `VertexBuffer` 缓存 VAO，区域路径为每个 `VboRegion` 缓存 VAO；新建 VAO 时显式
  启用客户端数组（新 VAO 默认全部关闭），缓冲区扩容/删除时同步删除 VAO。
  区域+VAO 路径下 `RenderGlobal.renderBlockLayer` 跳过默认 VAO 的客户端数组
  enable/disable。
- `EntityRenderer.enableLightmap`：灯光贴图过滤/环绕参数只设置一次（原来每层每帧
  4 次 `glTexParameteri`）。
- 临时性能采样：游戏目录放 `ocb-profile.on` 时启用原版 profiler，每 5 秒把顶层区段
  平均耗时以 `[OCB-PROFILE]` 输出到日志；修正了按秒限流导致帧数少算的问题。
- build 16/17 profiler 加固（真机实测崩过两次）：`Profiler` 只记录 owner 线程
  （客户端 profiler 与 WorldClient 共享，区块重建等线程会并发调用）；
  `endSection` 空栈保护；`clearProfiling` 同时清 `timestampList`（原来只清
  `sectionList`，两栈长度会失衡）；`profilingSection` 空值兜底。每 5 秒检查残留
  section 并打印 `[OCB-PROFILE] unbalanced profiler stack`。

### build 18 内容（本工作树）
- **无后处理时直绘屏幕**：`EntityRenderer.isDirectRender()`（无光影包、无后处理
  ShaderGroup、非 GUI 世界缓存模式）。此时 `Minecraft.runGameLoop` 不绑定主
  Framebuffer，也不做帧末全屏 blit，世界和 GUI 直接画到后备缓冲；同时跳过
  `updateCameraAndRender` 里对主 FBO 的重新绑定。GUI 打开时（Android 世界缓存从
  主 FBO 截图）仍走原路径。
- **云层几何缓存**：检查发现分支里已有 OptiFine `CloudRenderer` 显示列表缓存
  （20 tick 或颜色变化才重建），本次无需重复实现。
- **雨雪 overdraw/几何控制**：`renderRainSnow` 按相机水平朝向剔除背后的雨列
  （距离 >2 格、夹角超出视野），减少约三分之一的雨雪四边形；半透明层本身已按
  由远到近排序并由深度测试拒绝被遮挡片元，继续压 overdraw 需要改变视觉效果。

### build 19/20 内容（全量体检后的批量优化，2026-12-11）
三份并行审计（渲染包、GUI/Mod 包、世界/实体包）后按清单实施：
- **字体**：`CustomFontRenderer.wrapText/splitIntoLines` 增量测宽（原来每字符整行重测，O(n²)）；
  纹理绑定走 `GlStateManager` 缓存；去掉每字符串 `glHint`；`FontRenderer` 动态文本缓存过期 10s→1s。
- **HUD/GUI**：`ScaledResolution.get()` 每帧缓存；`drawArc/drawProgressRing` 去掉每段 `double[4]`；
  圆角矩形 `GL_POLYGON`→`GL_TRIANGLE_FAN`（GLES 包装层不用再逐次细分）；
  `GuiNewChat` 每帧清空 icon/highlight 列表、去掉 O(n²) 内层循环、用户名 replaceAll/split→字面量；
  `TextLabel` 换行结果缓存；`KeyStrokeKey` 用整数拼 ARGB；chroma 颜色 5ms 缓存；
  通知图标 `ResourceLocation` 静态化；心形闪烁事件每帧一次；药水/坐标/CPS 等 `replaceAll`→`replace` 或预编译。
- **渲染**：每个区块的 `glGetFloat(GL_MODELVIEW)` 矩阵改为常量共享（原来每走 4 格对数千区块各查一次）；
  `ClippingHelper` 复用 `ActiveRenderInfo` 当帧矩阵、viewport 不再查询 GL；
  区块绘制 VAO（build 15 起）；半透明排序去掉 `Integer` 装箱；纹理 blur/mipmap 参数缓存；
  `renderModelBrightnessColorQuads` 整个模型一次 draw；名牌 UUID/颜色/图标缓存；盔甲路径去 `String.format`；
  `VisGraph` BFS 容器复用；液体渲染 `MutableBlockPos`；区块编译线程与 builder 数在 Android 上设上限。
- **世界/实体**：`World.getWorldType` 缓存；`activeChunkSet` 改 `LongSet`（每 tick 省 289 个对象）；
  光照邻居查询 `MutableBlockPos`；`getCollidingBoundingBoxes` 世界边界提到循环外；
  实体列表 `removeAll` 大批量时改 identity set；`IteratorCache` 改线程本地；`isWet` 晴天提前返回；
  `moveEntityWithHeading` 摩擦力只查一次；`doBlockCollisions`/`pushOutOfBlocks`/寻路节点复用坐标；
  `updatePotionEffects` 事件对象复用。

### build 25/26 内容（2026-12-12）
- 告示牌文本按组件身份缓存 splitText/格式化/宽度。
- 区块重建：`isFullyOccluded` 改为每次重建先填充 18³ 不透明度快照（线程本地数组），
  每方块 6 次方块查询变 6 次数组读；AO 面计算少 4 个临时 BlockPos。
- `Chunk.getBlockState` 的 DEBUG_WORLD 判断缓存为区块字段。
- 寻路：`PathEntity.getVectorFromIndex` 增加填充式重载，`PathNavigate` 用可复用
  double[3]，路径跟随循环不再每点分配 Vec3；`PathNavigateGround` 增加坐标重载。
- 雨雪列缓存的 lightmap 值（相机低于地表时复用，高于地表时保持实时查询）。

### build 27/28 内容（2026-12-12）
- `ShaderUniform`：dirty 标记的 getter 修复（脏值更新后正确返回），sampler location 缓存。
- `WorldRenderer.State` 双缓冲复用（每帧不再分配 State 对象）。
- 圆角矩形改为 Tessellator 批量绘制。
- `FontRenderer`：`StringEvent2` 线程本地复用；`splitIntoLinesByWords` 的 `toCharArray` 提到循环外。
- `NickHiderMod`：字面量 `replace`。
- `World.getLightFor`/`setLightFor`：合并两次区块查找为一次 `chunkExists` + 一次 `provideChunk`。
- `TextureUtil`：mip 链的过滤/环绕参数整条链只设置一次（动画纹理每 tick 少大量 `glTexParameteri`）。

### build 29/30 内容（2026-12-12）
- `GlStateManager`：modelview 矩阵令牌（push/pop 精确还原，其他矩阵操作使令牌失效）。
- `RenderHelper.enableStandardItemLighting`：仅当矩阵令牌变化时重传固定管线光照参数；
  编译 display list 期间禁用该缓存。
- `RenderGlobal` 方块实体循环：光照作用域（同一矩阵下重复 enable 只上传一次）。
- HUD 合批扩展到快捷栏背景/选中框、跳跃条、经验条/坐骑血条。
- 实体渲染事件对象复用：`RenderPlayer`（SimpleEvent11/30、EntityLivingBaseDoubleEvent2/3/4）、
  `RendererLivingEntity`（EntityLivingBaseFloatEvent2）、`RenderEntityItem`、命名牌 `FloatEvent4`。
- `WorldVertexBufferUploader`：按 `VertexFormat` 缓存元素计划（usage/类型/偏移/客户端状态），
  去掉每次 draw 的 List 查找与枚举 switch。
- `OpenGlHelper.setClientActiveTexture`：跟踪当前客户端纹理单元，跳过冗余切换。

### build 31 内容（2026-12-12）
- `EntityRenderer.renderRainSnow`：每列 `getTemperatureAtHeight` 原来每帧调用两次
  （雨判断 + 雪分支），改为一次。
- `EntityRenderer.addRainParticles`：去掉每帧 `BlockPos` 分配，直接用整数坐标。

### build 32 内容（2026-12-12）
- `EntityRenderer.renderRainSnow`：环境天气的配置读取与字符串比较（`isEnabled`、
  `getStringValue().equals(...)`）提到 441 列循环外，每帧从约 900 次降为 1 次。
- 紧凑顶点格式评估（未实施）：`BLOCK` 格式 28B = 位置 12 + 颜色 4 + UV 8 + 光照 4。
  位置可改 SHORT（省 6B），但 UV 若改 SHORT，固定管线需要纹理矩阵缩放（否则 UV 越界），
  破坏面大且带宽并非当前瓶颈（Adreno 750 大缓存 + 已 VAO/VBO），收益不确定，故不做。

### build 33 内容（2026-12-12）
- `ModelRenderer`：偏移量为 0 时跳过 `translate`/反向 `translate`；旋转分支与
  `renderWithRotation` 中旋转点为 0 时同样跳过。每个模型部件每帧省 2–3 次无意义的
  `glTranslatef`（实体渲染路径）。

### build 34 内容（2026-12-12，模块系统）
- `EventBus` 事件分发改为索引循环，热路径不再分配 Iterator。
- `AbstractMod.onEnable/onDisable`：整张处理器表一次注册/注销
  （`EventBus.checkClassAll`/`removeClassAll`），不再每个处理器清空一次全局分发缓存。
- `AbstractBackgroundHudMod.formatText`：`%LABEL%` 替换按格式串/标签缓存，
  每个 HUD 元素每帧只做一次 `%VALUE%` 替换。

### build 35 内容（2026-12-12，模块 UI）
- `ModsScreen.drawBackdrop`：客户端名的正则 `split` + `toUpperCase`、logo 的
  `ResourceLocation` 全部缓存，不再每帧重建。
- 每帧 GUI 路径的 `new ScaledResolution(mc)` 改用已缓存的 `ScaledResolution.get`：
  `GuiIngame.renderGameOverlay`、`ModsScreen`、`SlotList`、`ModSettingsScreen`。

### build 36 内容（2026-12-12，模块系统）
- `KeybindSettings` 实体/方块实体距离缓存：`ConcurrentHashMap` → `IdentityHashMap`
  （只在客户端线程访问，实体本身就是身份相等）。
- 缓存默认值改为惰性求值：原来 `getOrDefault(entity, player.getDistanceToEntity(entity))`
  每帧每实体都会先算一次距离，缓存等于白做还多两次哈希操作；现在命中时不再计算距离。

### build 37 内容（2026-12-12，模块系统）
- `RenderItem`：物品渲染事件与附魔特效事件对象复用，不再每次渲染新建
  （掉落物每个可渲染 1–5 次，HUD/背包图标每次也都走这里）。

### build 38 内容（2026-12-12，实体渲染强度拉满）
- `RendererLivingEntity`：`getSwingProgress`（EntityLivingBaseFloatEvent3）、`renderName`
  （EntityLivingBaseDoubleEvent1）事件复用；图层循环改索引循环。
- `RenderFish`、`RenderTNTPrimed`：每帧事件对象复用。
- `RenderItem.handleItemStack`：两个相机变换事件、实体手持物品事件复用；
  删除两个分支里的 `translate(0,0,0)`/`rotate(0,…)`/`scale(1,1,1)` 纯空操作。

### build 39 内容（2026-12-12，顶点写入路径）
- `VertexFormat`：`getElement`/`getOffset` 增加数组镜像缓存（格式变更时失效），
  去掉顶点热路径上的 `List.get` 装箱/间接寻址。
- `WorldRenderer`：`begin()` 时快照 `vertexStride` 与偏移数组，每个顶点分量的
  `vertexCount * nextOffset + getOffset()` 变成纯数组运算；`nextVertexFormatIndex`
  的取模改为比较归零；`endVertex` 用快照的 stride。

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
9. ~~**VAO 用于区块/区域绘制**~~ ✅ build 15：每区域/每区块 VAO 缓存，GLES2 或
   `ocb-no-vao.on` 时回退到 `setupArrayPointers`。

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
