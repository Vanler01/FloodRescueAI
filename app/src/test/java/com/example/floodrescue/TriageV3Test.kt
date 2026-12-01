package com.example.floodrescue

import com.example.floodrescue.domain.IncidentDraft
import com.example.floodrescue.domain.KeywordExtractor
import com.example.floodrescue.domain.SITUATIONS
import com.example.floodrescue.domain.TriagePolicy
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** TriagePolicy v3: ชุดเคสเดียวกับเว็บ (web/test/vectors/triage_v3.json) — ผลต้องตรงกันทุกเคส */
class TriageV3Test {
    private fun JSONObject.intOrNull(k: String): Int? = if (has(k) && !isNull(k)) getInt(k) else null
    private fun JSONArray.strings() = List(length()) { getString(it) }

    /** ข้อความ → ตัวจับคำ แล้วทับด้วยช่องที่กดปุ่ม (form) — ตรงกับ draftFor() ใน web/test/triage.test.js */
    private fun draftFor(c: JSONObject): IncidentDraft {
        var d = KeywordExtractor.extract(c.getString("text"))
        val f = c.optJSONObject("form") ?: return d.validated()
        if (f.optBoolean("noVulnerable")) d = d.withNoVulnerable()
        if (f.has("elders")) d = d.copy(elders = f.intOrNull("elders"))
        if (f.has("children")) d = d.copy(children = f.intOrNull("children"))
        if (f.has("bedridden")) d = d.copy(bedridden = f.intOrNull("bedridden"))
        if (f.has("cannotSelfHelp")) d = d.copy(cannotSelfHelp = f.intOrNull("cannotSelfHelp"))
        if (f.has("totalPeople")) d = d.copy(totalPeople = f.intOrNull("totalPeople"))
        if (f.has("diseases")) d = d.copy(diseases = f.getJSONArray("diseases").strings())
        if (f.has("hazards")) d = d.copy(hazards = (d.hazards + f.getJSONArray("hazards").strings()).distinct())
        return d.validated()
    }

    @Test fun sharedCases() {
        val cases = JSONObject(File("../web/test/vectors/triage_v3.json").readText()).getJSONArray("cases")
        assertTrue(cases.length() >= 20)
        val fails = mutableListOf<String>()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val e = c.getJSONObject("expect")
            val d = draftFor(c)
            val t = TriagePolicy.evaluate(d)
            fun check(k: String, actual: Any?) { if (e.has(k) && e.get(k).toString() != actual.toString()) fails += "${c.getString("id")}: $k=${actual} want ${e.get(k)}" }
            check("priority", t.priority.name)
            check("score", t.score)
            check("incomplete", t.incomplete)
            check("elders", d.elders)
            check("children", d.children)
            check("totalPeople", d.totalPeople)
            check("water", d.water)
            if (e.has("situations")) {
                val got = d.hazards.filter { it in SITUATIONS }
                if (got != e.getJSONArray("situations").strings()) fails += "${c.getString("id")}: situations=$got want ${e.get("situations")}"
            }
        }
        assertEquals("", fails.joinToString("\n"))
    }

    @Test fun equipmentKeysRenderToThaiText() {
        val th = JSONObject(File("../i18n/th/common.json").readText())
        val cases = JSONObject(File("../web/test/vectors/triage_v3.json").readText()).getJSONArray("cases")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val t = TriagePolicy.evaluate(draftFor(c))
            assertEquals(c.getString("id"), t.equipment.size, t.equipmentKeys.size)
            t.equipmentKeys.forEachIndexed { j, e ->
                assertTrue("missing ${e.key}", th.has(e.key))
                val r = Regex("\\{(\\w+)\\}").replace(th.getString(e.key)) { m -> e.args[m.groupValues[1]] ?: m.value }
                assertEquals("${c.getString("id")} ${e.key}", t.equipment[j], r)
            }
        }
    }
}
