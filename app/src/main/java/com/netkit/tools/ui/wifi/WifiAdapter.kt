package com.netkit.tools.ui.wifi

import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.netkit.tools.R
import com.netkit.tools.databinding.ItemApBinding

class WifiAdapter : ListAdapter<ApInfo, WifiAdapter.VH>(DIFF) {

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<ApInfo>() {
            override fun areItemsTheSame(a: ApInfo, b: ApInfo) = a.bssid == b.bssid
            override fun areContentsTheSame(a: ApInfo, b: ApInfo) = a == b
        }
    }

    class VH(val binding: ItemApBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemApBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val ap = getItem(position)
        val ctx = holder.binding.root.context
        with(holder.binding) {
            tvRssi.text = "${ap.rssi}"
            val colorRes = when {
                ap.rssi >= -60 -> R.color.signal_good
                ap.rssi >= -75 -> R.color.signal_mid
                else -> R.color.signal_weak
            }
            tvRssi.setTextColor(ContextCompat.getColor(ctx, colorRes))
            tvSsid.text = ap.ssid
            tvBssid.text = ap.bssid
            tvInfo.text = ap.infoLine
        }
    }
}
