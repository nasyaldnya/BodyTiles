package io.github.nasyaldnya.bodytiles

import io.github.nasyaldnya.bodytiles.design.BackdropType
import io.github.nasyaldnya.bodytiles.design.CardSize
import io.github.nasyaldnya.bodytiles.design.Cards
import io.github.nasyaldnya.bodytiles.design.DesignCodec
import io.github.nasyaldnya.bodytiles.design.DesignException
import io.github.nasyaldnya.bodytiles.design.DesignProblem
import io.github.nasyaldnya.bodytiles.design.EditorState
import io.github.nasyaldnya.bodytiles.design.ElementType
import io.github.nasyaldnya.bodytiles.design.Palettes
import io.github.nasyaldnya.bodytiles.metrics.Metrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class EditorStateTest {
    private fun blank(c: Int = 4, r: Int = 4) = EditorState(EditorState.blank("x", c, r, Palettes.sand))

    @Test fun `every shape can be added to an empty card`() {
        for (type in ElementType.entries) assertNull(type.name, DesignCodec.validate(blank().add(type, "Text")!!.design))
    }

    @Test fun `a full card refuses more`() {
        var s = blank(1, 1).add(ElementType.VALUE, "")!!
        assertNull(s.add(ElementType.VALUE, ""))
        s = s.remove("e1")
        assertEquals("e1", s.add(ElementType.ICON, "")!!.selected)
    }

    @Test fun `moving onto a neighbour swaps them and undo restores both`() {
        val s = blank().add(ElementType.VALUE, "")!!.add(ElementType.VALUE, "")!!
        val before = s.design
        val a = before.elements[0]
        val b = before.elements[1]
        val after = s.move(a.id, b.x, b.y)
        assertEquals(b.x to b.y, after.design.elements[0].let { it.x to it.y })
        assertEquals(a.x to a.y, after.design.elements[1].let { it.x to it.y })
        assertEquals(before, after.undo().design)
        assertEquals(after.design, after.undo().redo().design)
    }

    @Test fun `overlapping resize changes nothing`() {
        val s = blank().add(ElementType.VALUE, "")!!.add(ElementType.VALUE, "")!!
        assertSame(s, s.resize("e1", 4, 4))
    }

    @Test fun `changing the reading picks a drawing that fits`() {
        val s = blank().add(ElementType.RING, "")!!
        assertEquals(ElementType.RIBBON, s.setMetric("e1", Metrics["sleep.stages"]!!).element!!.type)
        assertEquals(ElementType.RING, s.setMetric("e1", Metrics["steps.today"]!!).element!!.type)
    }

    @Test fun `random editing never produces an invalid design`() {
        val random = Random(7)
        repeat(60) {
            var s = blank(8, 4)
            repeat(80) {
                val id = s.design.elements.randomOrNull(random)?.id ?: "none"
                s = when (random.nextInt(8)) {
                    0, 1 -> s.add(ElementType.entries.random(random), "t") ?: s
                    2 -> s.move(id, random.nextInt(-2, 10), random.nextInt(-2, 6))
                    3 -> if (id == "none") s else s.resize(id, random.nextInt(-1, 10), random.nextInt(-1, 6))
                    4 -> s.setMetric(id, Metrics.all.random(random))
                    5 -> s.setBackdrop(listOf(null, BackdropType.TIDE, BackdropType.CONTOUR).random(random))
                    6 -> if (random.nextInt(4) == 0) s.remove(id) else s.undo()
                    else -> s.redo()
                }
                assertNull(DesignCodec.validate(s.design))
                assertEquals(s.design, DesignCodec.decode(DesignCodec.encode(s.design)))
            }
        }
    }

    @Test fun `every dashboard card is a valid design`() {
        for (m in Metrics.all) for (size in CardSize.entries) assertNull("${m.id} $size", DesignCodec.validate(Cards.design(m, size, "x", Palettes.graphite)))
        assertTrue(Cards.defaults.all { (id, _) -> Cards.offered.any { it.id == id } })
    }

    @Test fun `hostile files are refused with a reason`() {
        val good = DesignCodec.encode(blank().add(ElementType.VALUE, "")!!.design)
        fun problem(text: String) = assertThrows(DesignException::class.java) { DesignCodec.decode(text) }.problem
        assertEquals(DesignProblem.DAMAGED, problem("nope"))
        assertEquals(DesignProblem.DAMAGED, problem("[]"))
        assertEquals(DesignProblem.DAMAGED, problem(good.replaceFirst("{", "{\"apiKey\":\"x\",")))
        assertEquals(DesignProblem.NEWER_VERSION, problem(good.replace("\"schemaVersion\": 1", "\"schemaVersion\": 2")))
        assertEquals(DesignProblem.TOO_LARGE, problem(" ".repeat(70_000)))
        assertEquals(DesignProblem.OUTSIDE_GRID, problem(good.replace("\"w\": 2", "\"w\": 2147483647")))
        assertEquals(DesignProblem.BAD_GRID, problem(good.replace("\"columns\": 4", "\"columns\": 0")))
        assertEquals(DesignProblem.DAMAGED, problem("{\"schemaVersion\":{}}"))
        assertEquals(DesignProblem.DAMAGED, problem("[".repeat(20_000)))
    }
}
