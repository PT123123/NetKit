package com.netkit.tools.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.netkit.tools.databinding.ActivityToolBinding

class ToolActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val type = ToolType.entries.getOrElse(
            intent.getIntExtra(EXTRA_TOOL, 0)
        ) { ToolType.WIFI }
        val b = ActivityToolBinding.inflate(layoutInflater)
        setContentView(b.root)
        drawBehindSystemBars()
        b.toolbar.applyStatusBarPadding()
        b.container.applyNavigationBarPadding()

        b.toolbar.title = getString(type.titleRes)
        b.toolbar.setNavigationOnClickListener { finish() }

        if (savedInstanceState == null) {
            val fragment: Fragment = type.fragmentClass.getDeclaredConstructor().newInstance()
            supportFragmentManager.beginTransaction()
                .replace(b.container.id, fragment)
                .commit()
        }
    }

    companion object {
        const val EXTRA_TOOL = "tool"
    }
}
