package com.family.tutor

/** 知识树种子 v1 草稿（覆盖初中数学 60 个原子点 + 英语 24 个语法/技能点）与全局方法表。 */
object Seed {

    private fun n(
        id: String, module: String, name: String, g: String,
        pre: List<String> = emptyList(), bannedMethods: List<String> = emptyList(),
        alias: List<String> = emptyList(), variant: Boolean = false
    ) = KnowledgeNode(
        id = id, subject = "math", module = module, name = name, gradeBand = g,
        prereqIds = idsJson(pre), bannedMethods = idsJson(bannedMethods), aliases = idsJson(alias),
        variantEnabled = variant
    )

    private fun e(
        id: String, module: String, name: String, g: String,
        pre: List<String> = emptyList(), alias: List<String> = emptyList()
    ) = KnowledgeNode(
        id = id, subject = "english", module = module, name = name, gradeBand = g,
        prereqIds = idsJson(pre), aliases = idsJson(alias)
    )

    val senior = listOf(
        n("H-1A","集合与函数","集合、函数性质与基本不等式","高一上"),
        e("EH-1A","语法","句子成分与基本句型","高一上"),
        n("H-1B","向量","平面向量与三角恒等变换","高一下"),
        e("EH-1B","语法","定语从句与非谓语动词","高一下"),
        n("H-2A","解析几何","直线、圆与圆锥曲线","高二上"),
        e("EH-2A","阅读","篇章结构与推断","高二上"),
        n("H-2B","导数","导数与函数单调性","高二下"),
        e("EH-2B","语法","名词性从句与虚拟语气","高二下"),
        n("H-3A","综合复习","数列与概率统计","高三上"),
        e("EH-3A","写作","应用文写作","高三上"),
        n("H-3B","综合复习","函数与几何综合应用","高三下"),
        e("EH-3B","写作","读后续写","高三下")
    )
    val nodes: List<KnowledgeNode> = senior + listOf(
        // ---------- 七上 ----------
        n("M-7A-001", "有理数", "有理数的概念与分类", "七上"),
        n("M-7A-002", "有理数", "数轴与相反数", "七上", pre = listOf("M-7A-001")),
        n("M-7A-003", "有理数", "绝对值", "七上", pre = listOf("M-7A-002")),
        n("M-7A-004", "有理数", "有理数的加法与减法", "七上", pre = listOf("M-7A-003")),
        n("M-7A-010", "有理数", "有理数加减混合运算", "七上", pre = listOf("M-7A-004"), variant = true),
        n("M-7A-011", "有理数", "有理数的乘法与除法", "七上", pre = listOf("M-7A-010")),
        n("M-7A-012", "有理数", "有理数的乘方与混合运算", "七上", pre = listOf("M-7A-011")),
        n("M-7A-013", "有理数", "科学记数法", "七上", pre = listOf("M-7A-012")),
        n("M-7A-014", "整式的加减", "去括号（括号前是负号）", "七上", pre = listOf("M-7A-020"), alias = listOf("去括号", "去括号变号"), variant = true),
        n("M-7A-015", "整式的加减", "列代数式", "七上"),
        n("M-7A-016", "整式的加减", "单项式与多项式", "七上", pre = listOf("M-7A-015")),
        n("M-7A-020", "整式的加减", "合并同类项", "七上", pre = listOf("M-7A-016"), alias = listOf("同类项"), variant = true),
        // ---------- 七下 ----------
        n("M-7B-001", "一元一次方程", "一元一次方程—去分母与去括号", "七上", pre = listOf("M-7A-014")),
        n("M-7B-008", "一元一次方程", "解一元一次方程", "七上", pre = listOf("M-7B-001"), alias = listOf("一元一次方程", "移项"), variant = true),
        n("M-7B-010", "一元一次方程", "实际问题与一元一次方程", "七上", pre = listOf("M-7B-008")),
        n("M-7B-020", "二元一次方程组", "二元一次方程组的概念", "七下", pre = listOf("M-7B-008")),
        n("M-7B-021", "二元一次方程组", "代入消元法", "七下", pre = listOf("M-7B-020")),
        n("M-7B-022", "二元一次方程组", "加减消元法", "七下", pre = listOf("M-7B-020")),
        n("M-7B-030", "不等式", "不等式的性质", "七下", pre = listOf("M-7A-004")),
        n("M-7B-031", "不等式", "解一元一次不等式", "七下", pre = listOf("M-7B-030", "M-7B-008")),
        n("M-7B-040", "平面直角坐标系", "平面直角坐标系与点的坐标", "七下", pre = listOf("M-7A-002")),
        n("M-7B-041", "相交线与平行线", "平行线的判定与性质", "七下", pre = listOf("M-7A-003")),
        // ---------- 八上 ----------
        n("M-8A-001", "整式的乘法", "同底数幂的乘法", "八上", pre = listOf("M-7A-012")),
        n("M-8A-003", "整式的乘法", "幂的乘方与积的乘方", "八上", pre = listOf("M-8A-001")),
        n("M-8A-004", "整式的乘法", "整式的乘法", "八上", pre = listOf("M-8A-003", "M-7A-020")),
        n("M-8A-002", "乘法公式", "平方差公式", "八上", pre = listOf("M-8A-004"), alias = listOf("平方差"), variant = true),
        n("M-8A-006", "乘法公式", "完全平方公式", "八上", pre = listOf("M-8A-004"), alias = listOf("完全平方"), bannedMethods = listOf("配方法")),
        n("M-8A-007", "因式分解", "因式分解—提公因式", "八上", pre = listOf("M-8A-004")),
        n("M-8A-008", "因式分解", "因式分解—公式法", "八上", pre = listOf("M-8A-007", "M-8A-002", "M-8A-006")),
        n("M-8A-010", "分式", "分式的运算", "八上", pre = listOf("M-8A-008")),
        n("M-8A-011", "分式", "分式方程", "八上", pre = listOf("M-8A-010", "M-7B-008")),
        n("M-8A-020", "三角形", "全等三角形的判定", "八上", pre = listOf("M-7B-041")),
        n("M-8A-021", "三角形", "等腰三角形与等边三角形", "八上", pre = listOf("M-8A-020")),
        n("M-8A-022", "轴对称", "轴对称与最短路径问题", "八上", pre = listOf("M-8A-020")),
        // ---------- 八下 ----------
        n("M-8B-001", "二次根式", "二次根式的化简", "八下", pre = listOf("M-8A-003")),
        n("M-8B-002", "二次根式", "二次根式的运算", "八下", pre = listOf("M-8B-001")),
        n("M-8B-003", "勾股定理", "勾股定理", "八下", pre = listOf("M-8A-020")),
        n("M-8B-004", "勾股定理", "勾股定理的逆定理", "八下", pre = listOf("M-8B-003")),
        n("M-8B-010", "平行四边形", "平行四边形的性质与判定", "八下", pre = listOf("M-8A-020")),
        n("M-8B-011", "平行四边形", "矩形与菱形", "八下", pre = listOf("M-8B-010")),
        n("M-8B-020", "一次函数", "一次函数的图像与性质", "八下", pre = listOf("M-7B-040")),
        n("M-8B-021", "一次函数", "一次函数与方程、不等式", "八下", pre = listOf("M-8B-020", "M-7B-031")),
        n("M-8B-022", "一次函数", "待定系数法求一次函数解析式", "八下", pre = listOf("M-8B-020")),
        n("M-8B-030", "数据的分析", "平均数、中位数与众数", "八下"),
        // ---------- 九上 ----------
        n("M-9A-001", "一元二次方程", "一元二次方程的定义", "九上", pre = listOf("M-7B-008")),
        n("M-9A-005", "一元二次方程", "直接开平方法解一元二次方程", "九上", pre = listOf("M-9A-001", "M-8B-001"), alias = listOf("直接开平方法"), variant = true),
        n("M-9A-003", "一元二次方程", "配方法解一元二次方程", "九上", pre = listOf("M-9A-005", "M-8A-006"), alias = listOf("配方", "配方法"), bannedMethods = listOf("公式法")),
        n("M-9A-004", "一元二次方程", "公式法解一元二次方程", "九上", pre = listOf("M-9A-003"), alias = listOf("求根公式"), bannedMethods = listOf("韦达定理")),
        n("M-9A-006", "一元二次方程", "因式分解法解一元二次方程", "九上", pre = listOf("M-8A-008", "M-9A-001")),
        n("M-9A-007", "一元二次方程", "一元二次方程根的判别式", "九上", pre = listOf("M-9A-004")),
        n("M-9A-008", "一元二次方程", "根与系数的关系（韦达定理）", "九上", pre = listOf("M-9A-004"), alias = listOf("韦达定理")),
        n("M-9A-010", "二次函数", "二次函数的图像与性质", "九上", pre = listOf("M-8B-020")),
        n("M-9A-011", "二次函数", "二次函数的顶点式与最值", "九上", pre = listOf("M-9A-010", "M-9A-003")),
        n("M-9A-012", "二次函数", "二次函数与一元二次方程", "九上", pre = listOf("M-9A-011", "M-9A-007")),
        n("M-9A-020", "旋转", "图形的旋转与中心对称", "九上", pre = listOf("M-8A-020")),
        n("M-9A-021", "圆", "圆的基本性质", "九上", pre = listOf("M-8A-020")),
        n("M-9A-022", "圆", "垂径定理", "九上", pre = listOf("M-9A-021")),
        n("M-9A-023", "圆", "圆周角定理", "九上", pre = listOf("M-9A-021")),
        n("M-9A-030", "概率", "古典概型与简单概率计算", "九上", pre = listOf("M-9A-006")),
        // ---------- 九下 ----------
        n("M-9B-001", "相似", "相似三角形的判定", "九下", pre = listOf("M-8A-020")),
        n("M-9B-002", "相似", "相似三角形的性质", "九下", pre = listOf("M-9B-001")),
        n("M-9B-010", "锐角三角函数", "锐角三角函数（sin/cos/tan）", "九下", pre = listOf("M-9B-001")),
        n("M-9B-011", "锐角三角函数", "解直角三角形", "九下", pre = listOf("M-9B-010", "M-8B-003")),
        n("M-9B-020", "反比例函数", "反比例函数", "九下", pre = listOf("M-8B-020")),
        n("M-9B-030", "投影与视图", "投影与三视图", "九下", pre = listOf("M-9A-021")),

        // ---------- 英语 ----------
        e("E-7A-001", "动词时态", "一般现在时—第三人称单数", "七上", alias = listOf("一般现在时")),
        e("E-7A-002", "动词时态", "现在进行时", "七上", pre = listOf("E-7A-001")),
        e("E-7A-004", "名词与冠词", "名词单复数", "七上"),
        e("E-7A-005", "名词与冠词", "冠词 a / an / the", "七上"),
        e("E-7A-006", "代词", "人称代词与物主代词", "七上", alias = listOf("代词")),
        e("E-7A-003", "动词时态", "一般过去时", "七下", pre = listOf("E-7A-001")),
        e("E-7B-001", "动词时态", "一般将来时 will / be going to", "七下", pre = listOf("E-7A-003")),
        e("E-7B-002", "形容词与副词", "形容词比较级与最高级", "七下", alias = listOf("比较级")),
        e("E-7B-003", "情态动词", "情态动词 can / must / may", "七下"),
        e("E-8A-001", "动词时态", "现在完成时的基本用法", "八下", pre = listOf("E-7A-003"), alias = listOf("现在完成时")),
        e("E-8A-002", "动词时态", "现在完成时—since / for 与延续性动词", "八下", pre = listOf("E-8A-001")),
        e("E-8A-003", "动词时态", "一般过去时与现在完成时的区别", "八下", pre = listOf("E-7A-003", "E-8A-001")),
        e("E-8B-001", "被动语态", "一般现在时的被动语态", "八下", pre = listOf("E-7A-001")),
        e("E-8B-002", "被动语态", "一般过去时的被动语态", "八下", pre = listOf("E-8B-001", "E-7A-003"), alias = listOf("被动语态")),
        e("E-9A-001", "宾语从句", "宾语从句—引导词的选择", "九上", pre = listOf("E-8A-003")),
        e("E-9A-002", "宾语从句", "宾语从句—时态与陈述语序", "九上", pre = listOf("E-9A-001")),
        e("E-9A-003", "定语从句", "定语从句—关系代词 that / which / who", "九上", pre = listOf("E-9A-002"), alias = listOf("定语从句")),
        e("E-9A-004", "状语从句", "状语从句—时间与条件", "九上"),
        e("E-9B-001", "动词时态", "过去完成时", "九下", pre = listOf("E-8A-001")),
        e("E-9B-002", "非谓语动词", "非谓语动词—动名词与不定式", "九下", pre = listOf("E-8B-002")),
        e("E-SK-001", "阅读技能", "阅读—细节理解题", "八上"),
        e("E-SK-002", "阅读技能", "阅读—词义猜测题", "八上"),
        e("E-SK-003", "完形与写作", "完形填空—上下文复现", "八上"),
        e("E-SK-004", "完形与写作", "写作—连接词与过渡", "八上"),
        e("E-SK-005", "听力技能", "听力—数字与时间信息", "七上")
    )

    val methods: List<MethodScope> = listOf(
        MethodScope("有理数四则运算", "七上"),
        MethodScope("数轴与绝对值", "七上"),
        MethodScope("整式加减（合并同类项）", "七上"),
        MethodScope("一元一次方程", "七上"),
        MethodScope("二元一次方程组", "七下"),
        MethodScope("一元一次不等式", "七下"),
        MethodScope("同底数幂运算", "八上"),
        MethodScope("乘法公式", "八上"),
        MethodScope("因式分解", "八上"),
        MethodScope("分式与分式方程", "八上"),
        MethodScope("二次根式", "八下"),
        MethodScope("勾股定理", "八下"),
        MethodScope("平行四边形", "八下"),
        MethodScope("一次函数", "八下"),
        MethodScope("一元二次方程", "九上"),
        MethodScope("配方法", "九上"),
        MethodScope("公式法", "九上"),
        MethodScope("韦达定理", "九上"),
        MethodScope("二次函数", "九上"),
        MethodScope("圆", "九上"),
        MethodScope("相似三角形", "九下"),
        MethodScope("锐角三角函数", "九下"),
        MethodScope("反比例函数", "九下"),
        MethodScope("平面向量", "高一下"),
        MethodScope("导数", "高二下"),
        MethodScope("三角恒等变换", "高一下")
    )
}
