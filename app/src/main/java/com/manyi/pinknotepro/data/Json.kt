package com.manyi.pinknotepro.data

/** 轻量 JSON 异常。 */
class JsonException(message: String) : Exception(message)

/**
 * 自研轻量 JSON 读写（纯 Kotlin，无 Android 依赖，可在 JVM 单元测试中直接运行）。
 * 解析结果：Map<String, Any?> / List<Any?> / String / Long / Double / Boolean / null。
 */
object Json {

    fun parse(text: String): Any? {
        val parser = Parser(text)
        val value = parser.parseValue()
        parser.skipWs()
        if (parser.pos != text.length) throw JsonException("JSON 末尾有多余内容（位置 ${parser.pos}）")
        return value
    }

    fun parseOrNull(text: String): Any? = try {
        parse(text)
    } catch (e: Exception) {
        null
    }

    fun stringify(value: Any?): String {
        val sb = StringBuilder()
        write(sb, value)
        return sb.toString()
    }

    fun obj(vararg pairs: Pair<String, Any?>): LinkedHashMap<String, Any?> {
        val map = LinkedHashMap<String, Any?>()
        for ((k, v) in pairs) map[k] = v
        return map
    }

    fun arr(items: List<Any?>): ArrayList<Any?> = ArrayList(items)

    // ---- 写入 ----
    private fun write(sb: StringBuilder, value: Any?) {
        when (value) {
            null -> sb.append("null")
            is Boolean -> sb.append(if (value) "true" else "false")
            is Int, is Long, is Short, is Byte -> sb.append(value.toString())
            is Float -> writeDouble(sb, value.toDouble())
            is Double -> writeDouble(sb, value)
            is Number -> sb.append(value.toString())
            is String -> writeString(sb, value)
            is Map<*, *> -> {
                sb.append('{')
                var first = true
                for ((k, v) in value) {
                    if (!first) sb.append(',')
                    first = false
                    writeString(sb, k?.toString() ?: "")
                    sb.append(':')
                    write(sb, v)
                }
                sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('[')
                var first = true
                for (item in value) {
                    if (!first) sb.append(',')
                    first = false
                    write(sb, item)
                }
                sb.append(']')
            }
            is Array<*> -> write(sb, value.toList())
            is IntArray -> write(sb, value.toList())
            is LongArray -> write(sb, value.toList())
            else -> writeString(sb, value.toString())
        }
    }

    private fun writeDouble(sb: StringBuilder, d: Double) {
        if (d.isNaN() || d.isInfinite()) {
            sb.append("null")
        } else if (d == Math.floor(d) && Math.abs(d) < 9.0e15) {
            sb.append(d.toLong().toString())
        } else {
            sb.append(d.toString())
        }
    }

    private fun writeString(sb: StringBuilder, s: String) {
        sb.append('"')
        for (ch in s) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (ch < ' ') {
                    sb.append("\\u").append(String.format("%04x", ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
    }

    private class Parser(private val src: String) {
        var pos = 0

        fun skipWs() {
            while (pos < src.length) {
                val c = src[pos]
                if (c == ' ' || c == '\n' || c == '\r' || c == '\t') pos++ else break
            }
        }

        fun parseValue(): Any? {
            skipWs()
            if (pos >= src.length) throw JsonException("JSON 意外结束")
            return when (val c = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                else -> if (c == '-' || c in '0'..'9') parseNumber() else throw JsonException("JSON 非法字符 '$c'（位置 $pos）")
            }
        }

        private fun expect(word: String) {
            if (!src.startsWith(word, pos)) throw JsonException("JSON 期望 $word（位置 $pos）")
            pos += word.length
        }

        private fun parseObject(): LinkedHashMap<String, Any?> {
            val map = LinkedHashMap<String, Any?>()
            pos++ // {
            skipWs()
            if (pos < src.length && src[pos] == '}') { pos++; return map }
            while (true) {
                skipWs()
                if (pos >= src.length || src[pos] != '"') throw JsonException("JSON 对象键应为字符串（位置 $pos）")
                val key = parseString()
                skipWs()
                if (pos >= src.length || src[pos] != ':') throw JsonException("JSON 缺少冒号（位置 $pos）")
                pos++
                map[key] = parseValue()
                skipWs()
                if (pos >= src.length) throw JsonException("JSON 对象未闭合")
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> { pos++; return map }
                    else -> throw JsonException("JSON 对象分隔符错误（位置 $pos）")
                }
            }
        }

        private fun parseArray(): ArrayList<Any?> {
            val list = ArrayList<Any?>()
            pos++ // [
            skipWs()
            if (pos < src.length && src[pos] == ']') { pos++; return list }
            while (true) {
                list.add(parseValue())
                skipWs()
                if (pos >= src.length) throw JsonException("JSON 数组未闭合")
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> { pos++; return list }
                    else -> throw JsonException("JSON 数组分隔符错误（位置 $pos）")
                }
            }
        }

        private fun parseString(): String {
            pos++ // opening quote
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw JsonException("JSON 转义不完整")
                        when (val e = src[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw JsonException("JSON \\u 转义不完整")
                                val hex = src.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16) ?: throw JsonException("JSON \\u 转义非法：$hex")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw JsonException("JSON 未知转义 \\$e")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw JsonException("JSON 字符串未闭合")
        }

        private fun parseNumber(): Any {
            val start = pos
            if (src[pos] == '-') pos++
            while (pos < src.length && src[pos] in '0'..'9') pos++
            var isDouble = false
            if (pos < src.length && src[pos] == '.') {
                isDouble = true
                pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isDouble = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            val text = src.substring(start, pos)
            if (text.isEmpty() || text == "-") throw JsonException("JSON 数字非法（位置 $start）")
            return if (isDouble) text.toDoubleOrNull() ?: throw JsonException("JSON 数字非法：$text")
            else text.toLongOrNull() ?: throw JsonException("JSON 数字溢出：$text")
        }
    }
}

// ---- 顶层读取辅助（Kotlin 包级扩展，data 包内直接可用） ----

@Suppress("UNCHECKED_CAST")
fun Any?.asObj(): Map<String, Any?>? = this as? Map<String, Any?>

fun Any?.asList(): List<Any?> = (this as? List<*>)?.map { it } ?: emptyList()

fun Any?.asStr(def: String = ""): String = when (this) {
    null -> def
    is String -> this
    is Number, is Boolean -> this.toString()
    else -> def
}

fun Any?.asLong(def: Long = 0L): Long = when (this) {
    is Number -> this.toLong()
    is String -> this.trim().toLongOrNull() ?: def
    else -> def
}

fun Any?.asInt(def: Int = 0): Int = when (this) {
    is Number -> this.toInt()
    is String -> this.trim().toIntOrNull() ?: def
    else -> def
}

fun Any?.asDouble(def: Double = 0.0): Double = when (this) {
    is Number -> this.toDouble()
    is String -> this.trim().toDoubleOrNull() ?: def
    else -> def
}

fun Any?.asBool(def: Boolean = false): Boolean = when (this) {
    is Boolean -> this
    is Number -> this.toInt() != 0
    is String -> this.equals("true", true) || this == "1"
    else -> def
}

fun Map<String, Any?>.s(key: String, def: String = ""): String = this[key].asStr(def)

fun Map<String, Any?>.sOrNull(key: String): String? = when (val v = this[key]) {
    null -> null
    is String -> v
    is Number, is Boolean -> v.toString()
    else -> null
}

fun Map<String, Any?>.l(key: String, def: Long = 0L): Long = this[key].asLong(def)

fun Map<String, Any?>.i(key: String, def: Int = 0): Int = this[key].asInt(def)

fun Map<String, Any?>.b(key: String, def: Boolean = false): Boolean = this[key].asBool(def)

fun Map<String, Any?>.list(key: String): List<Any?> = this[key].asList()

@Suppress("UNCHECKED_CAST")
fun Map<String, Any?>.obj(key: String): Map<String, Any?>? = this[key] as? Map<String, Any?>
