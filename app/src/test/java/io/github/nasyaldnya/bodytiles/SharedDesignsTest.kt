package io.github.nasyaldnya.bodytiles

import io.github.nasyaldnya.bodytiles.design.DesignCodec
import io.github.nasyaldnya.bodytiles.design.ElementType
import io.github.nasyaldnya.bodytiles.metrics.Metrics
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Every design in the repository passes the same check as an import, and uses metrics that exist. */
class SharedDesignsTest {
    private val folder = File("../designs")

    @Test fun `shared designs are valid`() {
        val files = folder.listFiles { f -> f.extension == "json" && f.name != "schema.json" }!!
        assertTrue(files.isNotEmpty())
        for (file in files) {
            val design = DesignCodec.decode(file.readText())
            assertTrue(file.name, design.metricIds.all { Metrics[it] != null })
        }
    }

    @Test fun `the published schema lists every shape`() {
        val element = Json.parseToJsonElement(File(folder, "schema.json").readText()).jsonObject["\$defs"]!!.jsonObject["element"]!!.jsonObject
        val shapes = element["properties"]!!.jsonObject["type"]!!.jsonObject["enum"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(ElementType.serializer().descriptor.elementNames.toList(), shapes)
    }
}
