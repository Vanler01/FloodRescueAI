package com.example.floodrescue.domain

/** geohash: บอก "แถวไหน" แบบหยาบ (5 หลัก ≈ 5×5 กม.) โดยไม่บอกบ้าน */
object Geohash {
    private const val B32 = "0123456789bcdefghjkmnpqrstuvwxyz"

    fun encode(lat: Double, lng: Double, precision: Int = 5): String {
        val latR = doubleArrayOf(-90.0, 90.0); val lngR = doubleArrayOf(-180.0, 180.0)
        val sb = StringBuilder(); var bit = 0; var ch = 0; var even = true
        while (sb.length < precision) {
            val r = if (even) lngR else latR; val v = if (even) lng else lat
            val mid = (r[0] + r[1]) / 2
            if (v >= mid) { ch = (ch shl 1) or 1; r[0] = mid } else { ch = ch shl 1; r[1] = mid }
            even = !even
            if (++bit == 5) { sb.append(B32[ch]); bit = 0; ch = 0 }
        }
        return sb.toString()
    }

    data class Cell(val lat: Double, val lng: Double, val dLat: Double, val dLng: Double)

    fun decode(hash: String): Cell {
        val latR = doubleArrayOf(-90.0, 90.0); val lngR = doubleArrayOf(-180.0, 180.0); var even = true
        for (c in hash) {
            val v = B32.indexOf(c)
            for (b in 4 downTo 0) {
                val r = if (even) lngR else latR; val mid = (r[0] + r[1]) / 2
                if ((v shr b) and 1 == 1) r[0] = mid else r[1] = mid
                even = !even
            }
        }
        return Cell((latR[0] + latR[1]) / 2, (lngR[0] + lngR[1]) / 2, latR[1] - latR[0], lngR[1] - lngR[0])
    }

    /** ช่องตัวเอง + 8 ช่องรอบ ๆ */
    fun neighbors9(hash: String): List<String> {
        val c = decode(hash)
        return buildSet {
            for (a in -1..1) for (b in -1..1) add(encode(c.lat + a * c.dLat, c.lng + b * c.dLng, hash.length))
        }.toList()
    }
}
