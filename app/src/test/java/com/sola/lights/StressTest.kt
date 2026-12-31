package com.sola.lights

import com.sola.lights.protocol.Tone
import com.sola.lights.protocol.ZenggePacketCodec
import com.sola.lights.transport.ToneQueue
import com.sola.lights.transport.WifiBulbTransport
import java.net.ServerSocket
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Arrastrar un control muy rápido no debe saturar el enlace ni perder el final. */
class StressTest {
    private fun tone(i: Int) = Tone.Rgb(i % 256, 0, 0)

    @Test fun dragSendsFewOneAtATimeAndKeepsTheLast() = runBlocking {
        val scope = CoroutineScope(coroutineContext + Job())
        val sent = mutableListOf<Pair<Tone, Boolean>>()
        var busy = 0
        var mostAtOnce = 0
        val queue = ToneQueue(scope, gapMs = 20) { tone, final ->
            mostAtOnce = maxOf(mostAtOnce, ++busy)
            delay(10)
            sent += tone to final
            busy--
        }
        repeat(300) {
            queue.offer(tone(it), final = false)
            delay(1)
        }
        queue.offer(tone(999), final = true)
        delay(150)
        scope.cancel()

        assertEquals(1, mostAtOnce)
        assertTrue("envió ${sent.size}", sent.size < 60)
        assertEquals(tone(999) to true, sent.last())
    }

    @Test fun clearDropsWhatWasNotSent() = runBlocking {
        val scope = CoroutineScope(coroutineContext + Job())
        val sent = mutableListOf<Tone>()
        val queue = ToneQueue(scope, gapMs = 50) { tone, _ -> sent += tone }
        queue.offer(tone(1), final = false)
        delay(10)
        queue.offer(tone(2), final = false)
        queue.clear()
        delay(100)
        scope.cancel()

        assertEquals(listOf<Tone>(tone(1)), sent)
    }

    @Test fun dragOverTcpKeepsOneConnectionAndEndsOnTheLastValue() = runBlocking {
        val query = ZenggePacketCodec.stateQuery()
        val reply = ByteArray(14).also {
            it[0] = 0x81.toByte()
            it[2] = 0x23
            it[13] = (0 until 13).sumOf { i -> it[i].toInt() and 0xFF }.toByte()
        }
        val commands = Collections.synchronizedList(mutableListOf<ByteArray>())
        val open = AtomicInteger()
        val mostOpen = AtomicInteger()
        val server = ServerSocket(0)
        thread(isDaemon = true) {
            runCatching {
                while (true) {
                    val socket = server.accept()
                    mostOpen.accumulateAndGet(open.incrementAndGet(), ::maxOf)
                    // Atiende de a una: si el cliente abriera varias a la vez, se vería.
                    socket.use {
                        val chunk = ByteArray(64)
                        while (true) {
                            val read = it.getInputStream().read(chunk)
                            if (read < 0) break
                            val data = chunk.copyOf(read)
                            if (data.contentEquals(query)) it.getOutputStream().write(reply)
                            else commands += data
                        }
                        open.decrementAndGet()
                    }
                }
            }
        }

        val scope = CoroutineScope(coroutineContext + Job())
        val wifi = WifiBulbTransport("127.0.0.1", {}, server.localPort)
        val queue = ToneQueue(scope) { tone, final ->
            if (!final) wifi.preview(tone)
            else (tone as Tone.Rgb).let { wifi.setColor(it.r, it.g, it.b) }
        }
        repeat(200) {
            queue.offer(tone(it), final = false)
            delay(5)
        }
        queue.offer(tone(250), final = true)
        delay(900)
        scope.cancel()
        server.close()

        assertEquals(1, mostOpen.get())
        // Cerca de un segundo de arrastre: unas pocas órdenes por segundo, no 200.
        assertTrue("envió ${commands.size}", commands.size in 2..25)
        assertArrayEquals(ZenggePacketCodec.command(tone(250)), commands.last())
    }
}
