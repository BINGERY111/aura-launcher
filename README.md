<p align="center">
  <img src="docs/images/hero-banner.jpg" alt="灵枢桌面 Aura Launcher 主视觉效果示意图" width="100%" />
</p>

<h1 align="center">灵枢桌面 · Aura Launcher</h1>

<p align="center">
  <strong>AI 原生 · 零无障碍权限 · 120Hz 丝滑体验的开源 Android 智能桌面</strong>
</p>

<p align="center">
  <a href="https://github.com/BINGERY111/aura-launcher/releases/latest">
    <img src="https://img.shields.io/github/v/release/BINGERY111/aura-launcher?style=flat-square&color=56CCF2&label=Release" alt="Latest Release" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026--35)-7CF2C6?style=flat-square" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose%20%2B%20M3-9B5CFF?style=flat-square" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Accessibility-ZERO%20Permissions-10B981?style=flat-square" alt="Zero Accessibility" />
</p>

---

## 界面效果示范

> [!NOTE]
> 下方图片为基于灵枢桌面实际深色玻璃拟态与配色设计的**界面效果示意图（UI Preview）**；10 款图标外框图依据源码 `IconFrameStyle` 精确绘制为高清矢量图。

### 1. 核心桌面 · 文件夹拖出跨页 · 全部应用 A–Z 抽屉

<p align="center">
  <img src="docs/images/ui-showcase.jpg" alt="核心桌面、拖出文件夹与 A-Z 抽屉三联示意图" width="100%" />
</p>

- **清爽首屏保护区**：时钟、手电筒（实时亮/暗状态联动）、设置、下次闹钟与电量状态卡片永久保留在首页上方，AI 整理与手动拖拽绝不覆盖或移除。
- **丝滑跨页与文件夹拖出**：长按分类框内软件即以无裁剪悬浮图标浮起，碰到收纳盒边缘自动平滑淡出；拖至屏幕左右边缘自动跨页翻页，尾页右拖单次最多自动新建 1 页。
- **12 类智能分类 & A–Z 抽屉**：上滑应用抽屉内置 250+ 中英文规则的 **12 大分类**（含 AI 智能、学习阅读等），右侧完整 `A–Z #` 索引条支持点击与连续上下滑动直达。

### 2. 四格控制中心 & 第三方 AI 接管架构

<p align="center">
  <img src="docs/images/control-and-bridge.jpg" alt="四格控制中心与第三方 AI 接入架构图" width="100%" />
</p>

- **2×2 四格控制中心**：系统接管、AI 助手中心、外框与壁纸、手势与更新四大模块一屏直达。
- **开放外部 AI 接管（Muse / Gemini / 千问直连）**：零无障碍权限开放三种标准协议——
  - 深链直传：`lingshu://layout?json=...` / `lingshu://layout?b64=...` / `lingshu://organize?prompt=...` / `lingshu://action?cmd=...` / `lingshu://apps` / `lingshu://schema`
  - JSON 配置文件导入/导出 & 剪贴板一键应用（自动剥离 Markdown 代码块）
  - Android 标准 **Direct Actions**（API 29+）：`apply_layout`、`organize_desktop`、`get_installed_apps`、`get_current_layout`、`undo_layout`、`set_flashlight`

### 3. 10 款动态 / 质感 App 外框

<p align="center">
  <img src="docs/images/icon-frames.svg" alt="10 款 App 外框矢量展示" width="100%" />
</p>

---

## 核心特性总览（截至 v1.8.0）

| 模块 | 能力 |
| :--- | :--- |
| **AI 引擎（开箱即用）** | 内置来自 `dsh-our-free-model` 的 **Kilo 公共免费池**（免 Key，默认 `kilo-auto/free` + **极致满血思考 MAX**），支持实时刷新与切换模型；同时保留「自定义 API」支持 DeepSeek 官方 / 千问 / Gemini / 硅基流动等 OpenAI 兼容接口（`GET /models` 自动拉取模型 + 5 档 Thinking Mode）；并支持切换联动系统默认数字助理或第三方 AI App。 |
| **AI 智能整理 & 25 项工具** | 自然语言定制桌面布局、自动保留原生小组件与首页保护区、可视化预览 + 自动快照一键回滚。 |
| **拖拽与手势** | 长按跟手磁吸粘黏、两格间旋转、四周跑马灯闪烁、分类框碰边无黑屏拖出、左右边缘自动跨页翻页（尾页最多 +1 新页）、单次左滑同步收起键盘与全局搜索、点击空白处直退桌面。 |
| **120Hz 深度流畅优化** | 图标并发去重 + `90ms` 防抖批量刷新 + `bitmap.prepareToDraw()` GPU 预上传；抽屉/搜索关闭无意义旋转边框与文字模糊阴影；翻页与切出桌面自动暂停背景动画与轮询（`CompositionLocalProvider` 同树位零整树重建）；静态提升渐变画笔。 |
| **个性化与壁纸** | 10 款炫酷 App 外框、7 款动态流光壁纸 + 相册自选 + 一键写入系统壁纸、3D 景深 / 魔方旋转翻页、非阻塞星光点击波纹、第三方图标包（ADW/Nova/Apex）。 |
| **系统安全接管** | 默认桌面角色接管、前台 `Activity` 直启防“想要打开xxx”弹窗、实时手电筒 `TorchCallback` 状态联动、指纹/面容隐私空间、通知角标与 AI 摘要、正常 `REQUEST_DELETE_PACKAGES` 应用卸载。 |
| **自动 OTA 更新** | 内置 `BINGERY111/aura-launcher` 自动更新检测，发现新版自动在桌面弹窗下载覆盖升级；本地统一签名发布，避免签名冲突。 |

---

## 快速开始与使用

1. 前往 [**Releases 最新版本**](https://github.com/BINGERY111/aura-launcher/releases/latest) 下载 `aura-launcher-v1.8.0.apk` 安装。
2. 打开后在「设置 → 系统接管」一键设为**默认主屏幕**并开启**电池无限制**（减少退出软件回桌面延迟）。
3. **内置免费 AI 开箱即用**；如需官方 DeepSeek，可在「设置 → AI 助手中心 → 自定义 API」填入 Key。
4. **让 Muse / Gemini / 千问帮你整理桌面**：在「设置 → AI 助手中心 → 第三方 AI 接管接口」点击**「复制给 Muse 的指令」**（自动附带 `lingshu://` 协议与真实应用包名清单），发给对方即可。

### 本地编译

```bash
git clone https://github.com/BINGERY111/aura-launcher.git
cd aura-launcher
./gradlew testDebugUnitTest assembleRelease
```

---

## 隐私与安全声明

- **零无障碍服务权限**：APK `AndroidManifest.xml` 中 `BIND_ACCESSIBILITY_SERVICE` / `accessibility` 引用计数为 **`0`**。
- **密钥本地加密**：自定义 API Key 与隐私 PIN 仅通过 AndroidKeyStore（AES-256-GCM）加密存储于本机。
- **公共免费模型提示**：内置免费池直连上游公共接口（`ai-gateway.kilo.ai`），上游可能记录对话用于改进服务，**请勿发送密码、密钥或敏感个人信息**。
- **外部深链保护**：`lingshu://layout` 默认弹出确认卡片展示变更摘要后才生效；所有包名均经过真实已安装清单白名单校验，限制 512KB 载荷上限。

---

## 致谢（Acknowledgements）

- **[Ebony-Vinyl/dsh-our-free-model](https://github.com/Ebony-Vinyl/dsh-our-free-model)** — 感谢该项目整理的免密公共模型通道（Kilo 公共免费池 `https://ai-gateway.kilo.ai/api/v1`）、思考强度参数约定及隐私边界说明。
- **Kilo AI / OpenRouter / DeepSeek** — 感谢提供开放、高质量的模型网关与推理思考协议支持。
- **AI 协作开发致谢（Automated AI Co-Development）** — 本项目从架构设计、功能迭代（`v1.0.0` → `v1.8.0`）、Bug 根因定位、单元测试到 Release 自动化发布与展示图制作，均由 **Google Antigravity** 及 AI 编程助手协作完成。
- **开源生态** — 感谢 [Kotlin](https://kotlinlang.org/)、[Jetpack Compose & Material 3](https://developer.android.com/compose)、[AndroidX](https://developer.android.com/jetpack/androidx)、[OkHttp](https://square.github.io/okhttp/)、[kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization) 与 [pinyin4j](https://github.com/belerweb/pinyin4j) 等优秀开源项目。

---

<p align="center">
  如果灵枢桌面帮到了你，欢迎点一个 ⭐ Star 支持持续迭代！
</p>
