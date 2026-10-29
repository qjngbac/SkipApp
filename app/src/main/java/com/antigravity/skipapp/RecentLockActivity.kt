package com.antigravity.skipapp

import android.app.Activity
import android.os.Bundle
import android.view.View

/** 单独的最近任务卡片，只有用户主动打开时才出现。 */
class RecentLockActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_recent_lock)
        findViewById<View>(R.id.button_recent_lock_done).setOnClickListener {
            moveTaskToBack(true)
        }
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        if (!moveTaskToBack(true)) super.onBackPressed()
    }
}
