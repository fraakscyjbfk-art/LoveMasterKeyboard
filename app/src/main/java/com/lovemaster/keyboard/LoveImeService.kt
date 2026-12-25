package com.lovemaster.keyboard

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.random.Random

class LoveImeService : InputMethodService() {
    private val gold = Color.rgb(255, 211, 112)
    private val dark = Color.rgb(18, 18, 18)
    private var sourceText = ""
    private var selectedStyle = "高情商"
    private var selectedScene = "自动判断"
    private val recent = ArrayDeque<String>()
    private lateinit var root: LinearLayout
    private lateinit var resultArea: LinearLayout
    private lateinit var hint: TextView

    private val styles = listOf("高情商", "自然暧昧", "温柔体贴", "幽默俏皮", "大胆直球")
    private val scenes = listOf("自动判断", "日常聊天", "对方撒娇", "对方冷淡", "对方生气", "关心安慰", "吃醋试探", "邀约约会", "夸奖回应", "表达喜欢")

    private enum class Mood { DAILY, FLIRT, BUSY, UPSET, APOLOGY, COLD, JEALOUS, INVITE, PRAISE, CONFESSION, COMFORT }

    override fun onCreateInputView(): View {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 8, 10, 8)
            setBackgroundColor(dark)
        }
        root.addView(TextView(this).apply {
            text = "♥ LOVE MASTER  ·  智能暧昧回复"
            setTextColor(gold); textSize = 16f; setPadding(8, 5, 8, 8)
        })
        val top = LinearLayout(this)
        top.addView(actionButton("读取聊天内容") { readClipboard() }, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(actionButton("切回普通键盘") { requestHideSelf(0) })
        root.addView(top)
        hint = TextView(this).apply {
            text = "先复制对方发来的消息，再点读取；也可以直接随机生成。"
            setTextColor(Color.LTGRAY); textSize = 12f; setPadding(8, 6, 8, 6)
        }
        root.addView(hint)
        root.addView(TextView(this).apply { text = "回复风格"; setTextColor(gold); textSize = 13f })
        root.addView(chipRow(styles) { selectedStyle = it; generate() })
        root.addView(TextView(this).apply { text = "聊天场景"; setTextColor(gold); textSize = 13f; setPadding(0, 5, 0, 0) })
        root.addView(chipRow(scenes) { selectedScene = it; generate() })
        val controls = LinearLayout(this)
        controls.addView(actionButton("✨ 再生成三句") { generate() }, LinearLayout.LayoutParams(0, -2, 1f))
        controls.addView(actionButton("清空内容") { sourceText = ""; hint.text = "已清空；可以直接随机生成。"; generate() })
        root.addView(controls)
        resultArea = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(resultArea)
        generate()
        return root
    }

    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 12f; setOnClickListener { action() }
    }

    private fun chipRow(items: List<String>, action: (String) -> Unit): LinearLayout {
        val row = LinearLayout(this)
        items.forEach { item ->
            row.addView(Button(this).apply {
                text = item; textSize = 10f; minWidth = 0
                setPadding(5, 2, 5, 2)
                setOnClickListener { action(item) }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        return row
    }

    private fun readClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        sourceText = if (cm.hasPrimaryClip()) cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty() else ""
        hint.text = if (sourceText.isBlank()) "剪贴板没有文字。复制对方消息后再试，或直接随机生成。" else "已读取聊天内容：${sourceText.take(48)}"
        recent.clear()
        generate()
    }

    private fun detectMood(text: String): Mood {
        if (selectedScene != "自动判断") return when (selectedScene) {
            "对方撒娇" -> Mood.FLIRT
            "对方冷淡" -> Mood.COLD
            "对方生气" -> Mood.APOLOGY
            "关心安慰" -> Mood.COMFORT
            "吃醋试探" -> Mood.JEALOUS
            "邀约约会" -> Mood.INVITE
            "夸奖回应" -> Mood.PRAISE
            "表达喜欢" -> Mood.CONFESSION
            else -> Mood.DAILY
        }
        val s = text.lowercase()
        return when {
            listOf("对不起", "抱歉", "生气", "烦死", "别理我", "失望").any { it in s } -> Mood.APOLOGY
            listOf("累", "难过", "委屈", "压力", "不开心", "哭").any { it in s } -> Mood.COMFORT
            listOf("忙", "加班", "开会", "没空", "等下").any { it in s } -> Mood.BUSY
            listOf("不想说", "随便", "哦", "嗯嗯", "呵呵", "再说吧").any { it in s } -> Mood.COLD
            listOf("吃醋", "和谁", "别的女生", "女朋友", "在干嘛").any { it in s } -> Mood.JEALOUS
            listOf("出来", "见面", "周末", "约", "吃饭", "看电影").any { it in s } -> Mood.INVITE
            listOf("好看", "帅", "可爱", "喜欢你", "夸").any { it in s } -> Mood.PRAISE
            listOf("想你", "喜欢", "心动", "爱你", "想我").any { it in s } -> Mood.FLIRT
            listOf("为什么", "怎么了", "真的吗", "？", "?").any { it in s } -> Mood.DAILY
            else -> Mood.DAILY
        }
    }

    private fun generate() {
        if (!::resultArea.isInitialized) return
        resultArea.removeAllViews()
        val mood = detectMood(sourceText)
        val generated = mutableListOf<String>()
        var attempts = 0
        while (generated.size < 3 && attempts++ < 40) {
            val line = makeReply(mood)
            if (line !in recent && line !in generated) generated.add(line)
        }
        if (generated.isEmpty()) generated.add(makeReply(mood))
        generated.forEachIndexed { index, phrase ->
            resultArea.addView(Button(this).apply {
                text = "${index + 1}.  $phrase"
                textSize = 13f
                setOnClickListener {
                    currentInputConnection?.commitText(phrase, 1)
                    recent.addLast(phrase)
                    while (recent.size > 18) recent.removeFirst()
                }
            })
        }
        val label = TextView(this).apply {
            text = "判断场景：${moodLabel(mood)}  ·  风格：$selectedStyle"
            setTextColor(gold); textSize = 11f; setPadding(6, 5, 6, 0)
        }
        resultArea.addView(label, 0)
    }

    private fun moodLabel(m: Mood) = when (m) {
        Mood.FLIRT -> "暧昧互动"; Mood.BUSY -> "忙碌回应"; Mood.UPSET -> "情绪低落"
        Mood.APOLOGY -> "矛盾缓和"; Mood.COLD -> "对方偏冷淡"; Mood.JEALOUS -> "吃醋试探"
        Mood.INVITE -> "邀约互动"; Mood.PRAISE -> "夸奖回应"; Mood.CONFESSION -> "表达喜欢"
        Mood.COMFORT -> "关心安慰"; else -> "日常聊天"
    }

    private fun makeReply(m: Mood): String {
        val r = Random.Default
        fun pick(vararg values: String) = values[r.nextInt(values.size)]
        val gentle = selectedStyle == "温柔体贴"
        val bold = selectedStyle == "大胆直球"
        val funny = selectedStyle == "幽默俏皮"
        val flirty = selectedStyle == "自然暧昧"
        return when (m) {
            Mood.BUSY -> when {
                gentle -> pick("先忙你的，不用急着回我，忙完记得好好休息。", "知道你辛苦，别把自己累着，我等你有空再聊。")
                funny -> pick("准你先去忙，忙完记得回来领取我的想念。", "工作先赢，聊天这局我给你留着。")
                else -> pick("你先安心忙，等你空下来，我还想继续听你说话。", "再忙也要照顾好自己，我可不想你累坏了。", "我不催你，只是会期待你忙完第一个想起我。")
            }
            Mood.APOLOGY -> pick("我不想急着争对错，我更想先弄明白你为什么难受。", "如果刚才的话让你不舒服，我愿意认真听你说，也会好好改。", "比起把话说赢，我更在意我们能不能好好说话。", "你可以慢慢讲，我会听，不敷衍你。")
            Mood.COMFORT -> pick("今天已经够不容易了，别再对自己太苛刻，给自己一点时间。", "不一定要马上变开心，想说话的时候我在。", "隔着屏幕先给你一个抱抱，剩下的烦恼我们一点点拆开。", "你不用一直表现得很坚强，在我这里可以放松一点。")
            Mood.COLD -> pick("感觉你今天话不多，是累了还是有心事？愿意说的话我认真听。", "如果你想安静一会儿也没关系，我不会逼你，只是不想误会你。", "我不想靠猜来了解你，你愿意告诉我真实想法吗？", "那我先不打扰你，等你想聊的时候再来找我。")
            Mood.JEALOUS -> if (funny) pick("这是查岗吗？那我申请把今天的偏心名额留给你。", "别急着吃醋，我的注意力现在正认真看着你。") else pick("你是在意我吗？如果是，我其实有一点开心，但也想让你安心。", "我愿意把话说清楚，不想让你靠猜来获得安全感。", "你可以直接告诉我你的在意，我会认真回应。")
            Mood.INVITE -> if (bold) pick("那就别只停留在聊天了，找个时间见面，我想当面看看你。", "我来安排时间和地点，你只负责带着好心情出现。") else pick("听起来不错，我们找个彼此都舒服的时间，把聊天变成见面。", "我想去，不过比起去哪儿，我更在意是和谁一起。", "要不要把这个提议变成真的？我来想想安排。")
            Mood.PRAISE -> pick("被你这么一夸，我今天的好心情有着落了。", "你的眼光不错，不过我更想听听你还发现了我什么优点。", "这份夸奖我收下了，那我也认真夸夸你。", "你一夸我，我就有点想在你面前表现得更好。")
            Mood.FLIRT -> if (bold) pick("我承认，我对你不只是有一点好感。", "你再这样撩我，我可能就要认真追你了。", "别只负责让我心动，也给我一个靠近你的机会。") else pick("你这句话有点犯规，我刚刚真的偷偷开心了。", "我发现和你聊天，很容易把平常的一天变得特别。", "本来想克制一点，结果看到你消息还是会笑。", "你不用刻意可爱，你现在这样就挺让我心动。")
            Mood.CONFESSION -> pick("我对你的好感不是一时兴起，是想慢慢了解你、认真靠近你。", "我喜欢和你相处的感觉，也愿意用行动让你看到我的真诚。", "不想给你压力，只想坦诚告诉你：我确实越来越喜欢你。")
            Mood.DAILY -> when {
                funny -> pick("你这句话我认真看了三遍，主要是想多和你聊一会儿。", "我怀疑你有个隐藏技能：随便说句话都能让我接着聊。", "收到你的消息，今日份好心情自动续费。")
                gentle -> pick("听你这么说，我能理解。你愿意多讲一点吗？", "嗯，我在认真听，不急着给你下结论。", "你怎么想很重要，我想多了解一点你的感受。")
                flirty -> pick("你一出现，我的聊天列表就突然有了重点。", "本来没什么特别的事，看到你就想多聊几句。", "和你聊天这件事，我好像一直都不太容易腻。")
                else -> pick("那你接着说，我还挺想知道后面的。", "你这个角度挺有意思的，我之前还真没这么想过。", "比起随便给答案，我更想知道你真正怎么想。", "你说，我在听，而且不是礼貌性地听。")
            }
            Mood.UPSET -> pick("我先不急着劝你，想知道发生了什么，让你这么难受。", "你可以把情绪说出来，不用担心我觉得你麻烦。")
        }
    }
}
