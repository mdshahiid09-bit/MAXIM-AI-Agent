package com.maxim.jarvis.core.database.converter

import kotlinx.datetime.Instant
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class ConvertersTest {

    private val converters = Converters()

    @Test
    fun `date conversion roundtrips and handles null`() {
        val nowMillis = 1_764_130_000_000L
        val date = Date(nowMillis)

        assertEquals(nowMillis, converters.fromDate(date))
        assertEquals(date, converters.toDate(nowMillis))
        assertNull(converters.fromDate(null))
        assertNull(converters.toDate(null))
    }

    @Test
    fun `instant conversion roundtrips and handles null`() {
        val epochMillis = 1_764_130_000_123L
        val instant = Instant.fromEpochMilliseconds(epochMillis)

        assertEquals(epochMillis, converters.fromInstant(instant))
        assertEquals(instant, converters.toInstant(epochMillis))
        assertNull(converters.fromInstant(null))
        assertNull(converters.toInstant(null))
    }

    @Test
    fun `string list conversion roundtrips and handles blank or malformed input`() {
        val items = listOf("kotlin", "android", "room")
        val encoded = converters.fromStringList(items)

        assertEquals("""["kotlin","android","room"]""", encoded)
        assertEquals(items, converters.toStringList(encoded))
        assertNull(converters.fromStringList(null))
        assertNull(converters.toStringList(null))
        assertEquals(emptyList<String>(), converters.toStringList(""))
        assertEquals(emptyList<String>(), converters.toStringList("not-json"))
    }

    @Test
    fun `string map conversion roundtrips and handles blank or malformed input`() {
        val map = mapOf("mode" to "coding", "lang" to "en")
        val encoded = converters.fromStringMap(map)

        assertEquals(map, converters.toStringMap(encoded))
        assertNull(converters.fromStringMap(null))
        assertNull(converters.toStringMap(null))
        assertEquals(emptyMap<String, String>(), converters.toStringMap("  "))
        assertEquals(emptyMap<String, String>(), converters.toStringMap("{bad"))
    }

    @Test
    fun `json object conversion roundtrips and handles invalid json`() {
        val obj = JsonObject(mapOf("interval" to JsonPrimitive("daily"), "enabled" to JsonPrimitive(true)))
        val encoded = converters.fromJsonObject(obj)

        assertEquals(obj, converters.toJsonObject(encoded))
        assertNull(converters.fromJsonObject(null))
        assertNull(converters.toJsonObject(null))
        assertNull(converters.toJsonObject(""))
        assertNull(converters.toJsonObject("[]"))
    }

    @Test
    fun `companion json helpers parse safely`() {
        val listJson = Converters.encodeStringList(listOf("/tmp/a.png", "/tmp/b.pdf"))
        assertEquals(listOf("/tmp/a.png", "/tmp/b.pdf"), Converters.decodeStringList(listJson))
        assertTrue(Converters.decodeStringList(null).isEmpty())

        val array = Converters.parseJsonArray("""[{"step":1}]""")
        assertEquals(1, array.size)
        assertEquals(JsonArray(emptyList()), Converters.parseJsonArray("{}"))
    }
}
