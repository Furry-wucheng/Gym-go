package com.gymgo.app.domain

import com.gymgo.app.data.model.AlternativeExercise
import com.gymgo.app.data.model.CardioPreset
import com.gymgo.app.data.model.ExerciseType

enum class MuscleGroup(val label: String, val aliases: List<String> = emptyList()) {
    CHEST("胸", listOf("胸部", "胸肌", "胸大肌", "整体胸肌", "上胸", "中胸", "下胸", "胸大肌上部", "胸大肌中部")),
    LATS("背阔", listOf("背阔肌", "背", "背部", "背部宽度", "大圆肌")),
    UPPER_BACK("中上背", listOf("上背", "中背", "斜方肌", "菱形肌", "斜方肌中下部", "背部厚度", "下背", "竖脊肌")),
    FRONT_DELT("肩前束", listOf("前束", "三角肌前束", "推肩", "肩", "肩部")),
    SIDE_DELT("肩中束", listOf("中束", "三角肌中束")),
    REAR_DELT("肩后束", listOf("后束", "三角肌后束", "后三角")),
    BICEPS("二头", listOf("肱二头肌", "二头肌", "二头及肱肌", "肱肌", "肱桡肌", "手臂前侧")),
    TRICEPS("三头", listOf("肱三头肌", "三头肌", "肱三头肌长头", "三头长头", "三头外侧头", "手臂后侧")),
    FOREARM("前臂", listOf("前臂屈肌", "前臂伸肌", "小臂", "握力", "腕屈肌", "腕伸肌")),
    QUADS("股四", listOf("股四头肌", "大腿前侧", "股四头", "腿", "腿部")),
    HAMSTRINGS("腘绳", listOf("腘绳肌", "股二头肌", "大腿后侧", "后链")),
    GLUTES("臀", listOf("臀部", "臀大肌", "臀中肌", "内收肌", "髋外展", "大腿内侧")),
    CALVES("小腿", listOf("腓肠肌", "比目鱼肌", "小腿三头肌")),
    CORE("核心", listOf("腹", "腹部", "腹肌", "腹直肌", "腹斜肌", "核心肌群", "抗旋转")),
    CARDIO("有氧", listOf("心肺", "有氧运动", "体能", "中等强度", "低强度"));

    companion object {
        val strengthGroups: List<MuscleGroup> = entries.filter { it != CARDIO }

        /**
         * Normalizes a free-text muscle string (possibly separated by 、/,/，/ ) into a primary
         * standard [MuscleGroup]. Returns null if unrecognized.
         */
        fun normalizePrimary(raw: String?): MuscleGroup? {
            if (raw.isNullOrBlank()) return null
            val tokens = raw.split("、", ",", "，", "/", "·", " ")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            for (token in tokens) {
                matchToken(token)?.let { return it }
            }
            return matchToken(raw.trim())
        }

        private fun matchToken(token: String): MuscleGroup? {
            // Exact label or alias match first
            entries.firstOrNull { g ->
                g.label.equals(token, ignoreCase = true) ||
                    g.aliases.any { it.equals(token, ignoreCase = true) }
            }?.let { return it }
            // Substring fallback (prefer longer, more specific aliases first)
            val allPairs = entries.flatMap { g ->
                (listOf(g.label) + g.aliases).map { it to g }
            }.sortedByDescending { it.first.length }
            return allPairs.firstOrNull { (key, _) -> token.contains(key, ignoreCase = true) }?.second
        }
    }
}

data class LibraryExercise(
    val name: String,
    val primary: MuscleGroup,
    val secondary: List<MuscleGroup> = emptyList(),
    val type: ExerciseType = ExerciseType.STRENGTH,
    val defaultRepRange: String = "8-12",
    val defaultRestSeconds: Int = 90,
    val cue: String = "",
    val aliases: List<String> = emptyList(),
    val alternativeNames: List<String> = emptyList(),
    val cardioPreset: CardioPreset? = null
)

object ExerciseLibrary {

    val all: List<LibraryExercise> = listOf(
        // --- 胸 (CHEST) ---
        LibraryExercise("平板杠铃卧推", MuscleGroup.CHEST, listOf(MuscleGroup.TRICEPS, MuscleGroup.FRONT_DELT), defaultRepRange = "6-10", defaultRestSeconds = 180, cue = "肩胛后缩下沉，双脚踩实，下放至胸骨下沿", alternativeNames = listOf("平板哑铃卧推", "平板器械推胸")),
        LibraryExercise("平板哑铃卧推", MuscleGroup.CHEST, listOf(MuscleGroup.TRICEPS, MuscleGroup.FRONT_DELT), defaultRepRange = "8-12", defaultRestSeconds = 150, cue = "肘部略内收约45°，底部充分拉伸", alternativeNames = listOf("平板杠铃卧推", "平板器械推胸")),
        LibraryExercise("上斜杠铃卧推", MuscleGroup.CHEST, listOf(MuscleGroup.FRONT_DELT, MuscleGroup.TRICEPS), defaultRepRange = "6-10", defaultRestSeconds = 180, cue = "凳角15-30°，下放至锁骨下方", alternativeNames = listOf("上斜哑铃推胸", "史密斯上斜卧推")),
        LibraryExercise("上斜哑铃推胸", MuscleGroup.CHEST, listOf(MuscleGroup.FRONT_DELT, MuscleGroup.TRICEPS), defaultRepRange = "8-12", defaultRestSeconds = 150, cue = "凳角15-30°，肩胛下沉，控制下放", aliases = listOf("上斜哑铃卧推"), alternativeNames = listOf("低角度上斜器械推胸", "史密斯上斜卧推")),
        LibraryExercise("史密斯上斜卧推", MuscleGroup.CHEST, listOf(MuscleGroup.FRONT_DELT, MuscleGroup.TRICEPS), defaultRepRange = "8-12", defaultRestSeconds = 150, cue = "轨道固定，专注上胸发力与底部拉伸", alternativeNames = listOf("上斜哑铃推胸", "上斜杠铃卧推")),
        LibraryExercise("史密斯平板卧推", MuscleGroup.CHEST, listOf(MuscleGroup.TRICEPS, MuscleGroup.FRONT_DELT), defaultRepRange = "8-12", defaultRestSeconds = 150, cue = "保持手腕中立，均匀推起"),
        LibraryExercise("平板器械推胸", MuscleGroup.CHEST, listOf(MuscleGroup.TRICEPS, MuscleGroup.FRONT_DELT), defaultRepRange = "10-12", defaultRestSeconds = 120, cue = "调节座椅使把手对齐胸中下部", aliases = listOf("坐姿器械推胸"), alternativeNames = listOf("平板哑铃卧推", "平板杠铃卧推")),
        LibraryExercise("低角度上斜器械推胸", MuscleGroup.CHEST, listOf(MuscleGroup.FRONT_DELT, MuscleGroup.TRICEPS), defaultRepRange = "10-15", defaultRestSeconds = 120, cue = "舒适无痛幅度，专注上胸收缩", aliases = listOf("上斜器械推胸"), alternativeNames = listOf("上斜哑铃推胸")),
        LibraryExercise("下斜器械推胸", MuscleGroup.CHEST, listOf(MuscleGroup.TRICEPS), defaultRepRange = "10-12", defaultRestSeconds = 120, cue = "肩胛压实靠垫，向下前方推出"),
        LibraryExercise("蝴蝶机夹胸", MuscleGroup.CHEST, emptyList(), defaultRepRange = "12-15", defaultRestSeconds = 90, cue = "肩部后缩，用大臂向内夹，避免过度拉伸", aliases = listOf("器械夹胸", "坐姿夹胸"), alternativeNames = listOf("绳索夹胸")),
        LibraryExercise("绳索夹胸", MuscleGroup.CHEST, emptyList(), defaultRepRange = "12-15", defaultRestSeconds = 90, cue = "身体微前倾，肘角固定，顶峰停顿1秒", aliases = listOf("龙门架夹胸", "高位绳索夹胸")),
        LibraryExercise("低位绳索夹胸", MuscleGroup.CHEST, listOf(MuscleGroup.FRONT_DELT), defaultRepRange = "12-15", defaultRestSeconds = 90, cue = "由下向上斜前夹起，重点刺激上胸"),
        LibraryExercise("双杠臂屈伸（偏胸）", MuscleGroup.CHEST, listOf(MuscleGroup.TRICEPS, MuscleGroup.FRONT_DELT), defaultRepRange = "8-12", defaultRestSeconds = 150, cue = "躯干前倾，肘微外展，下放至肩舒适深度"),
        LibraryExercise("俯卧撑", MuscleGroup.CHEST, listOf(MuscleGroup.TRICEPS, MuscleGroup.FRONT_DELT), defaultRepRange = "10-20", defaultRestSeconds = 90, cue = "核心收紧，身体成一条直线"),
        LibraryExercise("哑铃平板飞鸟", MuscleGroup.CHEST, emptyList(), defaultRepRange = "12-15", defaultRestSeconds = 90, cue = "肘微屈固定，下放至胸肌充分拉伸", aliases = listOf("哑铃飞鸟", "平板飞鸟")),
        LibraryExercise("上斜哑铃飞鸟", MuscleGroup.CHEST, listOf(MuscleGroup.FRONT_DELT), defaultRepRange = "12-15", defaultRestSeconds = 90, cue = "凳角15-30°，专注上胸外沿拉伸", aliases = listOf("上斜飞鸟")),
        LibraryExercise("悍马机上斜推胸", MuscleGroup.CHEST, listOf(MuscleGroup.FRONT_DELT, MuscleGroup.TRICEPS), defaultRepRange = "8-12", defaultRestSeconds = 120, cue = "分动轨道更贴合肩部发力", aliases = listOf("分动上斜推胸", "悍马推胸")),
        LibraryExercise("悍马机平板推胸", MuscleGroup.CHEST, listOf(MuscleGroup.TRICEPS, MuscleGroup.FRONT_DELT), defaultRepRange = "8-12", defaultRestSeconds = 120, cue = "双手独立发力，避免左右代偿", aliases = listOf("分动平板推胸")),
        LibraryExercise("龙门架推胸", MuscleGroup.CHEST, listOf(MuscleGroup.TRICEPS, MuscleGroup.FRONT_DELT), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "站姿微前倾，阻力全程持续", aliases = listOf("绳索推胸")),
        LibraryExercise("龙门架大飞鸟", MuscleGroup.CHEST, emptyList(), defaultRepRange = "12-15", defaultRestSeconds = 90, cue = "高位绳索向下前方弧线夹胸", aliases = listOf("大飞鸟", "小飞鸟", "高位夹胸")),
        LibraryExercise("下斜杠铃卧推", MuscleGroup.CHEST, listOf(MuscleGroup.TRICEPS), defaultRepRange = "8-12", defaultRestSeconds = 150, cue = "下放至胸肌下沿，注意保护架"),

        // --- 背阔 (LATS) ---
        LibraryExercise("高位下拉", MuscleGroup.LATS, listOf(MuscleGroup.BICEPS, MuscleGroup.REAR_DELT), defaultRepRange = "8-12", defaultRestSeconds = 150, cue = "先下沉肩胛再手肘向下带至锁骨上方", aliases = listOf("高位下拉（宽握）", "宽握高位下拉"), alternativeNames = listOf("引体向上", "辅助引体向上", "对握高位下拉")),
        LibraryExercise("对握高位下拉", MuscleGroup.LATS, listOf(MuscleGroup.BICEPS), defaultRepRange = "8-12", defaultRestSeconds = 120, cue = "手肘沿体前向下拉，更易感知背阔肌", alternativeNames = listOf("高位下拉", "窄握高位下拉")),
        LibraryExercise("反握高位下拉", MuscleGroup.LATS, listOf(MuscleGroup.BICEPS), defaultRepRange = "8-12", defaultRestSeconds = 120, cue = "肩宽反握，手肘夹紧体侧下拉"),
        LibraryExercise("引体向上", MuscleGroup.LATS, listOf(MuscleGroup.BICEPS, MuscleGroup.UPPER_BACK), defaultRepRange = "6-10", defaultRestSeconds = 180, cue = "避免借力甩腿，底部充分伸展", alternativeNames = listOf("辅助引体向上", "高位下拉")),
        LibraryExercise("辅助引体向上", MuscleGroup.LATS, listOf(MuscleGroup.BICEPS, MuscleGroup.UPPER_BACK), defaultRepRange = "8-12", defaultRestSeconds = 150, cue = "控制下放速度，胸口向横杠靠近", alternativeNames = listOf("高位下拉", "引体向上")),
        LibraryExercise("单臂绳索下拉", MuscleGroup.LATS, listOf(MuscleGroup.BICEPS), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "身体微向拉力侧倾，手肘向髋部收紧"),
        LibraryExercise("单臂哑铃划船", MuscleGroup.LATS, listOf(MuscleGroup.BICEPS, MuscleGroup.UPPER_BACK), defaultRepRange = "10-12", defaultRestSeconds = 90, cue = "手肘向髋部方向划弧线拉起", alternativeNames = listOf("胸托划船", "窄距坐姿划船")),
        LibraryExercise("直臂绳索下拉", MuscleGroup.LATS, emptyList(), defaultRepRange = "12-15", defaultRestSeconds = 90, cue = "肘微屈固定，用背阔肌带动手臂下压至大腿前", aliases = listOf("直臂下压")),
        LibraryExercise("器械下拉（悍马）", MuscleGroup.LATS, listOf(MuscleGroup.BICEPS), defaultRepRange = "8-12", defaultRestSeconds = 120, cue = "固定轨道，顶部允许肩胛自然上提", aliases = listOf("悍马下拉", "悍马高位下拉", "器械高位下拉")),
        LibraryExercise("窄握高位下拉", MuscleGroup.LATS, listOf(MuscleGroup.BICEPS), defaultRepRange = "8-12", defaultRestSeconds = 120, cue = "V把抓握，手肘夹紧体侧拉向胸口", aliases = listOf("V把高位下拉")),
        LibraryExercise("直臂下拉（V把/直杆）", MuscleGroup.LATS, emptyList(), defaultRepRange = "12-15", defaultRestSeconds = 90, cue = "俯身微屈髋，用背阔肌压向大腿", aliases = listOf("龙门架直臂下拉", "直杆直臂下拉")),
        LibraryExercise("仰卧哑铃直臂上拉", MuscleGroup.LATS, listOf(MuscleGroup.CHEST), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "胸椎贴凳，肘微屈，感受背阔肌拉伸", aliases = listOf("哑铃仰卧上拉")),

        // --- 中上背 (UPPER_BACK) ---
        LibraryExercise("胸托划船", MuscleGroup.UPPER_BACK, listOf(MuscleGroup.LATS, MuscleGroup.BICEPS, MuscleGroup.REAR_DELT), defaultRepRange = "8-12", defaultRestSeconds = 150, cue = "胸部贴垫，肘沿舒适轨迹向后，控制回程", aliases = listOf("胸托T杠划船"), alternativeNames = listOf("坐姿器械划船", "杠铃划船")),
        LibraryExercise("坐姿器械划船", MuscleGroup.UPPER_BACK, listOf(MuscleGroup.LATS, MuscleGroup.BICEPS, MuscleGroup.REAR_DELT), defaultRepRange = "10-12", defaultRestSeconds = 120, cue = "胸贴靠垫，向后夹紧中背停顿1秒", aliases = listOf("器械划船"), alternativeNames = listOf("胸托划船", "窄距坐姿划船")),
        LibraryExercise("窄距坐姿划船", MuscleGroup.UPPER_BACK, listOf(MuscleGroup.LATS, MuscleGroup.BICEPS), defaultRepRange = "10-15", defaultRestSeconds = 120, cue = "腰背挺直，手肘贴近躯干拉向腹部", aliases = listOf("坐姿绳索划船"), alternativeNames = listOf("坐姿器械划船", "胸托划船")),
        LibraryExercise("宽握坐姿绳索划船", MuscleGroup.UPPER_BACK, listOf(MuscleGroup.REAR_DELT, MuscleGroup.BICEPS), defaultRepRange = "10-12", defaultRestSeconds = 120, cue = "肘略外展，拉向胸骨下沿强化菱形肌与中斜方"),
        LibraryExercise("杠铃划船", MuscleGroup.UPPER_BACK, listOf(MuscleGroup.LATS, MuscleGroup.BICEPS, MuscleGroup.HAMSTRINGS), defaultRepRange = "6-10", defaultRestSeconds = 180, cue = "髋部屈曲约45°，保持脊柱中立", alternativeNames = listOf("胸托划船", "T杠划船")),
        LibraryExercise("T杠划船", MuscleGroup.UPPER_BACK, listOf(MuscleGroup.LATS, MuscleGroup.BICEPS), defaultRepRange = "8-12", defaultRestSeconds = 150, cue = "核心收紧，顶峰挤压肩胛骨"),
        LibraryExercise("哑铃耸肩", MuscleGroup.UPPER_BACK, listOf(MuscleGroup.FOREARM), defaultRepRange = "12-15", defaultRestSeconds = 90, cue = "竖直向上提肩，顶峰停顿1秒，不要绕肩"),
        LibraryExercise("杠铃耸肩", MuscleGroup.UPPER_BACK, listOf(MuscleGroup.FOREARM), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "使用助力带可专注斜方肌"),
        LibraryExercise("山羊挺身（罗马椅）", MuscleGroup.UPPER_BACK, listOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS), defaultRepRange = "12-15", defaultRestSeconds = 90, cue = "起身至身体呈直线即可，避免过度反弓腰"),
        LibraryExercise("悍马机划船", MuscleGroup.UPPER_BACK, listOf(MuscleGroup.LATS, MuscleGroup.BICEPS), defaultRepRange = "8-12", defaultRestSeconds = 120, cue = "胸贴靠垫，分动单臂或双臂拉起", aliases = listOf("分动划船")),
        LibraryExercise("潘德雷划船", MuscleGroup.UPPER_BACK, listOf(MuscleGroup.LATS, MuscleGroup.BICEPS), defaultRepRange = "6-8", defaultRestSeconds = 180, cue = "每次从地面静止爆发拉起，躯干接近水平"),
        LibraryExercise("俯身哑铃划船", MuscleGroup.UPPER_BACK, listOf(MuscleGroup.LATS, MuscleGroup.BICEPS), defaultRepRange = "10-12", defaultRestSeconds = 90, cue = "屈髋俯身，双手同步拉向髋部"),
        LibraryExercise("单臂绳索划船", MuscleGroup.UPPER_BACK, listOf(MuscleGroup.LATS, MuscleGroup.BICEPS), defaultRepRange = "10-15/侧", defaultRestSeconds = 90, cue = "坐姿或站姿单臂拉向腰侧，核心抗旋转"),

        // --- 肩前束 (FRONT_DELT) ---
        LibraryExercise("站姿杠铃推肩", MuscleGroup.FRONT_DELT, listOf(MuscleGroup.TRICEPS, MuscleGroup.SIDE_DELT), defaultRepRange = "6-10", defaultRestSeconds = 180, cue = "收紧核心与臀部，避免过度后仰", aliases = listOf("杠铃推举", "站姿推举"), alternativeNames = listOf("坐姿哑铃推举", "中立握器械推肩")),
        LibraryExercise("坐姿哑铃推举", MuscleGroup.FRONT_DELT, listOf(MuscleGroup.TRICEPS, MuscleGroup.SIDE_DELT), defaultRepRange = "8-12", defaultRestSeconds = 150, cue = "肘部略向前内收30°，核心收紧不顶腰", aliases = listOf("坐姿哑铃推肩"), alternativeNames = listOf("器械推肩", "站姿杠铃推肩")),
        LibraryExercise("器械推肩", MuscleGroup.FRONT_DELT, listOf(MuscleGroup.TRICEPS, MuscleGroup.SIDE_DELT), defaultRepRange = "8-12", defaultRestSeconds = 120, cue = "轨道稳定，下放至耳垂高度", aliases = listOf("中立握器械推肩", "坐姿器械推肩"), alternativeNames = listOf("坐姿哑铃推举")),
        LibraryExercise("史密斯坐姿推肩", MuscleGroup.FRONT_DELT, listOf(MuscleGroup.TRICEPS, MuscleGroup.SIDE_DELT), defaultRepRange = "8-12", defaultRestSeconds = 150, cue = "下放至下巴/锁骨上方，肩部无痛为准"),
        LibraryExercise("阿诺德推举", MuscleGroup.FRONT_DELT, listOf(MuscleGroup.SIDE_DELT, MuscleGroup.TRICEPS), defaultRepRange = "10-12", defaultRestSeconds = 120, cue = "推起时平滑旋腕，全程控制"),
        LibraryExercise("哑铃前平举", MuscleGroup.FRONT_DELT, emptyList(), defaultRepRange = "12-15", defaultRestSeconds = 60, cue = "抬至与肩同高，避免借腰甩动"),
        LibraryExercise("绳索前平举", MuscleGroup.FRONT_DELT, emptyList(), defaultRepRange = "12-15", defaultRestSeconds = 60, cue = "低位滑轮，保持手腕中立"),
        LibraryExercise("杠铃片前平举", MuscleGroup.FRONT_DELT, emptyList(), defaultRepRange = "12-15", defaultRestSeconds = 60, cue = "双手握片3点/9点位，平稳抬起"),

        // --- 肩中束 (SIDE_DELT) ---
        LibraryExercise("哑铃侧平举", MuscleGroup.SIDE_DELT, emptyList(), defaultRepRange = "12-20", defaultRestSeconds = 90, cue = "肘微屈沿肩胛平面略向前抬出，不要耸肩", alternativeNames = listOf("单臂绳索侧平举", "器械侧平举")),
        LibraryExercise("单臂绳索侧平举", MuscleGroup.SIDE_DELT, emptyList(), defaultRepRange = "12-20/侧", defaultRestSeconds = 90, cue = "滑轮置于手腕高度，底部张力更持续", aliases = listOf("绳索侧平举", "龙门架单臂侧平举"), alternativeNames = listOf("绳索Y字侧平举", "器械侧平举", "哑铃侧平举")),
        LibraryExercise("绳索Y字侧平举", MuscleGroup.SIDE_DELT, emptyList(), defaultRepRange = "12-20", defaultRestSeconds = 90, cue = "沿肩胛平面（略前倾约30°）抬至略高于肩水平，不耸肩、控制离心", alternativeNames = listOf("单臂绳索侧平举", "器械侧平举", "哑铃侧平举")),
        LibraryExercise("器械侧平举", MuscleGroup.SIDE_DELT, emptyList(), defaultRepRange = "12-20", defaultRestSeconds = 90, cue = "用肘部外顶靠垫，控制下放速度", alternativeNames = listOf("单臂绳索侧平举", "哑铃侧平举")),
        LibraryExercise("宽握杠铃提拉", MuscleGroup.SIDE_DELT, listOf(MuscleGroup.UPPER_BACK, MuscleGroup.BICEPS), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "宽握提至胸口高度即可，肩痛者改侧平举"),

        // --- 肩后束 (REAR_DELT) ---
        LibraryExercise("反向蝴蝶机", MuscleGroup.REAR_DELT, listOf(MuscleGroup.UPPER_BACK), defaultRepRange = "12-20", defaultRestSeconds = 90, cue = "保持肘角，向外展开而非夹肩胛，不耸肩", aliases = listOf("蝴蝶机反向飞鸟"), alternativeNames = listOf("绳索反向飞鸟", "面拉")),
        LibraryExercise("绳索反向飞鸟", MuscleGroup.REAR_DELT, listOf(MuscleGroup.UPPER_BACK), defaultRepRange = "12-20", defaultRestSeconds = 90, cue = "交叉抓握无把手绳索，沿斜后方拉展", alternativeNames = listOf("反向蝴蝶机", "面拉")),
        LibraryExercise("面拉", MuscleGroup.REAR_DELT, listOf(MuscleGroup.UPPER_BACK), defaultRepRange = "12-15", defaultRestSeconds = 90, cue = "双头绳拉向额头，同时外旋双手", aliases = listOf("绳索面拉")),
        LibraryExercise("俯身哑铃反向飞鸟", MuscleGroup.REAR_DELT, listOf(MuscleGroup.UPPER_BACK), defaultRepRange = "12-20", defaultRestSeconds = 90, cue = "躯干接近水平，用后束带动手臂展开"),
        LibraryExercise("坐姿上斜反向飞鸟", MuscleGroup.REAR_DELT, listOf(MuscleGroup.UPPER_BACK), defaultRepRange = "12-20", defaultRestSeconds = 90, cue = "胸靠30°斜凳减少下背借力", aliases = listOf("胸托反向飞鸟")),
        LibraryExercise("哑铃蜘蛛弯举", MuscleGroup.BICEPS, emptyList(), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "胸靠45°斜凳，大臂垂直下垂，顶峰收缩强", aliases = listOf("蜘蛛弯举")),
        LibraryExercise("牧师凳器械弯举", MuscleGroup.BICEPS, emptyList(), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "大臂贴实护垫，控制离心下放", aliases = listOf("坐姿牧师凳弯举")),
        LibraryExercise("绳索直杆弯举", MuscleGroup.BICEPS, listOf(MuscleGroup.FOREARM), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "低位直杆，全程保持张力", aliases = listOf("直杆绳索弯举")),
        LibraryExercise("绳索后拉弯举", MuscleGroup.BICEPS, emptyList(), defaultRepRange = "10-15/侧", defaultRestSeconds = 90, cue = "背对龙门架单臂拉起，长肌节充分拉伸"),
        LibraryExercise("龙门架双臂高位弯举", MuscleGroup.BICEPS, emptyList(), defaultRepRange = "12-15", defaultRestSeconds = 60, cue = "大臂平行地面，向耳侧弯举"),

        // --- 二头与肱肌 (BICEPS) ---
        LibraryExercise("EZ杠牧师凳弯举", MuscleGroup.BICEPS, listOf(MuscleGroup.FOREARM), defaultRepRange = "8-12", defaultRestSeconds = 120, cue = "控制底部离心，不强行疼痛伸直", alternativeNames = listOf("器械弯举", "绳索弯举")),
        LibraryExercise("EZ杠站姿弯举", MuscleGroup.BICEPS, listOf(MuscleGroup.FOREARM), defaultRepRange = "8-12", defaultRestSeconds = 120, cue = "大臂贴紧体侧，避免借助腰部晃动", aliases = listOf("EZ杠弯举", "曲杆杠铃弯举")),
        LibraryExercise("杠铃弯举", MuscleGroup.BICEPS, listOf(MuscleGroup.FOREARM), defaultRepRange = "8-12", defaultRestSeconds = 120, cue = "握距与肩同宽，顶峰挤压1秒"),
        LibraryExercise("上斜哑铃弯举", MuscleGroup.BICEPS, emptyList(), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "凳角45°，大臂垂直地面固定在体侧后方", alternativeNames = listOf("哑铃交替弯举", "贝叶斯绳索弯举")),
        LibraryExercise("哑铃交替弯举", MuscleGroup.BICEPS, emptyList(), defaultRepRange = "10-12/侧", defaultRestSeconds = 90, cue = "弯举时同步外旋手腕"),
        LibraryExercise("交替哑铃锤式弯举", MuscleGroup.BICEPS, listOf(MuscleGroup.FOREARM), defaultRepRange = "10-15/侧", defaultRestSeconds = 90, cue = "手腕中立，重点刺激肱肌与肱桡肌", aliases = listOf("哑铃锤式弯举", "锤式弯举"), alternativeNames = listOf("绳索锤式弯举")),
        LibraryExercise("绳索锤式弯举", MuscleGroup.BICEPS, listOf(MuscleGroup.FOREARM), defaultRepRange = "12-15", defaultRestSeconds = 90, cue = "使用双头绳，底部保持持续张力"),
        LibraryExercise("器械弯举", MuscleGroup.BICEPS, emptyList(), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "肘部对齐转轴，全程均匀发力"),
        LibraryExercise("绳索弯举", MuscleGroup.BICEPS, emptyList(), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "大臂固定，控制离心回放"),
        LibraryExercise("贝叶斯绳索弯举", MuscleGroup.BICEPS, emptyList(), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "背对龙门架，在长肌节位置充分拉伸二头"),
        LibraryExercise("哑铃集中弯举", MuscleGroup.BICEPS, emptyList(), defaultRepRange = "10-15/侧", defaultRestSeconds = 60, cue = "肘抵大腿内侧，孤立收缩"),

        // --- 三头 (TRICEPS) ---
        LibraryExercise("绳索过顶臂屈伸", MuscleGroup.TRICEPS, emptyList(), defaultRepRange = "10-15", defaultRestSeconds = 120, cue = "上臂稳定，重点拉伸三头长头；肩痛改下压", aliases = listOf("过顶绳索臂屈伸"), alternativeNames = listOf("哑铃过顶臂屈伸", "直杆绳索下压")),
        LibraryExercise("直杆绳索下压", MuscleGroup.TRICEPS, emptyList(), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "肘部贴紧躯干，不要用体重压下", alternativeNames = listOf("绳索下压", "V把绳索下压")),
        LibraryExercise("绳索下压", MuscleGroup.TRICEPS, emptyList(), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "使用双头绳，底部向外微掰", aliases = listOf("双头绳下压"), alternativeNames = listOf("直杆绳索下压")),
        LibraryExercise("V把绳索下压", MuscleGroup.TRICEPS, emptyList(), defaultRepRange = "10-12", defaultRestSeconds = 90, cue = "手腕自然中立，便于上重量"),
        LibraryExercise("哑铃过顶臂屈伸", MuscleGroup.TRICEPS, emptyList(), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "双手托举或单臂，控制底部拉伸"),
        LibraryExercise("仰卧EZ杠臂屈伸", MuscleGroup.TRICEPS, emptyList(), defaultRepRange = "8-12", defaultRestSeconds = 120, cue = "下放至头顶后方以更好拉伸长头，保护肘部", aliases = listOf("碎颅者")),
        LibraryExercise("窄距杠铃卧推", MuscleGroup.TRICEPS, listOf(MuscleGroup.CHEST, MuscleGroup.FRONT_DELT), defaultRepRange = "6-10", defaultRestSeconds = 150, cue = "握距略窄于肩，肘贴近躯干"),
        LibraryExercise("单臂绳索臂屈伸", MuscleGroup.TRICEPS, emptyList(), defaultRepRange = "12-15/侧", defaultRestSeconds = 60, cue = "无把手直拉，手腕中立"),
        LibraryExercise("器械臂屈伸", MuscleGroup.TRICEPS, emptyList(), defaultRepRange = "10-12", defaultRestSeconds = 90, cue = "躯干直立，专注肘关节伸展"),
        LibraryExercise("双杠臂屈伸（偏三头）", MuscleGroup.TRICEPS, listOf(MuscleGroup.CHEST), defaultRepRange = "8-12", defaultRestSeconds = 120, cue = "躯干尽量保持竖直，肘贴近体侧", aliases = listOf("双杠臂屈伸")),
        LibraryExercise("单臂绳索过顶臂屈伸", MuscleGroup.TRICEPS, emptyList(), defaultRepRange = "10-15/侧", defaultRestSeconds = 90, cue = "单臂过顶，纠正左右不平衡"),
        LibraryExercise("哑铃颈后臂屈伸", MuscleGroup.TRICEPS, emptyList(), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "双手托举哑铃，肘尽量朝前", aliases = listOf("颈后臂屈伸")),

        // --- 前臂 (FOREARM) ---
        LibraryExercise("反向腕弯举", MuscleGroup.FOREARM, emptyList(), defaultRepRange = "15-20", defaultRestSeconds = 60, cue = "轻重量，前臂有支撑，只在腕关节活动", alternativeNames = listOf("EZ杠反握弯举")),
        LibraryExercise("坐姿腕屈举", MuscleGroup.FOREARM, emptyList(), defaultRepRange = "15-20", defaultRestSeconds = 60, cue = "前臂平放凳面或大腿，底部可略微滚动指尖", aliases = listOf("腕弯举", "正握腕屈举")),
        LibraryExercise("EZ杠反握弯举", MuscleGroup.FOREARM, listOf(MuscleGroup.BICEPS), defaultRepRange = "12-15", defaultRestSeconds = 60, cue = "兼顾前臂伸肌与肱桡肌"),
        LibraryExercise("农夫行走", MuscleGroup.FOREARM, listOf(MuscleGroup.UPPER_BACK, MuscleGroup.CORE), defaultRepRange = "30-45秒", defaultRestSeconds = 90, cue = "挺胸沉肩，核心收紧匀速行走"),

        // --- 股四 (QUADS) ---
        LibraryExercise("杠铃深蹲", MuscleGroup.QUADS, listOf(MuscleGroup.GLUTES, MuscleGroup.CORE), defaultRepRange = "6-10", defaultRestSeconds = 180, cue = "核心吸气憋紧，膝盖沿脚尖方向，无痛深度", alternativeNames = listOf("哈克深蹲", "腿举")),
        LibraryExercise("哈克深蹲", MuscleGroup.QUADS, listOf(MuscleGroup.GLUTES), defaultRepRange = "8-12", defaultRestSeconds = 150, cue = "双脚略靠下，腰背紧贴靠垫", alternativeNames = listOf("杠铃深蹲", "腿举")),
        LibraryExercise("腿举", MuscleGroup.QUADS, listOf(MuscleGroup.GLUTES), defaultRepRange = "10-15", defaultRestSeconds = 150, cue = "控制下放，臀部贴垫不卷起", aliases = listOf("倒蹬机腿举", "斜躺腿举"), alternativeNames = listOf("哈克深蹲", "腿屈伸")),
        LibraryExercise("坐姿腿屈伸", MuscleGroup.QUADS, emptyList(), defaultRepRange = "12-15", defaultRestSeconds = 90, cue = "不甩动，顶部停顿控制离心", aliases = listOf("腿屈伸"), alternativeNames = listOf("单腿腿屈伸")),
        LibraryExercise("单腿腿屈伸", MuscleGroup.QUADS, emptyList(), defaultRepRange = "12-15/侧", defaultRestSeconds = 60, cue = "纠正左右力量不平衡"),
        LibraryExercise("保加利亚分腿蹲", MuscleGroup.QUADS, listOf(MuscleGroup.GLUTES), defaultRepRange = "10-12/侧", defaultRestSeconds = 120, cue = "重心落前脚掌，躯干略直立偏股四，前倾偏臀"),
        LibraryExercise("史密斯深蹲", MuscleGroup.QUADS, listOf(MuscleGroup.GLUTES), defaultRepRange = "8-12", defaultRestSeconds = 150, cue = "双脚略向前站，下放稳定控制"),
        LibraryExercise("高脚杯深蹲", MuscleGroup.QUADS, listOf(MuscleGroup.GLUTES, MuscleGroup.CORE), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "双手托哑铃于胸前，保持躯干直立"),
        LibraryExercise("哑铃箭步蹲", MuscleGroup.QUADS, listOf(MuscleGroup.GLUTES), defaultRepRange = "10-12/侧", defaultRestSeconds = 90, cue = "步幅适中，前膝不过度内扣"),
        LibraryExercise("钟摆深蹲", MuscleGroup.QUADS, listOf(MuscleGroup.GLUTES), defaultRepRange = "8-12", defaultRestSeconds = 150, cue = "股四孤立刺激强，底部充分屈膝"),
        LibraryExercise("杠铃前蹲", MuscleGroup.QUADS, listOf(MuscleGroup.GLUTES, MuscleGroup.CORE), defaultRepRange = "6-10", defaultRestSeconds = 180, cue = "杠铃置三角肌前束，躯干更竖直，偏股四"),
        LibraryExercise("相扑硬拉", MuscleGroup.GLUTES, listOf(MuscleGroup.HAMSTRINGS, MuscleGroup.QUADS), defaultRepRange = "5-8", defaultRestSeconds = 210, cue = "宽站距脚尖外展，髋更接近杠铃"),
        LibraryExercise("六角杠硬拉", MuscleGroup.QUADS, listOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.UPPER_BACK), defaultRepRange = "6-10", defaultRestSeconds = 180, cue = "中立握对腰背更友好", aliases = listOf("环形杠硬拉")),
        LibraryExercise("腿举机直膝提踵", MuscleGroup.CALVES, emptyList(), defaultRepRange = "12-20", defaultRestSeconds = 90, cue = "膝接近伸直不锁死，底部停1秒"),
        LibraryExercise("绳索腕屈举", MuscleGroup.FOREARM, emptyList(), defaultRepRange = "12-20", defaultRestSeconds = 60, cue = "低位滑轮直杆，保持前臂稳定"),
        LibraryExercise("器械卷腹", MuscleGroup.CORE, emptyList(), defaultRepRange = "12-20", defaultRestSeconds = 60, cue = "调节座椅对齐胸椎，避免借手臂下拉", aliases = listOf("卷腹机")),
        LibraryExercise("悬垂屈膝", MuscleGroup.CORE, emptyList(), defaultRepRange = "12-20", defaultRestSeconds = 60, cue = "卷起骨盆向胸口靠近"),

        // --- 腘绳 (HAMSTRINGS) ---
        LibraryExercise("罗马尼亚硬拉（RDL）", MuscleGroup.HAMSTRINGS, listOf(MuscleGroup.GLUTES, MuscleGroup.UPPER_BACK), defaultRepRange = "8-12", defaultRestSeconds = 180, cue = "髋向后推，膝微屈，背部中立，不追求触地", aliases = listOf("RDL", "杠铃罗马尼亚硬拉"), alternativeNames = listOf("哑铃RDL", "坐姿腿弯举")),
        LibraryExercise("哑铃RDL", MuscleGroup.HAMSTRINGS, listOf(MuscleGroup.GLUTES), defaultRepRange = "10-12", defaultRestSeconds = 120, cue = "哑铃贴腿下放，感受腘绳肌拉伸"),
        LibraryExercise("坐姿腿弯举", MuscleGroup.HAMSTRINGS, emptyList(), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "髋部稳定压实，在拉长位刺激更充分", alternativeNames = listOf("俯卧腿弯举")),
        LibraryExercise("俯卧腿弯举", MuscleGroup.HAMSTRINGS, emptyList(), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "髋部压实垫面，顶峰停顿1秒", alternativeNames = listOf("坐姿腿弯举")),
        LibraryExercise("单腿俯卧腿弯举", MuscleGroup.HAMSTRINGS, emptyList(), defaultRepRange = "12-15/侧", defaultRestSeconds = 60, cue = "逐侧完成，减少骨盆代偿"),
        LibraryExercise("传统硬拉", MuscleGroup.HAMSTRINGS, listOf(MuscleGroup.GLUTES, MuscleGroup.UPPER_BACK, MuscleGroup.FOREARM), defaultRepRange = "5-8", defaultRestSeconds = 210, cue = "杠铃贴小腿，发力前先拉紧松弛间隙"),

        // --- 臀 (GLUTES) ---
        LibraryExercise("杠铃臀推", MuscleGroup.GLUTES, listOf(MuscleGroup.HAMSTRINGS), defaultRepRange = "8-12", defaultRestSeconds = 150, cue = "顶峰骨盆微后倾，避免过度顶腰"),
        LibraryExercise("器械臀推", MuscleGroup.GLUTES, listOf(MuscleGroup.HAMSTRINGS), defaultRepRange = "10-15", defaultRestSeconds = 120, cue = "顶峰停顿1秒充分挤压臀肌"),
        LibraryExercise("坐姿髋外展", MuscleGroup.GLUTES, emptyList(), defaultRepRange = "15-20", defaultRestSeconds = 60, cue = "重点刺激臀中肌"),
        LibraryExercise("坐姿夹腿（髋内收）", MuscleGroup.GLUTES, emptyList(), defaultRepRange = "12-15", defaultRestSeconds = 60, cue = "控制展开速度，强化大腿内收肌", aliases = listOf("夹腿", "髋内收")),

        // --- 小腿 (CALVES) ---
        LibraryExercise("站姿负重提踵", MuscleGroup.CALVES, emptyList(), defaultRepRange = "12-20", defaultRestSeconds = 90, cue = "膝接近伸直不锁死，底部停1秒，勿弹跳", aliases = listOf("站姿提踵", "哈克机提踵"), alternativeNames = listOf("腿举机提踵", "坐姿提踵")),
        LibraryExercise("腿举机提踵", MuscleGroup.CALVES, emptyList(), defaultRepRange = "12-20", defaultRestSeconds = 90, cue = "前脚掌踩踏板下沿，膝微屈固定", alternativeNames = listOf("站姿负重提踵")),
        LibraryExercise("坐姿提踵", MuscleGroup.CALVES, emptyList(), defaultRepRange = "15-20", defaultRestSeconds = 60, cue = "侧重比目鱼肌，全程缓慢控制"),
        LibraryExercise("史密斯站姿提踵", MuscleGroup.CALVES, emptyList(), defaultRepRange = "12-20", defaultRestSeconds = 90, cue = "脚下垫片增加底部拉伸幅度"),

        // --- 核心 (CORE) ---
        LibraryExercise("绳索卷腹", MuscleGroup.CORE, emptyList(), defaultRepRange = "12-20", defaultRestSeconds = 60, cue = "髋部固定，用腹肌弯曲脊柱而非鞠躬"),
        LibraryExercise("悬垂举腿", MuscleGroup.CORE, listOf(MuscleGroup.FOREARM), defaultRepRange = "10-15", defaultRestSeconds = 60, cue = "骨盆后倾卷腹，而非单纯抬腿"),
        LibraryExercise("Pallof 抗旋转", MuscleGroup.CORE, emptyList(), defaultRepRange = "12-15/侧", defaultRestSeconds = 60, cue = "骨盆与胸廓朝前，推远时保持躯干不旋转", alternativeNames = listOf("死虫式")),
        LibraryExercise("死虫式", MuscleGroup.CORE, emptyList(), defaultRepRange = "10-12/侧", defaultRestSeconds = 60, cue = "下背全程紧贴地面，缓慢交替伸展"),
        LibraryExercise("平板支撑", MuscleGroup.CORE, emptyList(), defaultRepRange = "45-60秒", defaultRestSeconds = 60, cue = "收紧臀腹，不塌腰不撅臀"),
        LibraryExercise("健腹轮", MuscleGroup.CORE, listOf(MuscleGroup.LATS), defaultRepRange = "10-15", defaultRestSeconds = 90, cue = "保持微含胸骨盆后倾，避免腰部代偿"),
        LibraryExercise("俄罗斯转体", MuscleGroup.CORE, emptyList(), defaultRepRange = "15-20/侧", defaultRestSeconds = 60, cue = "旋转胸廓而非单纯甩手"),

        // --- 有氧 (CARDIO) ---
        LibraryExercise("跑步机快走", MuscleGroup.CARDIO, type = ExerciseType.CARDIO, cue = "呼吸加快但能正常交谈，不扶把手", aliases = listOf("爬坡快走"), cardioPreset = CardioPreset(1200, 3.0, 4.5, "Zone 2 心率 120-135 bpm")),
        LibraryExercise("跑步机慢跑", MuscleGroup.CARDIO, type = ExerciseType.CARDIO, cue = "保持均匀步频与呼吸", cardioPreset = CardioPreset(1800, 1.0, 7.5, "心率 135-150 bpm")),
        LibraryExercise("椭圆机", MuscleGroup.CARDIO, type = ExerciseType.CARDIO, cue = "对膝关节友好，阻力适中", cardioPreset = CardioPreset(1500, null, null, "心率 125-140 bpm")),
        LibraryExercise("动感单车 / 健身车", MuscleGroup.CARDIO, type = ExerciseType.CARDIO, cue = "膝盖微屈，低阻力高踏频", aliases = listOf("固定单车", "单车"), cardioPreset = CardioPreset(1800, null, null, "心率 125-145 bpm")),
        LibraryExercise("爬楼机", MuscleGroup.CARDIO, type = ExerciseType.CARDIO, cue = "全脚掌踩实，尽量不压扶手", cardioPreset = CardioPreset(900, null, null, "心率 135-155 bpm")),
        LibraryExercise("划船机", MuscleGroup.CARDIO, type = ExerciseType.CARDIO, cue = "先蹬腿再后仰再拉手，回程顺序相反", cardioPreset = CardioPreset(1200, null, null, "心率 130-150 bpm")),
        LibraryExercise("户外快走", MuscleGroup.CARDIO, type = ExerciseType.CARDIO, cue = "轻松有氧恢复，呼吸加快能正常交谈", cardioPreset = CardioPreset(2400, null, 5.0, "心率 115-130 bpm")),
        LibraryExercise("户外慢跑", MuscleGroup.CARDIO, type = ExerciseType.CARDIO, cue = "控制配速与心率，注意脚踝热身", cardioPreset = CardioPreset(1800, null, 8.0, "心率 135-155 bpm")),
        LibraryExercise("跳绳", MuscleGroup.CARDIO, type = ExerciseType.CARDIO, cue = "前脚掌轻落地，手腕发力摇绳", cardioPreset = CardioPreset(600, null, null, "高强度心肺")),
        LibraryExercise("游泳", MuscleGroup.CARDIO, type = ExerciseType.CARDIO, cue = "低关节冲击全身有氧", cardioPreset = CardioPreset(1800, null, null, "中等强度")),
        LibraryExercise("登山机", MuscleGroup.CARDIO, type = ExerciseType.CARDIO, cue = "保持核心收紧，不弓背压扶手", cardioPreset = CardioPreset(900, null, null, "心率 135-155 bpm"))
    )

    private val byNameOrAlias: Map<String, LibraryExercise> = buildMap {
        all.forEach { ex ->
            put(ex.name.lowercase(), ex)
            ex.aliases.forEach { alias -> put(alias.lowercase(), ex) }
        }
    }

    fun findByName(name: String): LibraryExercise? = byNameOrAlias[name.trim().lowercase()]

    /**
     * Multi-token, order-independent fuzzy match score (0 = no match, higher = better).
     * Handles:
     *  - exact / prefix / substring ("卧推", "侧平举")
     *  - multi-token in any order ("哑铃 卧推", "上斜 推")
     *  - un-spaced characters in any order ("哑铃上斜" -> "上斜哑铃推胸", "上斜卧推" -> "上斜哑铃推胸")
     */
    fun fuzzyScore(query: String, candidates: List<String>): Int {
        val raw = query.trim().lowercase()
        if (raw.isEmpty()) return 1
        var best = 0
        val tokens = raw.split(Regex("[\\s,，、/·\\-]+")).filter { it.isNotEmpty() }
        val compactChars = raw.filter { !it.isWhitespace() }

        for ((idx, textRaw) in candidates.withIndex()) {
            val text = textRaw.lowercase()
            val primaryBonus = if (idx == 0) 20 else 0
            val score = when {
                text == raw -> 1000
                text.startsWith(raw) -> 800 - (text.length - raw.length).coerceAtMost(100)
                text.contains(raw) -> 600 - text.indexOf(raw).coerceAtMost(100)
                tokens.size > 1 && tokens.all { text.contains(it) } -> 450
                compactChars.length >= 2 && compactChars.all { text.contains(it) } -> {
                    // Bonus if characters appear in subsequence order
                    var pos = 0
                    var inOrder = true
                    for (ch in compactChars) {
                        val found = text.indexOf(ch, pos)
                        if (found < 0) {
                            inOrder = false
                            break
                        }
                        pos = found + 1
                    }
                    if (inOrder) 320 else 220
                }
                else -> 0
            }
            if (score > 0 && score + primaryBonus > best) {
                best = score + primaryBonus
            }
        }
        return best
    }

    fun search(
        query: String,
        type: ExerciseType? = null,
        muscle: MuscleGroup? = null,
        limit: Int = 25
    ): List<LibraryExercise> {
        val q = query.trim()
        return all.asSequence()
            .filter { type == null || it.type == type }
            .filter { muscle == null || it.primary == muscle || muscle in it.secondary }
            .mapNotNull { ex ->
                val score = if (q.isEmpty()) {
                    if (muscle != null && ex.primary == muscle) 10 else 5
                } else {
                    fuzzyScore(q, listOf(ex.name) + ex.aliases + listOf(ex.primary.label) + ex.secondary.map { it.label })
                }
                if (score > 0) ex to score else null
            }
            .sortedByDescending { it.second }
            .map { it.first }
            .take(limit)
            .toList()
    }

    fun alternativesFor(name: String): List<AlternativeExercise> {
        val found = findByName(name) ?: return emptyList()
        return found.alternativeNames.mapNotNull { altName ->
            val alt = findByName(altName)
            if (alt != null) {
                AlternativeExercise(
                    name = alt.name,
                    targetMuscle = alt.primary.label,
                    repRange = alt.defaultRepRange,
                    cue = alt.cue
                )
            } else {
                AlternativeExercise(name = altName, targetMuscle = found.primary.label)
            }
        }
    }

    /**
     * Resolves primary and secondary (0.5x indirect) muscle groups for an exercise.
     */
    fun resolveMuscles(exerciseName: String, rawTargetMuscle: String): Pair<MuscleGroup, List<MuscleGroup>> {
        val lib = findByName(exerciseName)
        val parsed = MuscleGroup.normalizePrimary(rawTargetMuscle)
        val primary = parsed ?: lib?.primary ?: MuscleGroup.CORE
        val secondary = lib?.secondary?.filter { it != primary } ?: emptyList()
        return primary to secondary
    }
}
