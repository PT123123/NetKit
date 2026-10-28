package com.netkit.tools.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

object PacketSender {

    suspend fun sendTcp(
        host: String,
        port: Int,
        payload: ByteArray,
        timeoutMs: Int,
        onLine: (String) -> Unit
    ): ByteArray? = withContext(Dispatchers.IO) {
        onLine("TCP 连接 $host:$port（超时 ${timeoutMs}ms）…")
        val addr = InetSocketAddress(InetAddress.getByName(host), port)
        Socket().use { s ->
            s.soTimeout = timeoutMs
            s.connect(addr, timeoutMs)
            onLine("已连接，发送 ${payload.size} 字节")
            s.getOutputStream().apply {
                write(payload)
                flush()
            }
            val buf = ByteArray(65536)
            val out = ByteArrayOutputStream()
            try {
                val ins = s.getInputStream()
                while (true) {
                    val n = ins.read(buf)
                    if (n < 0) {
                        onLine("对端关闭连接")
                        break
                    }
                    out.write(buf, 0, n)
                    onLine("收到 $n 字节")
                    if (out.size() > 262144) {
                        onLine("响应超过 256KB，停止接收")
                        break
                    }
                }
            } catch (_: SocketTimeoutException) {
                onLine("等待响应超时（${timeoutMs}ms）")
            }
            out.toByteArray().takeIf { it.isNotEmpty() }
        }
    }

    suspend fun sendUdp(
        host: String,
        port: Int,
        payload: ByteArray,
        timeoutMs: Int,
        onLine: (String) -> Unit
    ): ByteArray? = withContext(Dispatchers.IO) {
        onLine("UDP 发送到 $host:$port（超时 ${timeoutMs}ms）…")
        val addr = InetAddress.getByName(host)
        DatagramSocket().use { s ->
            s.soTimeout = timeoutMs
            s.send(DatagramPacket(payload, payload.size, addr, port))
            onLine("已发送 ${payload.size} 字节")
            val buf = ByteArray(65536)
            val pkt = DatagramPacket(buf, buf.size)
            try {
                s.receive(pkt)
                val data = pkt.data.copyOfRange(0, pkt.length)
                onLine("收到 ${pkt.length} 字节（来自 ${pkt.address.hostAddress}:${pkt.port}）")
                data
            } catch (_: SocketTimeoutException) {
                onLine("等待响应超时（${timeoutMs}ms），UDP 无响应不代表失败")
                null
            }
        }
    }
}
