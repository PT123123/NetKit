package com.netkit.tools.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger

object PortScanner {

    /**
     * TCP connect 扫描，多线程并发；onOpen/onProgress 在 IO 线程回调。
     */
    suspend fun scan(
        host: String,
        ports: List<Int>,
        timeoutMs: Int,
        threads: Int,
        onOpen: (Int) -> Unit,
        onProgress: (Int, Int) -> Unit
    ): List<Int> = withContext(Dispatchers.IO) {
        val addr = InetAddress.getByName(host)
        coroutineScope {
            val sem = Semaphore(threads.coerceIn(1, 512))
            val open = mutableListOf<Int>()
            val lock = Any()
            val done = AtomicInteger()
            ports.map { port ->
                async {
                    sem.withPermit {
                        try {
                            Socket().use { s ->
                                s.connect(InetSocketAddress(addr, port), timeoutMs)
                            }
                            synchronized(lock) { open.add(port) }
                            onOpen(port)
                        } catch (_: Exception) {
                        }
                        val d = done.incrementAndGet()
                        if (d % 64 == 0 || d == ports.size) onProgress(d, ports.size)
                    }
                }
            }.awaitAll()
            open.sorted()
        }
    }
}
