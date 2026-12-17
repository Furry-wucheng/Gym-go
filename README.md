# GymGo

一款纯离线、面向个人日常训练的原生 Android 健身记录、身体围度与睡眠追踪应用（Kotlin + Jetpack Compose）。

> 原始需求与产品设计文档见 [doc/app.md](doc/app.md)。

## 主要特性

- **极速今日训练**：支持滑动周日期条、拖拽调整动作顺序、统一/逐组修改重量与次数、组间休息三级兜底（单组覆盖 > 动作计划 > 默认设置），长按有氧可自由编辑时长而不强制完成。
- **计划与记录严格解耦**：多周期周计划管理（支持区间重叠校验、顺延复制），修改或删除历史计划不会影响已记录的训练快照；内置 ~145 个常见离线动作库，支持模糊搜索与别名匹配。
- **实况倒计时与内置提示音**：基于 `SystemClock.elapsedRealtime()` 的无漂移前台服务计时器，适配 Android 16/17 实况通知（Live Updates / 超级岛倒计时显示）；倒计时结束采用应用内置 `AudioTrack` 合成风铃提示音（走 `USAGE_ALARM` 闹钟流，短暂压低背景音乐）与 `VibrationAttributes.USAGE_ALARM` 震动，不依赖易被系统拦截的通知通道铃声。
- **统计与身体围度**：训练热力图、按日期比例绘制的 1RM / 容量折线图、周肌群容量统计（支持仅直接组 / 含协同 +0.5）、体重 7 日均重及左右侧/状态隔离的围度与睡眠记录。
- **AI 复盘导出与 JSON 闭环**：一键复制 Markdown / JSON 周期复盘包，包含总体目标、阶段目标、身体数据变化（无变更自动去重）、单动作计划参考与单侧/插片口径，并附带当前周期完整计划 JSON 格式要求，方便让 AI 直接生成可导入 GymGo 的下一周期计划。
- **备份与迁移**：支持全量 JSON 备份/恢复、原始 SQLite `.db` 文件导入导出（自动 WAL checkpoint），以及 WebDAV 远程备份。
- **体验细节**：亮色 / 深色 / 跟随系统主题、沉浸式状态栏与导航栏、可选的乐刻「开门码 / 扫一扫」快捷入口。

## 技术栈

| 类别 | 选型 |
| --- | --- |
| 语言 / 构建 | Kotlin 2.2.21, Gradle 8.14.3 (KTS), AGP 8.11.0, KSP |
| UI | Jetpack Compose (BOM 2025.05.00), Material 3, `reorderable` 3.0.0 |
| 本地存储 | Room 2.8.5, DataStore Preferences 1.1.7 |
| 序列化 / 网络 | `kotlinx-serialization-json` 1.9.0, OkHttp 5.1.0 (仅用于可选 WebDAV) |
| SDK 范围 | `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36` |

## 本地构建与签名

1. 在仓库根目录放置 `local.properties`（配置 `sdk.dir`）。
2. 如需 Release 签名，将密钥库 `mykey` 放在根目录并创建 `keystore.properties`（两者均已加入 `.gitignore`，不会提交）：

```properties
storeFile=../mykey
storePassword=你的密码
keyAlias=你的别名
keyPassword=你的密码
```

3. 执行测试与打包：

```bash
./gradlew testDebugUnitTest
./gradlew assembleRelease
```

产物位于 `app/build/outputs/apk/release/app-release.apk`。

## GitHub Actions 手动打包

仓库已配置手动触发的签名打包工作流 [`.github/workflows/release.yml`](.github/workflows/release.yml)。

### 1. 配置 Repository Secrets

先在本地 PowerShell 将 `mykey` 转为单行 Base64（自动复制到剪贴板）：

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("mykey")) | Set-Clipboard
```

然后在 GitHub 仓库的 **Settings → Secrets and variables → Actions → New repository secret** 中添加以下 4 项：

| Secret 名称 | 说明 |
| --- | --- |
| `KEYSTORE_BASE64` | `mykey` 文件的 Base64 字符串 |
| `KEYSTORE_PASSWORD` | 密钥库密码（`storePassword`） |
| `KEY_ALIAS` | 密钥别名（`keyAlias`） |
| `KEY_PASSWORD` | 密钥密码（`keyPassword`） |

### 2. 手动触发

进入 GitHub 仓库 **Actions → Build Release APK → Run workflow**：
- 可勾选是否同时创建/更新对应版本（`v<versionName>`）的 GitHub Release。
- 完成后可在该次运行的 **Artifacts** 或 **Releases** 页面下载 `GymGo-v<versionName>.apk`。
