package com.example.floodrescue

import com.example.floodrescue.domain.Eta
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** ข้อ e: ชุดเดียวกับเว็บ (web/test/vectors/eta.json) */
class EtaTest {
    @Test fun sharedVectors() {
        val v = JSONObject(File("../web/test/vectors/eta.json").readText())
        val d = v.getJSONArray("distance")
        for (i in 0 until d.length()) {
            val c = d.getJSONObject(i); val f = c.getJSONArray("from"); val t = c.getJSONArray("to")
            val km = Eta.roadKm(f.getDouble(0), f.getDouble(1), t.getDouble(0), t.getDouble(1))
            assertEquals(c.getDouble("roadKm"), km, 0.0005)
            assertEquals(c.getInt("etaMin"), Eta.etaMin(km))
        }
        val p = v.getJSONArray("progress")
        for (i in 0 until p.length()) { val c = p.getJSONObject(i); assertEquals(c.getDouble("p"), Eta.progress(c.getDouble("first"), c.getDouble("now")), 1e-9) }
    }
}
