# 3D 2048（4×4×4）

一个在 4×4×4 立方体上玩的三维 2048 小游戏 Android APK。在经典 2048 合并规则的基础上，把棋盘扩展到三维空间，可沿 **±X / ±Y / ±Z 六个方向** 滑动合并，并用 OpenGL ES 2.0 实时渲染，可拖拽旋转视角从任意角度观察 64 个格子。

> 最低支持 Android 4.0（**minSdk = 14**），已在 Android 4.3（API 18）真机上验证可安装、启动、正常渲染。

---

## 特性

- 真正的 4×4×4 三维棋盘（64 格），六方向合并
- OpenGL ES 2.0 渲染：彩色立方体 + 方向光 + 数字纹理 billboard
- 拖拽屏幕旋转 3D 视角，任意角度可见数字
- 分数 / 最高分（自动保存）/ 重开
- 达成 2048 提示胜利（可继续挑战），无路可走判定结束
- 零第三方依赖，纯 Java 实现，APK 仅约 20 KB

---

## 环境要求

构建本项目需要：

| 工具 | 说明 |
|------|------|
| Android SDK | 需包含 `build-tools`（含 `aapt2` / `d8` / `zipalign` / `apksigner`）和 `platforms\android-36`（任意较新版本的 `android.jar` 均可，编译时链接用） |
| JDK 17 | 用于 `javac` 编译与 `keytool` 生成签名密钥 |
| Windows | 构建脚本为 `.bat`（PowerShell 5 也可直接运行） |

> 本项目**不需要 Gradle / Android Gradle Plugin**，完全用 SDK 命令行工具手工构建，因此能直接指定 `minSdk = 14`（现代 AGP 已不支持这么低的版本）。

---

## 构建

在项目根目录 `h:\2048` 下直接运行：

```bat
build.bat
```

脚本会依次执行：

1. `aapt2 link` —— 打包 Manifest 与资源，生成 `R.java`
2. 收集所有 `.java` 源码
3. `javac` —— 编译为 `.class`（`-source 1.8 -target 1.8`）
4. `d8` —— 生成 `classes.dex`（`--min-api 14`）
5. `aapt add` + `zipalign` —— 组装 APK 并对齐
6. `apksigner` —— 用自动生成的 debug 密钥签名（v1 + v2）

成功后产物为根目录下的 **`2048-3D-debug.apk`**，可直接 `adb install` 或拷贝到手机安装。

> 若 SDK / JDK 路径不同，修改 `build.bat` 顶部的 `SDK`、`BT`、`PLATFORM`、`JAVA_HOME` 四个变量即可。

---

## 项目结构

```
h:\2048\
├─ AndroidManifest.xml          # 清单：minSdk 14 / targetSdk 15 / 全屏 / 自适应旋转
├─ build.bat                    # 一键构建脚本（不依赖 Gradle）
├─ debug.keystore               # 首次构建自动生成的 debug 签名密钥
├─ 2048-3D-debug.apk            # 构建产物
├─ build\                       # 构建中间产物（classes / dex / 临时 apk）
└─ src\com\game\g20483d\
   ├─ MainActivity.java         # 界面：分数/最高分/重开/方向按钮
   ├─ GameView.java             # GLSurfaceView + 触控旋转视角
   ├─ GameRenderer.java         # GLES20 渲染器
   └─ GameLogic.java            # 4×4×4 合并核心逻辑
```

### 文件职责

- **`AndroidManifest.xml`** —— 包名 `com.game.g20483d`，`uses-sdk minSdkVersion=14`，`Theme.Black.NoTitleBar.Fullscreen` 全屏主题，`configChanges` 防止旋转重建 Activity。
- **`MainActivity.java`** —— 构建 UI：顶部分数 / 最高分 / 重开按钮，底部 6 个方向按钮（X- X+ Y- Y+ Z- Z+）及操作提示；处理按钮点击调用 `GameLogic.move()`，刷新分数，保存最高分到 `SharedPreferences`。
- **`GameView.java`** —— 继承 `GLSurfaceView`，设置 EGL Context 版本 2、16 位深度缓冲；`onTouchEvent` 把手指滑动增量传给渲染器以旋转相机。
- **`GameRenderer.java`** —— `GLSurfaceView.Renderer` 实现，负责：
  - 编译三套着色器（立方体 / 网格线 / 数字纹理）
  - 用 `Matrix.perspectiveM` + `setLookAtM` 计算投影与视图矩阵
  - 绘制 4×4×4 网格线框、带方向光的彩色方块立方体、面向相机的数字 billboard
  - 数字纹理由 `Canvas.drawText` 生成 Bitmap 后经 `GLUtils.texImage2D` 上传（已处理上下颠倒与斜视角遮挡）
- **`GameLogic.java`** —— 棋盘状态 `int[4][4][4]`，`move(dir)` 沿指定轴对每条线做「压缩 → 合并相同相邻 → 压缩」，合并后随机生成 2（10% 概率 4），`canMove()` 判负。

---

## 玩法

| 操作 | 效果 |
|------|------|
| 底部 **X- / X+ / Y- / Y+ / Z- / Z+** 按钮 | 沿对应坐标轴滑动，相同数字合并翻倍 |
| **拖拽屏幕** | 旋转 3D 视角，从任意角度观察全部 64 格 |
| **重开** 按钮 | 清空棋盘重新开始 |

- 每次有效移动后在空格随机生成一个 2 或 4
- 合成出 **2048** 即胜利（可继续挑战更高分）
- 棋盘填满且无相邻可合并时游戏结束
- 最高分自动保存，下次打开保留

---

## 技术实现要点

### 3D 渲染

- 立方体格子中心坐标映射到世界坐标 `-1.5 ~ 1.5`（`base = -1.5`），方块边长 `0.86` 留出间隙
- 方块用单 VBO（位置 + 法线）+ 索引绘制，片元着色器做 `max(dot(N, L), 0)` 漫反射 + 环境光
- 数字用 billboard：四边形顶点按相机的 right / up 向量在世界空间构造，始终面向相机；位置向相机方向偏移 `0.8`（大于方块外接球半径 `0.43×√3 ≈ 0.745`），保证斜视角不被方块自身的角遮挡
- 数字纹理：`Bitmap`(128×128) + `Canvas.drawText` 居中绘制，自动缩小字号适应长数字；因 Android Bitmap 原点在左上而 GL 纹理 `(0,0)` 在左下，上传后纹理上下颠倒，故在 billboard 的 UV 中翻转 v 分量修正

### 手工构建链路（无 Gradle）

```
AndroidManifest.xml ──aapt2 link──► base.apk + R.java
*.java ──javac──► *.class ──jar──► classes.jar ──d8 (--min-api 14)──► classes.dex
base.apk + classes.dex ──aapt add──► unsigned.apk ──zipalign──► aligned.apk ──apksigner──► 2048-3D-debug.apk
```

选择此方案的原因：用户要求 `minSdk < 18`，而现代 Android Gradle Plugin 强制 `minSdk ≥ 21`，已无法满足；直接用底层工具链可完全自由控制 `minSdk`，且避免 Gradle 版本矩阵与下载开销。

---

## 已验证

- 在 API 18（Android 4.3）真机上：安装成功、启动无闪退、OpenGL ES 2.0 正常加载、数字正立显示、斜视角数字可见、方向按钮移动生效。

## 后续可优化

- 滑动手势直接操作（当前用按钮选方向，可加入基于当前视角的滑动映射）
- 方块移动 / 合并的动画过渡
- 数字方块边缘发光或描边，提升可读性
- 应用图标与启动页
