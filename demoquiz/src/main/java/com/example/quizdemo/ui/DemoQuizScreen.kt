package com.example.quizdemo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class DemoQuestionType { SINGLE, MULTI, FILL }

data class DemoQuestion(
    val question: String,
    val options: List<String> = emptyList(),
    val answerIndex: Int = -1,
    val type: DemoQuestionType = DemoQuestionType.SINGLE,
    val answerIndices: Set<Int> = emptySet(),
    val answerText: String = "",
    /** 长材料（可选）：作为独立段落显示在题干之前，长材料 + 题干会一起把选项/输入框/导航行推到首屏以下。 */
    val material: String = "",
)

/** 自建答题演示题库（50 题：单选 35 道 + 多选 8 道 + 填空 7 道，其中 4 道长材料题）。 */
object DemoQuizBank {
    const val LETTERS = "ABCD"
    val questions: List<DemoQuestion> = listOf(
        DemoQuestion("中国的首都是哪座城市？", listOf("上海", "北京", "广州", "深圳"), 1),
        DemoQuestion("1 + 2 + 3 + ... + 10 的结果是多少？", listOf("45", "50", "55", "60"), 2),
        DemoQuestion("水的化学式是什么？", listOf("CO2", "H2O", "O2", "NaCl"), 1),
        DemoQuestion("地球绕太阳公转一周大约需要多久？", listOf("24 小时", "30 天", "365 天", "10 年"), 2),
        DemoQuestion("下列哪个数是质数？", listOf("21", "27", "29", "33"), 2),
        DemoQuestion("“床前明月光”的下一句是什么？", listOf("疑是地上霜", "低头思故乡", "举头望明月", "春风又绿江南岸"), 0),
        DemoQuestion("光在真空中的传播速度约为多少？", listOf("3×10^5 km/s", "3×10^3 km/s", "3×10^8 km/s", "340 m/s"), 0),
        DemoQuestion("人体最大的器官是什么？", listOf("心脏", "肝脏", "皮肤", "大脑"), 2),
        DemoQuestion("三角形的内角和是多少度？", listOf("90 度", "180 度", "270 度", "360 度"), 1),
        DemoQuestion("下列哪种动物属于哺乳动物？", listOf("鲨鱼", "企鹅", "蝙蝠", "青蛙"), 2),
        DemoQuestion(
            material = "【材料】为增强同学们的法治意识，某校开展了“法治伴我行”主题教育活动：邀请法治副校长进校园开展专题讲座，组织各班召开“尊法学法守法用法”主题班会，举办法治手抄报比赛和模拟法庭展演，并号召同学们走进社区开展普法宣传志愿服务。活动结束后，学校向同学们征集“我心中的法治素养”关键词，同学们纷纷写下自己的理解：法治素养不仅是知法懂法，更要在日常生活中自觉尊法守法、依法办事。",
            question = "结合材料，下列选项中，属于法治素养基本要求的有（多选题）",
            options = listOf("树立法治观念", "依法维护权利", "依法履行义务", "追求绝对自由"),
            type = DemoQuestionType.MULTI,
            answerIndices = setOf(0, 1, 2),
        ),
        DemoQuestion(
            material = "【案例分析题】“学好算法就行，思政课没用”？——高职生小何的思想转变\n【案例材料】高职人工智能专业学生小何，大一沉迷网游，坚信“只要把算法学精，将来就有饭吃，思政课、红色主题活动、志愿服务都是‘虚的’”。大二那年，学校组织“人工智能助残”社会实践，他为视障人士开发了一款辅助出行小程序，第一次听到使用者说“这个东西让我敢一个人出门了”，当场愣住了。返校后，他主动报名法治宣讲社团，牵头组建“AI+公益”科创小组，还带着团队参加暑期“三下乡”，为乡村学校做AI科普。【补充】学校还通过校园广播、宣传栏和微信公众号推送法治小故事，引导同学们把法治观念融入日常学习生活；不少同学表示，参加活动后更加懂得权利与义务相统一，遇到问题会主动运用法律途径解决。在新生分享会上他说：“技术决定我能走多快，价值方向决定我走的路对不对。”",
            question = "【问题】小何认为，决定他走的路对不对的是____。（填空题，请填写四个字）",
            type = DemoQuestionType.FILL,
            answerText = "价值方向",
        ),
        // ---------- 以下为扩充题目：25 道单选 + 6 道多选 + 1 道长材料多选 + 5 道填空 + 1 道长材料填空 ----------
        DemoQuestion("太阳系中体积最大的行星是？", listOf("地球", "木星", "土星", "火星"), 1),
        DemoQuestion("下列哪个是中国的四大发明之一？", listOf("造纸术", "地动仪", "浑天仪", "水车"), 0),
        DemoQuestion("一年有多少个月份？", listOf("10", "11", "12", "13"), 2),
        DemoQuestion("下列哪个城市是中国的直辖市？", listOf("南京", "杭州", "重庆", "成都"), 2),
        DemoQuestion("0 乘以任何数（有限数）等于多少？", listOf("0", "1", "原数", "不确定"), 0),
        DemoQuestion("“春眠不觉晓”的作者是谁？", listOf("李白", "杜甫", "孟浩然", "王维"), 2),
        DemoQuestion("标准大气压下，水的沸点是多少摄氏度？", listOf("90", "95", "100", "110"), 2),
        DemoQuestion("下列哪个不是三角形？", listOf("等边三角形", "直角三角形", "钝角三角形", "正方体"), 3),
        DemoQuestion("中国最长的河流是？", listOf("黄河", "长江", "珠江", "淮河"), 1),
        DemoQuestion("英语单词 “apple” 指的是什么？", listOf("苹果", "香蕉", "橘子", "葡萄"), 0),
        DemoQuestion("太阳从哪个方向升起？", listOf("东方", "西方", "南方", "北方"), 0),
        DemoQuestion("下列哪个数是偶数？", listOf("15", "22", "27", "31"), 1),
        DemoQuestion("世界上最大的大洋是？", listOf("大西洋", "印度洋", "太平洋", "北冰洋"), 2),
        DemoQuestion("人体的正常体温大约是多少？", listOf("32℃", "37℃", "42℃", "28℃"), 1),
        DemoQuestion("“谁知盘中餐，粒粒皆辛苦”出自哪首诗？", listOf("《悯农》", "《静夜思》", "《春晓》", "《登鹳雀楼》"), 0),
        DemoQuestion("下列哪个是二元一次方程？", listOf("x² + 1 = 0", "2x + 3y = 5", "1/x = 2", "x³ = 8"), 1),
        DemoQuestion("“光年”是什么单位？", listOf("时间", "长度", "速度", "质量"), 1),
        DemoQuestion("农历新年又称什么节？", listOf("端午节", "中秋节", "春节", "重阳节"), 2),
        DemoQuestion("下列哪种动物属于两栖动物？", listOf("青蛙", "蜥蜴", "蛇", "乌龟"), 0),
        DemoQuestion("1 千米等于多少米？", listOf("100", "500", "1000", "10000"), 2),
        DemoQuestion("标准足球比赛中，每队上场球员有多少人？", listOf("9", "10", "11", "12"), 2),
        DemoQuestion("下列哪种金属在常温下是液体？", listOf("铁", "铜", "汞", "铝"), 2),
        DemoQuestion("“床前明月光”出自哪位诗人之手？", listOf("李白", "白居易", "杜牧", "李商隐"), 0),
        DemoQuestion("计算机中 1 字节（Byte）等于多少位（bit）？", listOf("4", "8", "16", "32"), 1),
        DemoQuestion("下列哪个节日是纪念屈原的？", listOf("春节", "清明节", "端午节", "元宵节"), 2),
        DemoQuestion(
            question = "下列属于中国古典四大名著的有（多选题）",
            options = listOf("《红楼梦》", "《西游记》", "《水浒传》", "《朝花夕拾》"),
            type = DemoQuestionType.MULTI,
            answerIndices = setOf(0, 1, 2),
        ),
        DemoQuestion(
            question = "下列属于可再生能源的有（多选题）",
            options = listOf("煤", "太阳能", "风能", "水能"),
            type = DemoQuestionType.MULTI,
            answerIndices = setOf(1, 2, 3),
        ),
        DemoQuestion(
            question = "下列哪些是质数？（多选题）",
            options = listOf("2", "3", "4", "5"),
            type = DemoQuestionType.MULTI,
            answerIndices = setOf(0, 1, 3),
        ),
        DemoQuestion(
            question = "下列哪些属于哺乳动物？（多选题）",
            options = listOf("鲸", "鳄鱼", "蝙蝠", "海豚"),
            type = DemoQuestionType.MULTI,
            answerIndices = setOf(0, 2, 3),
        ),
        DemoQuestion(
            question = "下列哪些数能被 3 整除？（多选题）",
            options = listOf("12", "15", "22", "27"),
            type = DemoQuestionType.MULTI,
            answerIndices = setOf(0, 1, 3),
        ),
        DemoQuestion(
            question = "下列哪些属于导体？（多选题）",
            options = listOf("铜", "铁", "橡胶", "玻璃"),
            type = DemoQuestionType.MULTI,
            answerIndices = setOf(0, 1),
        ),
        DemoQuestion(
            material = "【材料】某社区开展“垃圾分类进社区”志愿服务活动：志愿者们向居民发放分类指南，现场演示如何区分可回收物、厨余垃圾、有害垃圾和其他垃圾，并在垃圾桶旁引导居民正确投放。活动结束后，社区居民表示对垃圾分类有了更清晰的认识，愿意从自身做起，养成绿色生活习惯。",
            question = "结合材料，下列投放做法正确的有（多选题）",
            options = listOf("废电池投放到有害垃圾桶", "剩饭剩菜投放到厨余垃圾桶", "塑料瓶投放到可回收物桶", "用过的纸巾投放到可回收物桶"),
            type = DemoQuestionType.MULTI,
            answerIndices = setOf(0, 1, 2),
        ),
        DemoQuestion(
            question = "“白日依山尽，黄河入海流”出自王之涣的《____》。（填诗名）",
            type = DemoQuestionType.FILL,
            answerText = "登鹳雀楼",
        ),
        DemoQuestion(
            question = "“三人行，必有我师焉”出自《____》。（填书名）",
            type = DemoQuestionType.FILL,
            answerText = "论语",
        ),
        DemoQuestion(
            question = "我国的首都是____。（填城市名）",
            type = DemoQuestionType.FILL,
            answerText = "北京",
        ),
        DemoQuestion(
            question = "计算机中“中央处理器”的英文缩写是____。（填英文缩写）",
            type = DemoQuestionType.FILL,
            answerText = "CPU",
        ),
        DemoQuestion(
            question = "一年中白昼最短、黑夜最长的节气是____。（填节气名）",
            type = DemoQuestionType.FILL,
            answerText = "冬至",
        ),
        DemoQuestion(
            material = "【材料】为迎接世界读书日，某中学开展“书香校园”系列活动：设立班级图书角，组织读书分享会，评选“阅读之星”，并倡议同学们每天坚持阅读半小时。活动开展一个月后，不少同学表示自己养成了阅读习惯，写作素材也更加丰富。",
            question = "根据材料，该中学开展的活动与“世界____日”有关。（填两个字）",
            type = DemoQuestionType.FILL,
            answerText = "读书",
        ),
    )
}

private val QuizBg = Color(0xFFFFFFFF)
private val QuizText = Color(0xFF111827)
private val QuizSubText = Color(0xFF6B7280)
private val QuizLabel = Color(0xFF94A3B8)
private val QuizBlue = Color(0xFF2F80ED)
private val QuizSoftBg = Color(0xFFF3F6FB)
private val QuizSuccess = Color(0xFF16A34A)

private val QuizLightColors = lightColorScheme(
    primary = QuizBlue,
    onPrimary = Color.White,
    background = QuizBg,
    onBackground = QuizText,
    surface = QuizBg,
    onSurface = QuizText,
    onSurfaceVariant = QuizSubText,
    outline = Color(0xFFCBD5E1),
    surfaceVariant = QuizSoftBg,
)

/**
 * 独立答题演示 App 的答题页（仿作业答题页排版）。
 * 题目区域使用 LazyColumn：长材料题会把选项、填空输入框以及“‹ 上一题 / 进度 / 下一题 >”导航行推到首屏以下，需要下滑才能看到。
 * 元素 testTag：题目/选项/导航以 qh_demo_ 开头，“上一题/进度/返回/菜单”以 qh_ctrl_ 开头（答题助手会过滤掉 qh_ctrl_ 前缀元素）。
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DemoQuizScreen(
    modifier: Modifier = Modifier,
    onExit: () -> Unit,
) {
    var index by rememberSaveable { mutableStateOf(0) }
    var selected by rememberSaveable { mutableStateOf(-1) }
    var multiSelected by remember { mutableStateOf(emptySet<Int>()) }
    var fillText by remember { mutableStateOf("") }
    var finished by rememberSaveable { mutableStateOf(false) }
    var correctCount by rememberSaveable { mutableStateOf(0) }
    var showInfo by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    // 切换题目/完成后回到题目顶部，保证长题从材料开头看起，“下一题/完成”需要下滑才能看到
    LaunchedEffect(index, finished) {
        listState.scrollToItem(0)
    }
    BackHandler(onBack = onExit)

    fun resetAnswerState() {
        selected = -1
        multiSelected = emptySet()
        fillText = ""
    }

    fun goPrev() {
        if (index > 0) {
            index--
            resetAnswerState()
        }
    }

    fun submitAnswer() {
        val question = DemoQuizBank.questions[index]
        val correct = when (question.type) {
            DemoQuestionType.SINGLE -> selected == question.answerIndex
            DemoQuestionType.MULTI -> multiSelected == question.answerIndices
            DemoQuestionType.FILL -> fillText.trim() == question.answerText
        }
        if (correct) correctCount++
        if (index == DemoQuizBank.questions.lastIndex) {
            finished = true
        } else {
            index++
            resetAnswerState()
        }
    }

    val currentQuestion = if (finished) null else DemoQuizBank.questions.getOrNull(index)
    val hasAnswer = currentQuestion?.let { question ->
        when (question.type) {
            DemoQuestionType.SINGLE -> selected >= 0
            DemoQuestionType.MULTI -> multiSelected.isNotEmpty()
            DemoQuestionType.FILL -> fillText.isNotBlank()
        }
    } ?: false

    MaterialTheme(colorScheme = QuizLightColors) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(QuizBg)
                .semantics { testTagsAsResourceId = true },
        ) {
            // ---------- 顶部栏：返回 / 标题 / 菜单 ----------
            Row(
                modifier = Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onExit, modifier = Modifier.testTag("qh_ctrl_back")) {
                    Text("‹", fontSize = 30.sp, color = QuizText, fontWeight = FontWeight.Light)
                }
                Text(
                    text = "答题演示",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = QuizText,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f).testTag("qh_ctrl_title"),
                )
                TextButton(onClick = { showInfo = true }, modifier = Modifier.testTag("qh_ctrl_logs")) {
                    Text("≡", fontSize = 26.sp, color = QuizText)
                }
            }

            // ---------- 可滚动题目区（LazyColumn：未滚动到的选项 / 输入框 / 导航行不会出现在屏幕树中） ----------
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f).testTag("qh_demo_scroll"),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                if (finished) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "全部完成",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = QuizSuccess,
                                modifier = Modifier.testTag("qh_demo_done"),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "答对 $correctCount / ${DemoQuizBank.questions.size} 题",
                                fontSize = 16.sp,
                                color = QuizText,
                                modifier = Modifier.testTag("qh_demo_score"),
                            )
                            Spacer(Modifier.height(16.dp))
                            OutlinedButton(
                                onClick = {
                                    index = 0
                                    resetAnswerState()
                                    finished = false
                                    correctCount = 0
                                },
                                modifier = Modifier.testTag("qh_demo_restart"),
                            ) { Text("重做一次") }
                        }
                    }
                } else {
                    val question = DemoQuizBank.questions[index]
                    item {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "${index + 1}. ${questionTypeLabel(question.type)}",
                            fontSize = 14.sp,
                            color = QuizLabel,
                            modifier = Modifier.testTag("qh_demo_type"),
                        )
                    }
                    if (question.material.isNotBlank()) {
                        item {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = question.material,
                                fontSize = 16.sp,
                                lineHeight = 26.sp,
                                color = QuizSubText,
                                modifier = Modifier.fillMaxWidth().testTag("qh_demo_material"),
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                    item {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = question.question,
                            fontSize = 20.sp,
                            lineHeight = 30.sp,
                            color = QuizText,
                            modifier = Modifier.testTag("qh_demo_question"),
                        )
                        Spacer(Modifier.height(18.dp))
                    }
                    if (question.type == DemoQuestionType.FILL) {
                        item {
                            OutlinedTextField(
                                value = fillText,
                                onValueChange = { fillText = it },
                                modifier = Modifier.fillMaxWidth().testTag("qh_demo_input"),
                                placeholder = { Text("请输入答案", color = QuizLabel) },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, color = QuizText),
                                minLines = 1,
                                maxLines = 4,
                            )
                        }
                    } else {
                        itemsIndexed(question.options) { optionIndex, option ->
                            val letter = DemoQuizBank.LETTERS[optionIndex].toString()
                            val isMulti = question.type == DemoQuestionType.MULTI
                            val isSelected = if (isMulti) optionIndex in multiSelected else selected == optionIndex
                            val enabled = if (isMulti) !isSelected else selected == -1 && !isSelected
                            val shape = if (isMulti) RoundedCornerShape(8.dp) else CircleShape
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 60.dp)
                                    .clickable(enabled = enabled) {
                                        if (isMulti) {
                                            multiSelected = multiSelected + optionIndex
                                        } else if (selected == -1) {
                                            selected = optionIndex
                                        }
                                    }
                                    .testTag("qh_demo_option_$optionIndex")
                                    .semantics {
                                        contentDescription = if (isSelected) "已选 $letter. $option" else "$letter. $option"
                                        this.selected = isSelected
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .border(1.5.dp, QuizBlue, shape)
                                        .background(if (isSelected) QuizBlue else Color.Transparent, shape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = letter,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isSelected) Color.White else QuizBlue,
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Text(
                                    text = option,
                                    fontSize = 18.sp,
                                    lineHeight = 26.sp,
                                    color = if (isSelected) QuizBlue else QuizText,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    // 选项/输入框之后的导航行：随内容滚动，长题需要下滑才能看到
                    item {
                        if (hasAnswer) {
                            val selectedLabel = when (question.type) {
                                DemoQuestionType.SINGLE -> "已选：${DemoQuizBank.LETTERS[selected]}"
                                DemoQuestionType.MULTI -> "已选：${multiSelected.sorted().joinToString(",") { DemoQuizBank.LETTERS[it].toString() }}"
                                DemoQuestionType.FILL -> "已填写，请下滑点击“完成”提交"
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = selectedLabel,
                                fontSize = 14.sp,
                                color = QuizBlue,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag("qh_demo_selected"),
                            )
                        }
                        // 长材料题：导航行与上方内容留出更大间距，作答后“下一题/完成”仍在首屏之下，需要下滑寻找
                        Spacer(Modifier.height(if (question.material.isNotBlank()) 76.dp else 8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = { goPrev() },
                                enabled = index > 0,
                                modifier = Modifier.testTag("qh_ctrl_prev"),
                            ) {
                                Text("‹ 上一题", fontSize = 15.sp)
                            }
                            Column(
                                modifier = Modifier.weight(1f).testTag("qh_ctrl_progress"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "${index + 1}/${DemoQuizBank.questions.size}",
                                    fontSize = 13.sp,
                                    color = QuizBlue,
                                    maxLines = 1,
                                )
                                Text(text = "答题卡", fontSize = 11.sp, color = QuizSubText, maxLines = 1)
                            }
                            Button(
                                onClick = { submitAnswer() },
                                enabled = hasAnswer,
                                modifier = Modifier.height(44.dp).testTag("qh_demo_next"),
                                shape = RoundedCornerShape(22.dp),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                    containerColor = QuizBlue,
                                    contentColor = Color.White,
                                    disabledContainerColor = Color(0xFFE2E8F0),
                                    disabledContentColor = Color(0xFF94A3B8),
                                ),
                            ) {
                                Text(
                                    text = if (index == DemoQuizBank.questions.lastIndex) "完成" else "下一题 >",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                        Spacer(Modifier.height(28.dp))
                    }
                }
            }
        }
    }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text("答题演示") },
            text = {
                val questions = DemoQuizBank.questions
                Text("共 ${questions.size} 题（单选 ${questions.count { it.type == DemoQuestionType.SINGLE }} 道 + 多选 ${questions.count { it.type == DemoQuestionType.MULTI }} 道 + 填空 ${questions.count { it.type == DemoQuestionType.FILL }} 道，含 ${questions.count { it.material.isNotBlank() }} 道长材料题）。用于验证答题助手在其他 App 上的读屏、解题、点击与悬浮窗显示。")
            },
            confirmButton = {
                TextButton(onClick = {
                    index = 0
                    resetAnswerState()
                    finished = false
                    correctCount = 0
                    showInfo = false
                }) { Text("重置进度") }
            },
            dismissButton = {
                TextButton(onClick = { showInfo = false }) { Text("关闭") }
            },
        )
    }
}

private fun questionTypeLabel(type: DemoQuestionType): String = when (type) {
    DemoQuestionType.SINGLE -> "单选题"
    DemoQuestionType.MULTI -> "多选题"
    DemoQuestionType.FILL -> "填空题"
}
