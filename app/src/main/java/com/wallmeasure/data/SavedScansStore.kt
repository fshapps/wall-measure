package com.wallmeasure.data

import com.wallmeasure.domain.model.SavedSectionRecord
import com.wallmeasure.domain.model.SavedWallScan
import java.io.File

/** Persistence contract for naming, saving, renaming, and deleting wall scans. */
interface SavedScansStore {
    fun loadAll(): List<SavedWallScan>
    fun save(scan: SavedWallScan): List<SavedWallScan>
    fun rename(scanId: String, newName: String): List<SavedWallScan>
    fun delete(scanId: String): List<SavedWallScan>
}

/**
 * Lightweight atomic JSON file store persisted under `context.filesDir/saved_scans.json`.
 * Uses a self-contained pure-Kotlin JSON codec so it works identically on Android and JVM unit tests.
 */
class FileSavedScansStore(
    private val file: File
) : SavedScansStore {

    private val lock = Any()

    override fun loadAll(): List<SavedWallScan> = synchronized(lock) {
        if (!file.exists()) return emptyList()
        return try {
            val content = file.readText(Charsets.UTF_8)
            decodeScans(content).sortedByDescending { it.timestampMillis }
        } catch (_: Exception) {
            emptyList()
        }
    }

    override fun save(scan: SavedWallScan): List<SavedWallScan> = synchronized(lock) {
        val current = loadAll().filterNot { it.id == scan.id }.toMutableList()
        current.add(0, scan)
        val sorted = current.sortedByDescending { it.timestampMillis }
        writeAtomically(encodeScans(sorted))
        sorted
    }

    override fun rename(scanId: String, newName: String): List<SavedWallScan> = synchronized(lock) {
        val trimmed = newName.trim()
        val current = loadAll()
        if (trimmed.isEmpty()) return current
        val updated = current.map { scan ->
            if (scan.id == scanId) scan.copy(name = trimmed) else scan
        }
        writeAtomically(encodeScans(updated))
        updated
    }

    override fun delete(scanId: String): List<SavedWallScan> = synchronized(lock) {
        val updated = loadAll().filterNot { it.id == scanId }
        writeAtomically(encodeScans(updated))
        updated
    }

    private fun writeAtomically(json: String) {
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(json, Charsets.UTF_8)
        if (!temp.renameTo(file)) {
            file.writeText(json, Charsets.UTF_8)
            temp.delete()
        }
    }

    internal companion object {
        fun encodeScans(scans: List<SavedWallScan>): String = buildString {
            append('[')
            scans.forEachIndexed { idx, scan ->
                if (idx > 0) append(',')
                append('{')
                append("\"id\":").append(quote(scan.id)).append(',')
                append("\"name\":").append(quote(scan.name)).append(',')
                append("\"timestampMillis\":").append(scan.timestampMillis).append(',')
                append("\"widthMeters\":").append(scan.widthMeters).append(',')
                append("\"heightMeters\":").append(scan.heightMeters).append(',')
                append("\"areaSquareMeters\":").append(scan.areaSquareMeters).append(',')
                append("\"sections\":[")
                scan.sections.forEachIndexed { sIdx, sec ->
                    if (sIdx > 0) append(',')
                    append('{')
                    append("\"id\":").append(quote(sec.id)).append(',')
                    append("\"label\":").append(quote(sec.label)).append(',')
                    append("\"widthMeters\":").append(sec.widthMeters).append(',')
                    append("\"heightMeters\":").append(sec.heightMeters).append(',')
                    append("\"areaSquareMeters\":").append(sec.areaSquareMeters).append(',')
                    append("\"heightAboveFloorMeters\":")
                    append(sec.heightAboveFloorMeters?.toString() ?: "null")
                    append('}')
                }
                append("]}")
            }
            append(']')
        }

        fun decodeScans(json: String): List<SavedWallScan> {
            val parsed = JsonParser(json).parseValue() as? List<*> ?: return emptyList()
            return parsed.mapNotNull { item ->
                val obj = item as? Map<*, *> ?: return@mapNotNull null
                val id = obj["id"] as? String ?: return@mapNotNull null
                val name = obj["name"] as? String ?: return@mapNotNull null
                val ts = (obj["timestampMillis"] as? Number)?.toLong() ?: 0L
                val w = (obj["widthMeters"] as? Number)?.toFloat() ?: return@mapNotNull null
                val h = (obj["heightMeters"] as? Number)?.toFloat() ?: return@mapNotNull null
                val a = (obj["areaSquareMeters"] as? Number)?.toFloat() ?: (w * h)
                val rawSections = obj["sections"] as? List<*> ?: emptyList<Any>()
                val sections = rawSections.mapNotNull { sItem ->
                    val sObj = sItem as? Map<*, *> ?: return@mapNotNull null
                    val sId = sObj["id"] as? String ?: return@mapNotNull null
                    val sLabel = sObj["label"] as? String ?: return@mapNotNull null
                    val sW = (sObj["widthMeters"] as? Number)?.toFloat() ?: return@mapNotNull null
                    val sH = (sObj["heightMeters"] as? Number)?.toFloat() ?: return@mapNotNull null
                    val sA = (sObj["areaSquareMeters"] as? Number)?.toFloat() ?: (sW * sH)
                    val aboveFloor = (sObj["heightAboveFloorMeters"] as? Number)?.toFloat()
                    SavedSectionRecord(
                        id = sId,
                        label = sLabel,
                        widthMeters = sW,
                        heightMeters = sH,
                        areaSquareMeters = sA,
                        heightAboveFloorMeters = aboveFloor
                    )
                }
                SavedWallScan(
                    id = id,
                    name = name,
                    timestampMillis = ts,
                    widthMeters = w,
                    heightMeters = h,
                    areaSquareMeters = a,
                    sections = sections
                )
            }
        }

        private fun quote(value: String): String = buildString(value.length + 2) {
            append('"')
            for (ch in value) {
                when (ch) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\b' -> append("\\b")
                    '\u000C' -> append("\\f")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> {
                        if (ch.code < 0x20) {
                            append("\\u%04x".format(ch.code))
                        } else {
                            append(ch)
                        }
                    }
                }
            }
            append('"')
        }
    }
}

/** Minimal RFC-8259 recursive-descent JSON parser with zero Android dependencies. */
private class JsonParser(private val src: String) {
    private var idx = 0

    fun parseValue(): Any? {
        skipWhitespace()
        if (idx >= src.length) return null
        return when (src[idx]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> expectLiteral("true", true)
            'f' -> expectLiteral("false", false)
            'n' -> expectLiteral("null", null)
            else -> parseNumber()
        }
    }

    private fun parseObject(): Map<String, Any?> {
        idx++ // '{'
        val map = LinkedHashMap<String, Any?>()
        skipWhitespace()
        if (idx < src.length && src[idx] == '}') {
            idx++
            return map
        }
        while (idx < src.length) {
            skipWhitespace()
            val key = parseString()
            skipWhitespace()
            requireChar(':')
            val value = parseValue()
            map[key] = value
            skipWhitespace()
            if (idx < src.length && src[idx] == ',') {
                idx++
            } else {
                requireChar('}')
                break
            }
        }
        return map
    }

    private fun parseArray(): List<Any?> {
        idx++ // '['
        val list = ArrayList<Any?>()
        skipWhitespace()
        if (idx < src.length && src[idx] == ']') {
            idx++
            return list
        }
        while (idx < src.length) {
            list.add(parseValue())
            skipWhitespace()
            if (idx < src.length && src[idx] == ',') {
                idx++
            } else {
                requireChar(']')
                break
            }
        }
        return list
    }

    private fun parseString(): String {
        requireChar('"')
        val sb = StringBuilder()
        while (idx < src.length) {
            val ch = src[idx++]
            if (ch == '"') return sb.toString()
            if (ch == '\\') {
                if (idx >= src.length) error("Unterminated escape")
                when (val esc = src[idx++]) {
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> {
                        val hex = src.substring(idx, idx + 4)
                        idx += 4
                        sb.append(hex.toInt(16).toChar())
                    }
                    else -> error("Invalid escape \\$esc")
                }
            } else {
                sb.append(ch)
            }
        }
        error("Unterminated JSON string")
    }

    private fun parseNumber(): Number {
        val start = idx
        if (idx < src.length && src[idx] == '-') idx++
        while (idx < src.length && src[idx].isDigit()) idx++
        var isFloat = false
        if (idx < src.length && src[idx] == '.') {
            isFloat = true
            idx++
            while (idx < src.length && src[idx].isDigit()) idx++
        }
        if (idx < src.length && (src[idx] == 'e' || src[idx] == 'E')) {
            isFloat = true
            idx++
            if (idx < src.length && (src[idx] == '+' || src[idx] == '-')) idx++
            while (idx < src.length && src[idx].isDigit()) idx++
        }
        val token = src.substring(start, idx)
        return if (isFloat) token.toDouble() else token.toLong()
    }

    private fun expectLiteral(literal: String, result: Any?): Any? {
        if (!src.startsWith(literal, idx)) error("Expected $literal at $idx")
        idx += literal.length
        return result
    }

    private fun requireChar(expected: Char) {
        if (idx >= src.length || src[idx] != expected) {
            error("Expected '$expected' at index $idx")
        }
        idx++
    }

    private fun skipWhitespace() {
        while (idx < src.length && src[idx].isWhitespace()) idx++
    }
}
