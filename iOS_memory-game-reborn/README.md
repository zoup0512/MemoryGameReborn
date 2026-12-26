# 脑力训练大师 · iOS

用 Xcode 16 或更新版本打开 `MemoryGame.xcodeproj`，选择 `MemoryGame` Scheme 和 iOS 16 以上的 iPhone 模拟器运行。真机运行时在 Signing & Capabilities 中选择开发团队，并使用团队可签名的 Bundle Identifier。工程自带图片、音效和脚本，Xcode 构建可直接使用本目录。

在本目录构建模拟器版本：

```sh
xcodebuild -project MemoryGame.xcodeproj -scheme MemoryGame -configuration Debug -destination 'generic/platform=iOS Simulator' build
```

## 客户端

- Swift 负责应用生命周期、WebKit 本地资源、音效、系统分享、钥匙串和 URLSession。WebKit 从包内 `MemoryGame/Web/index.html` 启动。
- 游戏按 Android 冲刺列表排序。规则由仓库内的 ArkTS 实现移植，并对照 Android 更新了记忆节奏、答题反馈、金币、舒尔特终点和联机随机序列。Web 模块使用 1–23 的游戏编号，服务器使用 0–22。
- 单机进度写入 Application Support 下的 `progress.json`。首次赠送 60 金币，13 款默认开放，每日轮换限免。切到后台时单机暂停。进程被回收后，下次启动按最近的冲刺检查点结算一次。
- `MemoryGame/Info.plist` 中的 `OnlineEndpoint` 默认沿用 Android 的游客地址。邮箱账号及在线资料编辑需要将其设为已部署的 `wss://域名/ws`，同源 HTTPS 提供 `/api/v2/` 接口。在线凭证保存在钥匙串。诊断日志在“我的”中手动确认上传。

## 验证

使用 Node.js 24 在本目录运行规则、资源和存档测试：

```sh
node --test tests/core.test.mjs tests/progress.test.mjs
```

首次在 iPhone 上验收时，先完成入门教学和记忆网格，切后台再恢复，结束后重启核对等级与余额。在线对战需要配套服务端，可用两台设备加入同一亲友房，核对题目、比分和回合结算。
