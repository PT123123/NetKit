package com.netkit.tools.ui

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.netkit.tools.R
import com.netkit.tools.databinding.FragmentConsoleBinding
import com.netkit.tools.net.NetUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 控制台类工具的通用基类：输入区 + 运行/停止 + 等宽输出区。
 */
abstract class ConsoleFragment : Fragment(R.layout.fragment_console) {

    private var _b: FragmentConsoleBinding? = null
    protected val b get() = _b!!
    private var job: Job? = null
    private val buffer = StringBuilder()
    private val bufferLock = Any()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentConsoleBinding.bind(view)
        configureFields()
        b.btnRun.setOnClickListener { startRun() }
        b.btnStop.setOnClickListener { job?.cancel() }
    }

    /** 配置各输入框的提示、默认值与下拉选项 */
    protected abstract fun configureFields()

    /** 执行工具逻辑；用 emit() 输出，协程取消时会中断 */
    protected abstract suspend fun runTool()

    /** 线程安全输出一行 */
    protected fun emit(line: String) {
        synchronized(bufferLock) { buffer.append(line).append('\n') }
        view?.post {
            if (_b != null) {
                b.tvOutput.text = buffer.toString()
                b.outputScroll.post { b.outputScroll.fullScroll(View.FOCUS_DOWN) }
            }
        }
    }

    private fun startRun() {
        if (job?.isActive == true) return
        synchronized(bufferLock) {
            buffer.append("\n──── ${NetUtils.nowHms()} ────\n")
        }
        b.tvOutput.text = buffer.toString()
        b.btnRun.isEnabled = false
        b.btnStop.isEnabled = true
        job = lifecycleScope.launch {
            try {
                runTool()
            } catch (e: CancellationException) {
                emit("■ 已停止")
            } catch (e: Exception) {
                emit("■ 错误: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                b.btnRun.isEnabled = true
                b.btnStop.isEnabled = false
            }
        }
    }

    protected fun setupDropdown(actv: AutoCompleteTextView, options: List<String>, defaultIdx: Int = 0) {
        actv.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, options)
        )
        actv.setText(options.getOrElse(defaultIdx) { options.first() }, false)
    }

    protected fun host(): String = b.etHost.text?.toString()?.trim().orEmpty()

    protected fun p1(): String = b.etP1.text?.toString()?.trim().orEmpty()

    protected fun p2(): String = b.etP2.text?.toString()?.trim().orEmpty()

    protected fun payload(): String = b.etPayload.text?.toString()?.trim().orEmpty()

    override fun onDestroyView() {
        job?.cancel()
        _b = null
        super.onDestroyView()
    }
}
