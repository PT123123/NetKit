package com.netkit.tools.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.netkit.tools.R
import com.netkit.tools.databinding.ActivityMainBinding
import com.netkit.tools.databinding.ItemToolBinding

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        drawBehindSystemBars()
        b.toolbar.applyStatusBarPadding()
        b.recycler.applyNavigationBarPadding()

        b.recycler.layoutManager =
            GridLayoutManager(this, resources.getInteger(R.integer.tool_grid_span))
        b.recycler.adapter = ToolsAdapter { type ->
            startActivity(
                Intent(this, ToolActivity::class.java).putExtra(ToolActivity.EXTRA_TOOL, type.ordinal)
            )
        }
    }

    private class ToolsAdapter(
        val onClick: (ToolType) -> Unit
    ) : RecyclerView.Adapter<ToolsAdapter.VH>() {

        private val items = ToolType.entries.toList()

        class VH(val binding: ItemToolBinding) : RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(ItemToolBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.binding.ivIcon.setImageResource(item.iconRes)
            holder.binding.tvTitle.setText(item.titleRes)
            holder.binding.tvSub.setText(item.subRes)
            holder.binding.root.setOnClickListener { onClick(item) }
        }
    }
}
