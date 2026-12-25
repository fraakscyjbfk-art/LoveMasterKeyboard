package com.lovemaster.keyboard

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.widget.*

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = 1; setPadding(28, 36, 28, 28); setBackgroundColor(0xFF101010.toInt()) }
        fun text(s: String, size: Float) = TextView(this).apply { text=s; textSize=size; setTextColor(0xFFFFD875.toInt()); setPadding(0,12,0,12) }
        root.addView(text("♥ 恋爱键盘", 28f))
        root.addView(text("离线轻量情话助手 · 黑金版", 16f))
        root.addView(text("启用步骤：先启用键盘，再切换为当前输入法。", 15f))
        root.addView(Button(this).apply { text="1. 启用恋爱键盘"; setOnClickListener { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) } })
        root.addView(Button(this).apply { text="2. 选择恋爱键盘"; setOnClickListener { (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker() } })
        root.addView(text("提示：本版本使用本地关键词规则推荐回复，不联网、不上传聊天内容。暂不包含完整拼音输入引擎。", 14f))
        setContentView(root)
    }
}
