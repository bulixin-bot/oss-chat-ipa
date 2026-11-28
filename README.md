# OSS Chat iOS / iPadOS

OSS Chat 的 SwiftUI 客户端，支持 iPhone 和 iPad，最低 iOS 15.0。工程通过 GitHub Actions 的 macOS runner 构建 **unsigned IPA**，不上架 App Store，用户自行签名安装。

## 功能

- 登录 / 注册 OSS Server 账号
- 服务端模型列表、搜索与选择
- 云端模型：DeepSeek 官方、NVIDIA、Google Gemini、OVHcloud 免费、Pollinations 免费
- 任意 OpenAI 兼容接口：自定义 Base URL、API Key、模型 ID，可拉取模型
- 流式聊天：内置通道提交任务 + 轮询；云端通道 SSE 流式
- 深度思考、联网搜索、R1 知识库开关
- 对话历史本地保存、搜索、删除
- 界面语言 40 种（核心设置文案已本地化）；AI 回复语言 40+ 种
- 深浅色、字体大小、个性化昵称/指令/回复风格
- 用户协议、隐私政策、使用帮助

## 构建

推送到 `main` 会触发 `.github/workflows/build-ipa.yml`：

1. `macos-15` runner 安装 XcodeGen
2. `xcodegen generate` 生成 `OSSChat.xcodeproj`
3. `xcodebuild` 以 `CODE_SIGNING_ALLOWED=NO` 构建 Release 设备包
4. 打包成 `OSSChat-unsigned.ipa` 并上传 Actions artifact

也可以在 Actions 页面手动点 **Run workflow**。

## 自签安装

在 Windows 上：

1. 下载 Actions artifact `OSSChat-unsigned-ipa` 并解压得到 `OSSChat-unsigned.ipa`
2. 安装 [Sideloadly](https://sideloadly.io/) 或 AltStore
3. 连接 iPhone/iPad，选择 IPA，使用自己的 Apple ID 签名安装
4. 首次运行如提示“不受信任的开发者”，到 设置 → 通用 → VPN与设备管理 中信任证书

免费 Apple ID 签名通常 7 天过期，到期后重新签名即可。TrollStore 仅支持特定系统版本，不通用。

## 配置

- 默认服务器：`https://siliconnel.top/oss-api`（登录页“高级设置”可改，设置页不提供）
- Bundle ID：`com.mzy.osschat.ios`
- 云端模型 Key 只用于自用构建；公开分发前建议改成服务端代理
- 对话数据只保存在本机 Application Support 目录
- 登录 token 保存在 Keychain

## 目录

```
OSSChat/
  App/            App 入口和根视图
  Core/           API、模型、存储、主题、本地化
  Views/          登录、聊天、侧栏、设置、模型选择
  Resources/      Assets、协议文本
project.yml       XcodeGen 工程定义
```
