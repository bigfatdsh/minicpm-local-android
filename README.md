# MiniCPM Local · 安卓原生客户端

给本机跑的 **MiniCPM5-15B-A2.5B** 写的一个原生 Android 聊天客户端：极光背景、自绘气泡、
流式输出、Markdown 精简渲染、Q3/Q4 双档切换。**零第三方依赖，APK 只有 33 KB。**

> 设计目标不是"再做一个 ChatGPT 壳"，而是让一台手机上的本地模型有一个配得上它的门面：
> 离线、私密、安静、快。

---

## 特性

- **流式对话**：SSE 增量渲染，逐字出现，可随时中断
- **双档模型**：`Q3 快`（3.9 t/s）/ `Q4 稳`（3.1 t/s），点一下切换，后端自动换载
- **Markdown 精简渲染**：标题、粗体、行内代码、代码块（等宽 + 底色）
- **自绘 UI**：Canvas 绘制气泡 / 空状态 / 极光背景，无 RecyclerView、无 Compose
- **本地持久化**：会话存 `files/chat.json`，退出重进不丢
- **参数即调即用**：温度、Top-P、最大长度滑杆，写入 SharedPreferences
- **连接设置**：服务地址、API Key、系统提示词随时改
- **错误友好**：连不上 / 上下文超限 / 超时都有中文人话提示
- **长按复制**：任意消息长按复制到剪贴板

## 界面

| 区域 | 交互 |
|---|---|
| 顶部 | 状态点（绿=空闲 / 橙=生成中）、模型胶囊、＋新对话、⋯菜单 |
| 中部 | 自绘消息流，惯性滚动，流式光标闪烁 |
| 底部 | 悬浮输入条，发送键生成中变成停止键 |
| 空状态 | 呼吸光球 + 3 个建议胶囊，点一下直接开聊 |

## 后端要求

客户端只认 OpenAI 兼容接口，默认连 `http://127.0.0.1:8080/v1`。
本机部署（llama.cpp + LES 专家流式）见 `docs/BACKEND.md`。

> 注意：Android 9+ 默认禁止明文 HTTP，本项目在 manifest 里显式开启
> `usesCleartextTraffic`，仅适用于本机回环地址，请勿指向公网。

## 构建

不依赖 Gradle，纯 Android SDK：

```bash
# 需要：JDK 17、android-sdk（build-tools 34/35、platforms/android-34）、aarch64 版 aapt2
./build.sh          # 产物：build/MiniCPM.apk，并自动复制到 /sdcard/Download/DSH-Go/
```

脚本流程：`aapt2 compile/link → javac → d8 → zip classes.dex → zipalign → apksigner`。
首次构建会自签名生成 `release.jks`（口令 `minicpm5`，仅用于本地安装，发布请换自己的 keystore）。

## 目录

```
AndroidManifest.xml
res/                     图标、主题、颜色
src/ai/minicpm/app/
  MainActivity.java      界面组装、菜单、设置、参数
  ChatView.java          自绘消息流 + Markdown 精简渲染 + 惯性滚动
  AuroraView.java        极光背景动画
  Api.java               SSE 流式客户端 + 错误映射
  Store.java             设置与会话持久化
  Msg.java / Ui.java     数据模型、色板与尺寸
build.sh                 无 Gradle 构建脚本
docs/DESIGN.md           设计语言与交互规范
docs/BACKEND.md          本机 llama.cpp 部署与调优要点
```

## 路线图

- [ ] 多会话列表与重命名
- [ ] 代码块一键复制、长代码横向滚动
- [ ] 思考过程折叠显示（`reasoning_content`）
- [ ] 模型自动探测（`/v1/models`）
- [ ] 暗/亮主题切换与动态取色
- [ ] 桌面小组件：一键问一句

## 持续集成

`ci/build.yml` 是一份可用的 GitHub Actions 工作流（ubuntu + aapt2 + SDK 34 构建 APK）。
把它复制到 `.github/workflows/build.yml` 并提交即可自动出包——第一次请用网页端添加，
因为部分 PAT 没有 `workflow` 权限，命令行推送会被 GitHub 拒绝。

## 许可

MIT，见 [LICENSE](LICENSE)。
