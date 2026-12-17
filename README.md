<div align="center">

# GymGo

**纯离线、无广告、专为健身房单手操作与 AI 周期复盘打造的原生 Android 健身记录应用**

![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Offline First](https://img.shields.io/badge/Offline-First-10B981)
![License](https://img.shields.io/badge/License-MIT-blue)

[下载最新版本](https://github.com/Furry-wucheng/Gym-go/releases/latest) · [核心功能](#核心功能) · [AI 复盘闭环](#ai-周期复盘闭环) · [安装与上手](#安装与上手) · [本地构建](#开发者构建与发布)

</div>

---

## 为什么做 GymGo？

- **零账号、零广告、纯离线**：所有训练记录、围度与睡眠数据只存在你自己的手机里，进地下室健身房没信号也能秒开秒记。
- **为单手高频打卡而生**：组间手抖不想打字？大号步进器、一键打勾、自动带出上次重量与组休倒计时，几秒完成记录。
- **天生适配 AI 教练工作流**：不再手动抄数据喂给大模型。一键导出结构化复盘包，让 AI 评估进度并直接生成可导入下一周期的计划 JSON。

---

## 核心功能

### 1. 今日训练 · 单手极速记录
- **双打卡模式自由切换**：在设置页可选择 **快捷打勾**（单击按计划直接打勾，长按弹窗编辑并在确认后打勾）或 **弹窗确认**（单击组数直接弹窗确认重量/次数/组休，确认后自动打勾）。
- **一体化编辑弹窗**：统一编辑「全部未完成组」或逐组微调（适合金字塔/递减组），**重量/次数**与**组间休息**在同一弹窗内通过 Tab 切换，无需反复跳转；支持步进按钮与键盘输入切换。
- **智能预填与实时同步**：生成当日训练时自动沿用上次实际完成重量；回头修正上周历史记录后，本周「上次」参考与后续尚未开始动作的预填重量会同步更新。
- **灵活应对临时变动**：支持拖拽排序、一键替换替补动作、临时加动作（自动插入未开始区顶部）与加组；底部可记录当日睡眠体感、疲劳度与关节备注。
- **有氧双模式**：支持后台倒计时自动完成，也支持手动录入实际时长、坡度、速度与平均心率。

### 2. 组间与有氧倒计时 · 息屏不漂移
- **精准不漂移**：基于系统单调时钟与前台服务计时，切后台或长时间息屏依然准时到点。
- **原生实况胶囊支持**：适配 Android 16/17 实况通知（Live Updates / 超级岛），其他系统自动降级为高优先级常驻倒计时通知。
- **内置闹钟流提示音**：结束时直接播放应用内置轻柔提示音与震动，短暂压低背景音乐而不打断播放，不依赖易被系统静默的通知铃声。

### 3. 计划管理 · 与记录严格解耦
- **改计划不污染历史**：训练计划仅作为模板，每次训练都会生成独立快照。当天临时换动作、加减组数或改重量，不会改动原计划；修改或删除旧计划也不会影响历史记录。
- **纯日期驱动周期**：无需维护版本号，根据起止日期自动判定「未开始 / 进行中 / 已结束」，保存时自动校验区间重叠。
- **一键复制顺延**：复制任意计划会自动向后顺延等长周期并进入编辑页——直接保存即续期，微调后保存即迭代。
- **内置离线动作库**：收录 140+ 常见力量与有氧动作，支持中英文模糊搜索与别名匹配。

### 4. 数据统计 · 身体围度与睡眠
- **月 / 年视图训练热力图**：默认清爽的月历视图（支持翻月与当日高亮），也可一键切换全年视图，点击任意日期查看当日训练摘要；力量组数深浅分级，纯有氧以蓝色区分。
- **动作进步曲线**：按真实日期比例绘制最高重量、估算 1RM（Epley）与单次容量趋势。
- **周肌群训练量**：对比本周实际完成组数与计划目标，支持切换「仅直接组」或「含协同肌群 +0.5」。
- **原子化围度与睡眠**：体重、腰围、臂围、胸围、前臂、大腿、小腿与睡眠各自独立卡片，3 秒速录；严格区分**空腹 / 非空腹**、**放松 / 发力 / 充血**及**左右侧**，缺失日期不补零，体重额外提供 7 日移动均线。

### 5. 数据备份与多端迁移
- **本地全量备份**：支持导出/导入全量 JSON，以及原始 SQLite `.db` 文件。
- **WebDAV 云端同步**：兼容坚果云等标准 WebDAV 服务，默认归档至 `GymGo/` 子目录（自动创建目录、不重复拼接，并提供实际路径实时预览）。

### 6. 实用体验细节
- **主题与常亮**：支持深色 / 亮色 / 跟随系统，以及「今日训练页保持屏幕常亮」。
- **可选乐刻快捷直达**：顶栏支持一键唤起乐刻「扫一扫」与「开门码」（可在设置页关闭，也可开启可选无障碍辅助在点击后 8 秒内自动直达）。

---

## AI 周期复盘闭环

```text
[1. 一键导出复盘包]  ──▶  [2. 发给任意 AI 复盘]  ──▶  [3. 复制 JSON 一键导入]
 (Markdown / JSON)          (附带格式与字段规范)          (生成下一周期新计划)
```

1. 进入 **设置 → 健身目标与 AI 背景**，填好你的长期目标、重点部位与伤病禁忌。
2. 在 **AI 复盘一键导出** 中选择时间范围（近 7/14/30 天或当前周期），一键复制到剪贴板。复盘包会自动汇总完成度、每组实际记录、单侧/插片口径、身体数据变化，并明确声明所附内容为**上一阶段的实际计划与执行记录**，同时附带 GymGo 计划 JSON 规范。
3. 将复盘包发给任意 AI，要求它给出复盘建议并输出下一周期 JSON；回到 **计划** 页粘贴导入即可开始新周期。

---

## 安装与上手

1. 前往 [Releases](https://github.com/Furry-wucheng/Gym-go/releases/latest) 下载最新的 `GymGo-v*.apk` 并在手机上安装（需 Android 8.0 及以上）。
2. 打开 App，在 **计划** 页点击加载示例计划、手动创建或粘贴导入 JSON。
3. 切回 **今日训练** 开始打卡。

---

## 隐私与权限说明

GymGo 不收集、不上传任何个人数据，无任何第三方统计或广告 SDK。所有敏感权限均为可选：

| 权限 | 用途 | 是否必需 |
| --- | --- | --- |
| 通知权限 | 显示后台常驻倒计时通知与结束提醒 | 推荐开启 |
| 实况通知（Android 16+） | 在状态栏胶囊/锁屏实况卡片持续展示倒计时 | 可选 |
| 精确闹钟 | 防止长时间息屏 Doze 导致组休提醒延迟 | 可选 |
| 震动 | 倒计时结束震动反馈 | 推荐开启 |
| 网络访问 | **仅**用于你主动点击 WebDAV 测试/上传/恢复 | 可选 |
| 无障碍服务 | **仅**用于乐刻快捷直达，平时休眠，仅在点击后 8 秒内激活 | 可选 |

---

## 开发者构建与发布

<details>
<summary>展开查看技术栈、本地编译与 GitHub Actions 签名打包说明</summary>

### 技术栈

| 类别 | 选型 |
| --- | --- |
| 语言 / 构建 | Kotlin 2.2.21 · Gradle 8.14.3 (KTS) · AGP 8.11.0 · KSP |
| UI | Jetpack Compose (BOM 2025.05.00) · Material 3 · `reorderable` 3.0.0 |
| 本地存储 | Room 2.8.5 · DataStore Preferences 1.1.7 |
| 序列化 / 网络 | `kotlinx-serialization-json` 1.9.0 · OkHttp 5.1.0 |
| SDK 范围 | `minSdk = 26` · `compileSdk = 36` · `targetSdk = 36` |

### 本地构建

1. 在仓库根目录放置 `local.properties`（配置 `sdk.dir`）。
2. 如需签名 Release 包，在根目录放置密钥库 `mykey` 并创建 `keystore.properties`（两者均已加入 `.gitignore`）：
   ```properties
   storeFile=../mykey
   storePassword=你的密码
   keyAlias=你的别名
   keyPassword=你的密码
   ```
3. 运行测试与打包：
   ```bash
   ./gradlew testDebugUnitTest
   ./gradlew assembleRelease
   ```
   产物位于 `app/build/outputs/apk/release/app-release.apk`。

### GitHub Actions 手动发版

工作流位于 [`.github/workflows/release.yml`](.github/workflows/release.yml)，支持手动 `workflow_dispatch` 触发并自动根据 `app/build.gradle.kts` 中的 `versionName` / `versionCode` 发布 Release。

在仓库 **Settings → Secrets and variables → Actions** 中配置以下 4 个 Secrets：

| Secret 名称 | 说明 |
| --- | --- |
| `KEYSTORE_BASE64` | `mykey` 的单行 Base64 字符串 |
| `KEYSTORE_PASSWORD` | `storePassword` |
| `KEY_ALIAS` | `keyAlias` |
| `KEY_PASSWORD` | `keyPassword` |

原始需求与设计文档见 [doc/app.md](doc/app.md)。

</details>

---

## 开源协议

本项目基于 [MIT License](LICENSE) 开源。
