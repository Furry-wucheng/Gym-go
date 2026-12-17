package com.gymgo.app.domain

import com.gymgo.app.data.model.AlternativeExercise
import com.gymgo.app.data.model.AppJson
import com.gymgo.app.data.model.CardioPreset
import com.gymgo.app.data.model.ExerciseType
import com.gymgo.app.data.model.PlanCycleJson
import com.gymgo.app.data.model.PlanDayJson
import com.gymgo.app.data.model.PlanExerciseJson
import kotlinx.serialization.encodeToString
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

object SamplePlanProvider {
    fun createStarterPlan(anchorDate: LocalDate = DateUtils.today()): PlanCycleJson {
        val start = anchorDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val end = start.plusWeeks(4).minusDays(1)
        return PlanCycleJson(
            title = "上/下肢四分化（4周示例）",
            desc = "目标：渐进超负荷增肌与保持体能。\n" +
                "• RIR 规则：复合动作留 1-2 次余力（RIR 1-2），孤立动作留 0-1 次余力。\n" +
                "• 热身建议：首个复合动作先做 2 组渐进热身组（不计入有效组）。\n" +
                "• 渐进原则：连续两次训练在目标次数上限且 RIR ≥ 1 时，下次加重 2.5 kg。",
            startDate = DateUtils.formatIso(start),
            endDate = DateUtils.formatIso(end),
            days = listOf(
                PlanDayJson(
                    dayOfWeek = 1,
                    title = "上肢 A（推拉平衡）",
                    summary = "胸 / 背 / 肩 / 三头",
                    exercises = listOf(
                        PlanExerciseJson(
                            name = "上斜哑铃卧推",
                            type = ExerciseType.STRENGTH.name,
                            targetMuscle = "胸",
                            targetSets = 3,
                            repRange = "8-10",
                            targetRir = "2",
                            defaultWeightKg = 22.5,
                            restSeconds = 120,
                            cue = "凳角30°，肩胛下沉收紧，下放控制2秒",
                            alternatives = listOf(
                                AlternativeExercise("史密斯上斜卧推", "胸", "8-10", 50.0, "轨道路线固定，重点找上胸拉伸"),
                                AlternativeExercise("平板杠铃卧推", "胸", "6-8", 60.0, "双脚踩稳，微起桥")
                            )
                        ),
                        PlanExerciseJson(
                            name = "高位下拉（宽握）",
                            type = ExerciseType.STRENGTH.name,
                            targetMuscle = "背阔",
                            targetSets = 3,
                            repRange = "8-12",
                            targetRir = "2",
                            defaultWeightKg = 45.0,
                            restSeconds = 120,
                            cue = "先下沉肩胛再手肘向下带至锁骨上方",
                            alternatives = listOf(
                                AlternativeExercise("引体向上", "背", "6-10", null, "避免借力甩腿"),
                                AlternativeExercise("对握高位下拉", "背", "8-12", 45.0, "更易感知背阔肌下沿")
                            )
                        ),
                        PlanExerciseJson(
                            name = "坐姿器械划船",
                            type = ExerciseType.STRENGTH.name,
                            targetMuscle = "中上背",
                            targetSets = 3,
                            repRange = "10-12",
                            targetRir = "1-2",
                            defaultWeightKg = 40.0,
                            restSeconds = 90,
                            cue = "胸贴靠垫，向后夹紧中背停顿1秒"
                        ),
                        PlanExerciseJson(
                            name = "哑铃侧平举",
                            type = ExerciseType.STRENGTH.name,
                            targetMuscle = "肩中束",
                            targetSets = 4,
                            repRange = "12-15",
                            targetRir = "1",
                            defaultWeightKg = 7.5,
                            restSeconds = 60,
                            cue = "肘微屈向两侧甩出，不要耸肩",
                            alternatives = listOf(
                                AlternativeExercise("龙门架单臂侧平举", "肩", "12-15", 5.0, "底部张力更持续")
                            )
                        ),
                        PlanExerciseJson(
                            name = "绳索下压",
                            type = ExerciseType.STRENGTH.name,
                            targetMuscle = "三头",
                            targetSets = 3,
                            repRange = "10-12",
                            targetRir = "1",
                            defaultWeightKg = 20.0,
                            restSeconds = 60,
                            cue = "大臂贴紧体侧，底部向外微掰"
                        )
                    )
                ),
                PlanDayJson(
                    dayOfWeek = 2,
                    title = "下肢 A（股四主导）",
                    summary = "股四 / 腘绳 / 小腿 / 有氧",
                    exercises = listOf(
                        PlanExerciseJson(
                            name = "哈克深蹲",
                            type = ExerciseType.STRENGTH.name,
                            targetMuscle = "股四",
                            targetSets = 3,
                            repRange = "8-10",
                            targetRir = "2",
                            defaultWeightKg = 60.0,
                            restSeconds = 150,
                            cue = "双脚略靠下，腰背紧贴靠垫，膝盖沿脚尖方向",
                            alternatives = listOf(
                                AlternativeExercise("杠铃深蹲", "腿", "6-8", 80.0, "核心吸气憋紧"),
                                AlternativeExercise("倒蹬机腿举", "腿", "10-12", 120.0, "下放至屁股不离垫")
                            )
                        ),
                        PlanExerciseJson(
                            name = "俯卧腿弯举",
                            type = ExerciseType.STRENGTH.name,
                            targetMuscle = "腘绳",
                            targetSets = 3,
                            repRange = "10-12",
                            targetRir = "1-2",
                            defaultWeightKg = 35.0,
                            restSeconds = 90,
                            cue = "髋部压实垫面，顶峰停顿1秒"
                        ),
                        PlanExerciseJson(
                            name = "坐姿腿屈伸",
                            type = ExerciseType.STRENGTH.name,
                            targetMuscle = "股四",
                            targetSets = 3,
                            repRange = "12-15",
                            targetRir = "1",
                            defaultWeightKg = 45.0,
                            restSeconds = 90,
                            cue = "控制离心下放，不要猛砸配重片"
                        ),
                        PlanExerciseJson(
                            name = "爬坡快走",
                            type = ExerciseType.CARDIO.name,
                            targetMuscle = "有氧",
                            targetSets = 1,
                            cardioPreset = CardioPreset(
                                durationSec = 1200,
                                inclinePct = 8.0,
                                speedKmh = 4.5,
                                targetHrHint = "心率 125-135 bpm（Zone 2）"
                            ),
                            cue = "尽量不扶把手，保持鼻吸口呼"
                        )
                    )
                ),
                PlanDayJson(
                    dayOfWeek = 3,
                    title = "主动恢复 / 休息",
                    summary = "拉伸与日常步数",
                    isRestDay = true
                ),
                PlanDayJson(
                    dayOfWeek = 4,
                    title = "上肢 B（肩背强化）",
                    summary = "肩 / 胸 / 背 / 二头",
                    exercises = listOf(
                        PlanExerciseJson(
                            name = "坐姿哑铃推举",
                            type = ExerciseType.STRENGTH.name,
                            targetMuscle = "肩前束",
                            targetSets = 3,
                            repRange = "8-10",
                            targetRir = "2",
                            defaultWeightKg = 17.5,
                            restSeconds = 120,
                            cue = "肘部略向前内收30°，核心收紧不顶腰"
                        ),
                        PlanExerciseJson(
                            name = "器械夹胸",
                            type = ExerciseType.STRENGTH.name,
                            targetMuscle = "胸",
                            targetSets = 3,
                            repRange = "10-12",
                            targetRir = "1",
                            defaultWeightKg = 40.0,
                            restSeconds = 90,
                            cue = "肩部保持后缩，用大臂向内夹"
                        ),
                        PlanExerciseJson(
                            name = "单臂哑铃划船",
                            type = ExerciseType.STRENGTH.name,
                            targetMuscle = "背阔",
                            targetSets = 3,
                            repRange = "10-12",
                            targetRir = "2",
                            defaultWeightKg = 22.5,
                            restSeconds = 90,
                            cue = "手肘向髋部方向划弧线拉起"
                        ),
                        PlanExerciseJson(
                            name = "上斜哑铃弯举",
                            type = ExerciseType.STRENGTH.name,
                            targetMuscle = "二头",
                            targetSets = 3,
                            repRange = "10-12",
                            targetRir = "1",
                            defaultWeightKg = 10.0,
                            restSeconds = 60,
                            cue = "大臂垂直地面固定在体侧后方"
                        ),
                        PlanExerciseJson(
                            name = "反向蝴蝶机",
                            type = ExerciseType.STRENGTH.name,
                            targetMuscle = "肩后束",
                            targetSets = 3,
                            repRange = "12-15",
                            targetRir = "1",
                            defaultWeightKg = 25.0,
                            restSeconds = 60,
                            cue = "保持肘角向外展开，不耸肩"
                        )
                    )
                ),
                PlanDayJson(
                    dayOfWeek = 5,
                    title = "下肢 B（后链主导）",
                    summary = "臀腿 / 小腿 / 核心",
                    exercises = listOf(
                        PlanExerciseJson(
                            name = "罗马尼亚硬拉（RDL）",
                            type = ExerciseType.STRENGTH.name,
                            targetMuscle = "腘绳",
                            targetSets = 3,
                            repRange = "8-10",
                            targetRir = "2",
                            defaultWeightKg = 70.0,
                            restSeconds = 150,
                            cue = "杠铃贴腿下放，屈髋向后推，感受腘绳肌拉伸"
                        ),
                        PlanExerciseJson(
                            name = "保加利亚分腿蹲",
                            type = ExerciseType.STRENGTH.name,
                            targetMuscle = "股四",
                            targetSets = 3,
                            repRange = "10-12",
                            targetRir = "2",
                            defaultWeightKg = 12.5,
                            restSeconds = 90,
                            cue = "重心落前脚掌，躯干微前倾"
                        ),
                        PlanExerciseJson(
                            name = "站姿提踵",
                            type = ExerciseType.STRENGTH.name,
                            targetMuscle = "小腿",
                            targetSets = 4,
                            repRange = "12-15",
                            targetRir = "1",
                            defaultWeightKg = 50.0,
                            restSeconds = 60,
                            cue = "底部充分拉伸停顿1秒，避免借跟腱弹力"
                        ),
                        PlanExerciseJson(
                            name = "悬垂举腿",
                            type = ExerciseType.STRENGTH.name,
                            targetMuscle = "核心",
                            targetSets = 3,
                            repRange = "10-15",
                            targetRir = "1",
                            defaultWeightKg = null,
                            restSeconds = 60,
                            cue = "骨盆后倾卷腹，而非单纯抬腿"
                        )
                    )
                ),
                PlanDayJson(
                    dayOfWeek = 6,
                    title = "低强度有氧（可选）",
                    summary = "恢复性 Zone 2 有氧",
                    exercises = listOf(
                        PlanExerciseJson(
                            name = "爬坡快走",
                            type = ExerciseType.CARDIO.name,
                            targetMuscle = "有氧",
                            targetSets = 1,
                            cardioPreset = CardioPreset(
                                durationSec = 1800,
                                inclinePct = 10.0,
                                speedKmh = 4.5,
                                targetHrHint = "心率 120-135 bpm"
                            ),
                            cue = "轻松可交谈强度，促进恢复"
                        )
                    )
                ),
                PlanDayJson(
                    dayOfWeek = 7,
                    title = "完全休息",
                    summary = "睡眠与营养补给",
                    isRestDay = true
                )
            )
        )
    }

    fun starterPlanJsonString(): String = AppJson.encodeToString(createStarterPlan())
}
