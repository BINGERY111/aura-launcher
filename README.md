# 灵枢桌面 (Aura Launcher)

基于 **Kotlin + Jetpack Compose + Material 3** 从零打造的 AI 原生 Android 旗舰桌面，支持接管默认主屏幕与默认数字助理，深度集成 DeepSeek 模型与自动化桌面整理，**零无障碍权限**。

## 核心亮点

- **零无障碍安全架构**：不申请系统无障碍服务权限，读屏仅通过 Android 官方默认数字助理机制在主动唤起时安全触发。
- **DeepSeek 智能引擎**：
  - 输入 API Base URL + API Key 自动请求 `GET /models` 并弹出全部可用模型列表。
  - 结合 DeepSeek 特性内置 5 档 **Thinking Mode 思考深度**（跟随默认 / 关闭思考极速 / 轻度思考 / 深度思考 / 极致满血），支持流式展示 `reasoning_content` 与 25 项系统 Function Calling 工具。
  - **AI 智能整理桌面**：自然语言定制布局、保留原生桌面小组件、可视化预览确认 + 自动快照一键回滚。
- **旗舰动效与个性化**：
  - 10 款炫酷动态 App 外框 + 7 款动态流光壁纸 + 相册自选与一键写入系统全局壁纸。
  - 3D 景深 / 魔方旋转翻页特效、非阻塞点击星光粒子波纹、弹簧文件夹展开与图标级联弹出动画。
  - 原生桌面小组件 (`AppWidgetHost`)、第三方图标包、指纹/面容隐私空间、通知角标与 AI 摘要。
  - 上滑原生应用搜索抽屉 + 右侧可连续上下滑动的 A–Z 字母索引条与大号字母放大气泡。
- **GitHub 远程推送更新 (OTA)**：内置 `.github/workflows/release.yml`，推送 Tag 自动打包并发布 Release，手机端一键拉取安装。

## 自动发布远程更新

```bash
git tag v1.2.0
git push origin main --tags
```

GitHub Actions 会自动编译测试并发布带 APK 附件的 Release；在手机端「灵枢桌面设置 → 手势与远程更新」填入 `用户名/仓库名` 即可接收更新。
