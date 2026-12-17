# 个人训练与身体记录 App（Kotlin 原生版）需求与架构文档

> **文档用途**：可直接作为 AI 编程助手的上下文规范，用于从零搭建并分阶段实现一款纯离线、无广告、高效率的个人健身记录 Android 应用。

---

## 1. 项目定位与核心设计原则

* **定位**：个人自用的轻量级健身训练、身体围度与睡眠记录工具，兼顾**健身房单手高频打卡**与**定期导出数据给 AI 做周期复盘**。
* **视觉基调**：Material 3 深色主题默认打底（降低健身房眩光），卡片式高对比度布局，交互极简。
* **核心架构铁律（必须严格遵守）**：
  1. **计划预设与实际记录彻底解耦**：`Plan`（计划）是只读模板；当天开始训练时，将预设拷贝为独立的 `WorkoutSession`（实际记录快照）。训练中的临时加动作、换动作、加组、改重量/次数，**仅修改当次 Session，绝不污染原计划**。
  2. **纯日期驱动周期状态**：不强制版本号，计划状态完全由 `startDate`、`endDate` 与当前日期实时计算。
  3. **测量数据原子化（窄表设计）**：支持单次只测某一个部位（或只记睡眠），避免宽表大量空值，同时严格隔离“空腹/非空腹”“放松/发力/充血”状态，防止污染趋势图。

---

## 2. 技术栈建议

* **语言与 UI**：Kotlin + Jetpack Compose + Material 3
* **本地存储**：Room（SQLite + KSP）+ Jetpack DataStore（Preferences，存开关类设置）
* **序列化**：`kotlinx.serialization`（用于计划导入/导出、AI 复盘包与全量备份）
* **图表**：Vico（Compose 原生折线/柱状图）+ 自定义 Compose `Canvas`（GitHub 风格热力图）
* **架构模式**：单 Activity + MVVM / UDF（`StateFlow`），依赖注入用轻量手工 `AppContainer` 即可（无需重型框架）
* **最低/目标 SDK**：`minSdk = 26`，`targetSdk = 36+`（兼容 Android 16/17 原生 Live Updates 实时通知）

---

## 3. 功能模块与交互规范

App 采用底部 **4 Tab** 结构：`今日训练`、`计划`、`数据`、`设置`。

### 3.1 今日训练（核心高频页）
* **顶部栏**：显示当前命中计划名称、周/日切换器，以及一个**“计划说明 / 注意事项”**图标按钮（点击弹窗查看当前计划的 `desc`、RIR 规则及保护提示）。
* **智能预填重量**：生成当天 Session 时，每个无氧动作的默认重量按优先级自动填入：
  > `历史最近一次该动作的实际完成重量` > `计划预设参考重量` > `空`
* **无氧动作卡片**：
  * 头部：动作名、目标肌群、精简 `cue` 提示、右上角 `⋯` 菜单（编辑动作/一键换替补动作、删除）。
  * 组列表：每组一行 `[组号] [重量 kg] × [次数] [RIR] [✓]`。
    * 默认已带出重量与目标次数，单手点 `[✓]` 即可完成该组并**自动触发组间倒计时**。
    * 点击重量/次数弹出轻量步进器（如 `±2.5 kg`、`±1 次`），避免频繁弹全键盘。
  * 卡片底部：`+ 加一组` 按钮，支持临时多练。
* **有氧动作卡片（双模式）**：
  * 展示预设时长、坡度、速度与心率提示。
  * **模式 A（倒计时）**：点击“开始倒计时”启动后台前台服务计时，结束后自动记录时长。
  * **模式 B（手动录入）**：直接点击“录入实际数据”，填写实际时长、坡度、速度、平均心率即可打勾完成。
* **线性插入、编辑、删除与拖拽**：
  * 列表逻辑上分为“已开始/已完成（≥1 组勾选）”与“未开始（0 组勾选）”。
  * **线性插入**：点击 `+ 添加动作` 时，默认插入到**最后一个已开始动作之后（未开始区顶部）**，也可在未开始动作之间插入，支持选“无氧/有氧”。
  * **拖拽排序**：支持长按拖拽调整动作顺序。
  * **编辑与删除**：支持原地编辑动作参数或从 `alternatives` 一键替换；删除未开始动作提供 Snackbar 撤销，删除已有打卡记录的动作需二次确认。
* **当日备注**：页面底部提供轻量输入框，可顺手记录当天睡眠体感、疲劳度或关节不适。

### 3.2 计划管理（纯日期状态 + 复制即续期/微调）
* **状态自动计算**：
  * `今日 < startDate` → 未开始
  * `startDate ≤ 今日 ≤ endDate` → 进行中
  * `今日 > endDate` → 已结束
  * 保存时校验日期区间是否与已有计划重叠，重叠则提示用户确认。
* **核心操作**：
  * **导入 JSON**：支持粘贴 JSON 文本或从文件导入新计划。
  * **复制（合并续期与微调）**：点击任意计划的“复制”，深拷贝整份计划并自动将日期向后顺延一个等长周期，直接进入可视化编辑页——**无改动直接点保存 = 一键续期；微调几个动作/组数/`desc` 后保存 = 自主迭代**。
  * **可视化编辑**：支持修改计划名称、起止日期、`desc`、每日动作增删改及拖拽排序。
  * **导出 JSON**：将任意计划（含完整 `desc` 与注意事项）导出为 JSON。

### 3.3 数据与身体测量（复盘页）
顶部使用分段控件切换两个子页：**训练统计** / **身体与睡眠**。

* **训练统计**：
  * **年度训练热力图**：自定义 Canvas 绘制（类似 GitHub 贡献图），颜色深浅反映当日完成有效组数或训练类型（力量/有氧），点击格子查看当日摘要。
  * **动作进步曲线**：按动作名筛选，展示最高组重量、估算 1RM（Epley 公式）或单次容量折线图。
  * **周训练量统计**：按目标肌群汇总本周实际完成组数 vs 计划目标组数。
* **身体与睡眠**：
  * **部位概览卡片（支持单部位 3 秒速录）**：体重、腰围、臂围、胸围、前臂、大腿、小腿、**睡眠**各占一张卡片，显示最新数值、状态标签与距今天数。
  * **点哪张录哪张**：
    * 体重 / 腰围：弹出 BottomSheet，输入数值 + `空腹 / 非空腹` 切换。
    * 臂围 / 前臂 / 大腿 / 小腿：弹出左/右输入框（**仅填单侧也允许保存**）+ `放松 / 发力 / 充血` 状态胶囊。
    * 睡眠：输入睡眠时长（小时/分钟），可选填主观质量（差/一般/好）与备注。
  * **全身批量录入**：右上角提供次要入口，用于两周一次的集中围度复盘。
  * **趋势图隔离**：严格按 `(metricType, condition)` 过滤绘图（例如腰围默认仅看 `空腹` 曲线，臂围默认看 `放松` 曲线，可手动切换查看 `发力` 或 `充血`），**缺失日期不补零，直接跨过连线**；体重额外提供 7 日移动均线。

### 3.4 设置与 AI 协同导出
* **计时与提醒设置**：
  * 勾选组后自动启动组间倒计时（开/关）
  * 倒计时结束震动提醒（开/关）
  * 倒计时结束提示音（开/关）
* **AI 复盘一键导出（重点功能）**：
  * 选择时间范围（默认近 14 天或当前周期），一键生成紧凑的 **Markdown 或 JSON 复盘包**并复制到剪贴板，包含：
    1. 周期计划摘要与实际完成度（含漏训、临时加练/换动作明细）；
    2. 各力量动作每组实际 `重量 × 次数 × RIR`；
    3. 有氧实际时长、坡度、速度、心率；
    4. 体重 7 日均重变化、各围度（附日期与状态标签）变化、平均睡眠时长及当日备注。
* **全量备份与恢复**：支持一键导出/导入全量 JSON 或直接备份/恢复 Room 的 `.db` 文件。

---

## 4. 数据库表结构设计（Room）

共 **7 张核心表**：

| 表名 | 说明 | 核心字段 |
| :--- | :--- | :--- |
| `plan_cycles` | 计划周期 | `id`, `title`, `desc` (TEXT), `startDate` (ISO String), `endDate` (ISO String), `createdAt` |
| `plan_days` | 周期内每日模板 | `id`, `cycleId` (FK), `dayOfWeek` (1-7), `title`, `summary`, `isRestDay` |
| `plan_exercises` | 每日预设动作 | `id`, `planDayId` (FK), `orderIndex`, `name`, `type` (`STRENGTH`/`CARDIO`), `targetMuscle`, `targetSets`, `repRange`, `targetRir`, `defaultWeightKg`, `restSeconds`, `cardioPresetJson`, `cue`, `alternativesJson` |
| `workout_sessions` | 实际训练场次 | `id`, `date` (ISO String), `cycleId` (可空), `planDayId` (可空), `title`, `startedAt`, `finishedAt`, `note` |
| `logged_exercises` | 实际动作快照 | `id`, `sessionId` (FK), `planExerciseId` (可空), `name` (冗余存，建索引), `type`, `targetMuscle`, `orderIndex`, `isSwapped`, `note` |
| `logged_sets` | 实际每组记录 | `id`, `loggedExerciseId` (FK), `setIndex`, `isWarmup`, `weightKg`, `reps`, `rir`, `durationSec`, `inclinePct`, `speedKmh`, `avgHr`, `completed`, `completedAt` |
| `body_metrics` | 身体测量与睡眠（窄表） | `id`, `timestamp` (Epoch Millis), `metricType` (`WEIGHT`/`WAIST`/`ARM`/`CHEST`/`FOREARM`/`THIGH`/`CALF`/`SLEEP`), `side` (`NONE`/`LEFT`/`RIGHT`), `condition` (`NONE`/`FASTED`/`NON_FASTED`/`RELAXED`/`FLEXED`/`PUMPED`), `value` (Double), `quality` (可空，供睡眠用), `note` |

> **关键索引**：`logged_exercises(name)`（加速查询上次重量与动作历史曲线）、`workout_sessions(date)`、`body_metrics(metricType, timestamp)`。

---

## 5. 后台倒计时与原生实时通知方案（适配小米 Android 17）

1. **计时防漂移**：
   * 使用 `ForegroundService` 持有计时状态，内部严格基于 `SystemClock.elapsedRealtime()` 计算 `endElapsedRealtime`，绝不用 `delay(1000)` 累加。
   * 启动计时时同步向 `AlarmManager.setExactAndAllowWhileIdle` 注册到点闹钟（声明 `SCHEDULE_EXACT_ALARM`），确保息屏 Doze 模式下准时触发震动（`VibratorManager`）与提示音（受 DataStore 开关控制）。
2. **Android 16/17 原生 Live Updates（灵动岛/实况胶囊兼容）**：
   * 声明 `android.permission.POST_PROMOTED_NOTIFICATIONS`。
   * 构建标准通知（**禁止使用自定义 `RemoteViews`**，否则会被系统降级）：
     * `setOngoing(true)`
     * `setRequestPromotedOngoing(true)`（API 36+）
     * `setUsesChronometer(true)` + `setChronometerCountDown(true)` + `setWhen(endWallClockMillis)`
     * `setShortCriticalText(...)` 提供胶囊短文本
   * 抽象 `TimerNotificationAdapter` 接口：运行时检查 `canPostPromotedNotifications()`，放行则走原生实时更新胶囊，受限时自动无感降级为高优先级常驻倒计时通知，保证全机型可用。

---

## 6. 分阶段开发里程碑（建议按序交付）

* **Phase 1：MVP（可直接去健身房替代 HTML）**
  * 搭建 Room 7 张表与 Repository 层。
  * 实现计划 JSON 导入器（先导入现有训练计划）。
  * 实现“今日训练”页：自动生成当日 Session、智能带出上次重量、一键打勾、重量/次数步进微调、加组、线性插入/编辑/删除/拖拽动作、有氧倒计时与手录。
  * 实现后台倒计时 `ForegroundService` + 原生倒计时通知 + 震动/提示音开关。
* **Phase 2：测量、睡眠与 AI 复盘闭环**
  * 实现“身体与睡眠”页：单部位卡片速录、左右与状态标签（含充血）、睡眠录入、全身批量录入。
  * 实现“设置与导出”页：一键复制 AI 复盘包（Markdown/JSON）、计划 JSON 导出、全量备份恢复。
* **Phase 3：图表可视化与自主计划管理**
  * 实现“训练统计”页：自定义 Canvas 年度热力图、动作进步曲线、周肌群容量柱状图、身体围度/睡眠趋势图（带状态筛选与体重 7 日均线）。
  * 实现“计划管理”页：纯日期状态列表、一键复制顺延日期并可视化微调编辑器。