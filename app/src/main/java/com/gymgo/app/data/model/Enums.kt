package com.gymgo.app.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class ExerciseType(val label: String) {
    STRENGTH("力量"),
    CARDIO("有氧")
}

@Serializable
enum class MetricType(
    val label: String,
    val unit: String,
    val isBilateral: Boolean = false,
    val supportedConditions: List<MetricCondition>,
    val defaultCondition: MetricCondition
) {
    WEIGHT(
        label = "体重",
        unit = "kg",
        supportedConditions = listOf(MetricCondition.FASTED, MetricCondition.NON_FASTED),
        defaultCondition = MetricCondition.FASTED
    ),
    WAIST(
        label = "腰围",
        unit = "cm",
        supportedConditions = listOf(MetricCondition.FASTED, MetricCondition.NON_FASTED),
        defaultCondition = MetricCondition.FASTED
    ),
    ARM(
        label = "臂围",
        unit = "cm",
        isBilateral = true,
        supportedConditions = listOf(MetricCondition.RELAXED, MetricCondition.FLEXED, MetricCondition.PUMPED),
        defaultCondition = MetricCondition.RELAXED
    ),
    CHEST(
        label = "胸围",
        unit = "cm",
        supportedConditions = listOf(MetricCondition.RELAXED, MetricCondition.FLEXED, MetricCondition.PUMPED),
        defaultCondition = MetricCondition.RELAXED
    ),
    FOREARM(
        label = "前臂",
        unit = "cm",
        isBilateral = true,
        supportedConditions = listOf(MetricCondition.RELAXED, MetricCondition.FLEXED, MetricCondition.PUMPED),
        defaultCondition = MetricCondition.RELAXED
    ),
    THIGH(
        label = "大腿",
        unit = "cm",
        isBilateral = true,
        supportedConditions = listOf(MetricCondition.RELAXED, MetricCondition.FLEXED, MetricCondition.PUMPED),
        defaultCondition = MetricCondition.RELAXED
    ),
    CALF(
        label = "小腿",
        unit = "cm",
        isBilateral = true,
        supportedConditions = listOf(MetricCondition.RELAXED, MetricCondition.FLEXED, MetricCondition.PUMPED),
        defaultCondition = MetricCondition.RELAXED
    ),
    SLEEP(
        label = "睡眠",
        unit = "h",
        supportedConditions = listOf(MetricCondition.NONE),
        defaultCondition = MetricCondition.NONE
    );
}

@Serializable
enum class BodySide(val label: String, val shortLabel: String) {
    NONE("", ""),
    LEFT("左侧", "左"),
    RIGHT("右侧", "右")
}

@Serializable
enum class MetricCondition(val label: String) {
    NONE("默认"),
    FASTED("空腹"),
    NON_FASTED("非空腹"),
    RELAXED("放松"),
    FLEXED("发力"),
    PUMPED("充血")
}

@Serializable
enum class SleepQuality(val label: String, val score: Int) {
    POOR("差", 1),
    FAIR("一般", 2),
    GOOD("好", 3);

    companion object {
        fun fromString(raw: String?): SleepQuality? = entries.firstOrNull { it.name == raw }
    }
}

enum class PlanStatus(val label: String) {
    UPCOMING("未开始"),
    ACTIVE("进行中"),
    ENDED("已结束")
}
