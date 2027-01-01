package com.sola.lights.protocol

/** LEDnetWF / Zengge. */
object ZenggePacketCodec : BulbCodec {
    override fun power(on: Boolean) = ZenggePacketBuilder.power(on)

    override fun fadeOff() = ZenggePacketBuilder.fadeOff()

    override fun command(tone: Tone) = when (tone) {
        is Tone.Rgb -> ZenggePacketBuilder.color(tone.r, tone.g, tone.b)
        is Tone.White -> ZenggePacketBuilder.white(tone.warmth, tone.brightness)
        Tone.Candle -> ZenggePacketBuilder.candle()
    }

    override fun stateQuery() = ZenggePacketBuilder.stateQuery()

    override fun stateOf(tone: Tone) = when (tone) {
        is Tone.Rgb -> BulbState(true, tone.r, tone.g, tone.b, 0, 0)
        Tone.Candle -> ZenggePacketBuilder.CANDLE.first().let { (r, g, b) ->
            BulbState(true, r, g, b, 0, 0, pattern = true)
        }
        is Tone.White -> command(tone).let {
            BulbState(true, 0, 0, 0, it[4].toInt() and 0xFF, it[5].toInt() and 0xFF)
        }
    }

    override fun bleFrame(seq: Int, payload: ByteArray) = ZenggePacketBuilder.bleFrame(seq, payload)

    override fun readNotification(data: ByteArray) =
        Reading(BulbState.parsePower(data), BulbState.parseNotification(data))

    override fun streamReader(onPower: (Boolean) -> Unit): StreamReader {
        val parser = LanStreamParser(onPower)
        return StreamReader(parser::feed)
    }
}
