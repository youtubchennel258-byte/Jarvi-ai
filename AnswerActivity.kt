package com.gurvex.jarvis

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class AnswerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val value = intent.getStringExtra("answer") ?: "कोई जवाब उपलब्ध नहीं है"
        setContentView(TextView(this).apply {
            text = value
            textSize = 22f
            setPadding(32, 48, 32, 32)
        })
    }
}
