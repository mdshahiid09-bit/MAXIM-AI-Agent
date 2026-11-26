package com.maxim.jarvis.core.database.converter

import androidx.room.TypeConverter
import kotlinx.datetime.Instant
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.util.Date

/**
 * Room [TypeConverter] collection and JSON serialization helpers for Date, Instant,
 * string collections, string maps, and structured JSON strings.
 */
class Converters {

    @TypeConverter
    fun fromDate(date: Date?): Long? = date?.time

    @TypeConverter
    fun toDate(timestamp: Long?): Date? = timestamp?.let(::Date)

    @TypeConverter
    fun fromInstant(instant: Instant?): Long? = instant?.toEpochMilliseconds()

    @TypeConverter
    fun toInstant(timestamp: Long?): Instant? = timestamp?.let(Instant::fromEpochMilliseconds)

    @TypeConverter
    fun fromStringList(list: List<String>?): String? =
        list?.let { json.encodeToString(stringListSerializer, it) }

    @TypeConverter
    fun toStringList(value: String?): List<String>? {
        if (value == null) return null
        if (value.isBlank()) return emptyList()
        return runCatching { json.decodeFromString(stringListSerializer, value) }
            .getOrDefault(emptyList())
    }

    @TypeConverter
    fun fromStringMap(map: Map<String, String>?): String? =
        map?.let { json.encodeToString(stringMapSerializer, it) }

    @TypeConverter
    fun toStringMap(value: String?): Map<String, String>? {
        if (value == null) return null
        if (value.isBlank()) return emptyMap()
        return runCatching { json.decodeFromString(stringMapSerializer, value) }
            .getOrDefault(emptyMap())
    }

    @TypeConverter
    fun fromJsonObject(jsonObject: JsonObject?): String? = jsonObject?.toString()

    @TypeConverter
    fun toJsonObject(value: String?): JsonObject? {
        if (value.isNullOrBlank()) return null
        return runCatching { json.parseToJsonElement(value) as? JsonObject }.getOrNull()
    }

    companion object {
        val json: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            isLenient = true
        }

        private val stringListSerializer = ListSerializer(String.serializer())
        private val stringMapSerializer = MapSerializer(String.serializer(), String.serializer())

        fun encodeStringList(items: List<String>): String =
            json.encodeToString(stringListSerializer, items)

        fun decodeStringList(rawJson: String?): List<String> {
            if (rawJson.isNullOrBlank()) return emptyList()
            return runCatching { json.decodeFromString(stringListSerializer, rawJson) }
                .getOrDefault(emptyList())
        }

        fun encodeStringMap(entries: Map<String, String>): String =
            json.encodeToString(stringMapSerializer, entries)

        fun decodeStringMap(rawJson: String?): Map<String, String> {
            if (rawJson.isNullOrBlank()) return emptyMap()
            return runCatching { json.decodeFromString(stringMapSerializer, rawJson) }
                .getOrDefault(emptyMap())
        }

        fun parseJsonObject(rawJson: String?): JsonObject =
            if (rawJson.isNullOrBlank()) {
                JsonObject(emptyMap())
            } else {
                runCatching { json.parseToJsonElement(rawJson) as? JsonObject }
                    .getOrNull() ?: JsonObject(emptyMap())
            }

        fun parseJsonArray(rawJson: String?): JsonArray =
            if (rawJson.isNullOrBlank()) {
                JsonArray(emptyList())
            } else {
                runCatching { json.parseToJsonElement(rawJson) as? JsonArray }
                    .getOrNull() ?: JsonArray(emptyList())
            }

        fun encodeJsonObject(jsonObject: JsonObject): String = jsonObject.toString()

        fun encodeJsonArray(jsonArray: JsonArray): String = jsonArray.toString()
    }
}
