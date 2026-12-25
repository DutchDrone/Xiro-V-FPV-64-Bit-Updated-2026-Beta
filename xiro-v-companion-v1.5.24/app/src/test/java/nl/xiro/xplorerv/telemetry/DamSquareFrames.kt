package nl.xiro.xplorerv.telemetry

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Synthetic Dam Square UDP :6800 frames only. Never real user GPS. */
object DamSquareFrames {
    const val LAT = 52.37310f
    const val LON = 4.89250f
    const val HOME_LAT = 52.37280f
    const val HOME_LON = 4.89960f

    fun valid(
        batteryPct: Int = 44,
        utcSecond: Int = 1,
        headingDeg: Double = -178.02,
        lat: Float = LAT,
        lon: Float = LON,
        homeLat: Float = HOME_LAT,
        homeLon: Float = HOME_LON,
        satellitesHint: Int = 5,
    ): ByteArray {
        val buf = ByteArray(XiroTelemetryDecoder.FRAME_LEN)
        buf[0] = 0x0A
        buf[1] = 0x62
        buf[2] = 0x01
        putLeFloat(buf, 3, lat)
        putLeFloat(buf, 7, lon)
        putLeFloat(buf, 11, homeLon)
        putLeFloat(buf, 15, homeLat)
        putLeFloat(buf, 19, Math.toRadians(headingDeg).toFloat())
        buf[23] = satellitesHint.toByte()
        buf[24] = 26
        buf[25] = 12
        buf[26] = 25
        buf[27] = 10
        buf[28] = 0
        buf[29] = utcSecond.toByte()
        buf[31] = 150.toByte()
        buf[32] = 157.toByte()
        buf[33] = 150.toByte()
        buf[34] = 149.toByte()
        buf[35] = 149.toByte()
        buf[36] = 153.toByte()
        buf[37] = 152.toByte()
        buf[43] = 4
        buf[52] = batteryPct.toByte()
        buf[54] = 3
        buf[69] = 12
        buf[70] = 9
        buf[83] = 29
        ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(86, (headingDeg * 100.0).toInt().toShort())
        buf[97] = XiroTelemetryDecoder.checksum(buf).toByte()
        return buf
    }

    fun putLeFloat(target: ByteArray, offset: Int, value: Float) {
        val bits = value.toRawBits()
        target[offset] = bits.toByte()
        target[offset + 1] = (bits shr 8).toByte()
        target[offset + 2] = (bits shr 16).toByte()
        target[offset + 3] = (bits shr 24).toByte()
    }

    fun hex(frame: ByteArray): String = frame.joinToString("") { "%02x".format(it) }

    fun gpsFloatBytes(frame: ByteArray): ByteArray = frame.copyOfRange(3, 19)
}
