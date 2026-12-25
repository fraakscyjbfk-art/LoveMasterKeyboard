package com.lovemaster.keyboard

import android.inputmethodservice.InputMethodService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.view.View
import android.view.inputmethod.InputConnection
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class LoveImeService : InputMethodService() {
    private val gold = Color.rgb(255, 211, 112)
    private val dark = Color.rgb(18, 18, 18)
    private val replies = listOf(
        "暧昧" to listOf("你这样说，我会忍不住心动。", "那你要不要再靠近我一点？", "我发现我越来越期待你的消息了。"),
        "关心" to listOf("别太累了，记得照顾好自己。", "如果不开心，可以跟我说，我在。", "今天也要好好吃饭哦。"),
        "幽默" to listOf("收到！你的专属夸夸员已上线。", "你负责可爱，我负责心动。", "这句话我先收藏，反复心动。"),
        "表白" to listOf("我对你的喜欢不是一时兴起，是想认真走近你。", "我想把普通的日子，慢慢过成和你有关的日子。"),
        "哄人" to listOf("先给你一个抱抱，其他的我们慢慢说。", "我不想和你争输赢，我更在意你的感受。")
    )
    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(10,10,10,10); setBackgroundColor(dark) }
        val title = TextView(this).apply { text="♥ LOVE MASTER  ·  黑金情话键盘"; setTextColor(gold); textSize=16f; setPadding(8,8,8,12) }
        root.addView(title)
        val bar = LinearLayout(this)
        val read = Button(this).apply { text="读取剪贴板并推荐"; setOnClickListener { recommendFromClipboard(root) } }
        bar.addView(read, LinearLayout.LayoutParams(0, -2, 1f))
        val back = Button(this).apply { text="切回普通键盘"; setOnClickListener { requestHideSelf(0) } }
        bar.addView(back)
        root.addView(bar)
        replies.forEach { (category, items) ->
            val row = LinearLayout(this)
            val label = TextView(this).apply { text=category; setTextColor(gold); textSize=14f; setPadding(8,12,8,8) }
            row.addView(label, LinearLayout.LayoutParams(70,-2))
            items.take(2).forEach { phrase ->
                val b = Button(this).apply { text=phrase; textSize=12f; setOnClickListener { currentInputConnection?.commitText(phrase,1) } }
                row.addView(b, LinearLayout.LayoutParams(0,-2,1f))
            }
            root.addView(row)
        }
        return root
    }
    private fun recommendFromClipboard(root: LinearLayout) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val source = if (cm.hasPrimaryClip()) cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty() else ""
        val result = when {
            source.contains("累") || source.contains("忙") -> replies[1].second
            source.contains("想你") || source.contains("喜欢") -> replies[0].second
            source.contains("生气") || source.contains("难过") || source.contains("不开心") -> replies[4].second
            source.contains("?") || source.contains("？") -> replies[2].second
            else -> replies[0].second
        }
        root.removeViews(2, root.childCount - 2)
        val heading = TextView(this).apply { text=if(source.isBlank()) "剪贴板暂无文字，先看看这些回复：" else "根据剪贴板内容推荐："; setTextColor(gold); textSize=14f; setPadding(8,12,8,8) }
        root.addView(heading)
        result.forEach { phrase -> root.addView(Button(this).apply { text=phrase; setOnClickListener { currentInputConnection?.commitText(phrase,1) } }) }
        val categories = Button(this).apply { text="显示全部话术分类"; setOnClickListener { setInputView(onCreateInputView()) } }
        root.addView(categories)
    }
}
