package com.mohamedsameer.recordlab.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

/**
 * Loose JSON. Records carry many fields the phone never edits (header layout, page border, AI marks,
 * images...). Keeping the payload as JSON and editing only known keys means a save from the phone
 * never drops what the web editor wrote. Immutable, with structural equality, so edits are cheap to diff.
 */
sealed class J {
    data object Null : J()
    data class Bool(val v: Boolean) : J()
    data class Num(val v: Double) : J()
    data class Str(val v: String) : J()
    data class Arr(val v: List<J>) : J()
    data class Obj(val v: Map<String, J>) : J()

    operator fun get(key: String): J? = (this as? Obj)?.v?.get(key)

    /** A copy with `key` set (or removed when value is null). Non-objects become objects. */
    fun with(key: String, value: J?): J {
        val m = ((this as? Obj)?.v ?: emptyMap()).toMutableMap()
        if (value == null) m.remove(key) else m[key] = value
        return Obj(m)
    }

    val string: String? get() = (this as? Str)?.v
    val bool: Boolean? get() = (this as? Bool)?.v
    val number: Double? get() = (this as? Num)?.v
    val array: List<J>? get() = (this as? Arr)?.v
    val obj: Map<String, J>? get() = (this as? Obj)?.v
    val isObj: Boolean get() = this is Obj

    /** Back to plain types for Firestore / org.json. Whole numbers go back as integers. */
    fun toAny(): Any? = when (this) {
        Null -> null
        is Bool -> v
        is Num -> if (v == Math.rint(v) && Math.abs(v) < 9e15) v.toLong() else v
        is Str -> v
        is Arr -> v.map { it.toAny() }
        is Obj -> v.mapValues { it.value.toAny() }
    }

    fun stringify(): String = when (this) {
        is Obj -> toOrg().toString()
        is Arr -> toOrgArr().toString()
        Null -> "null"
        is Str -> JSONObject.quote(v)
        else -> toAny().toString()
    }

    private fun toOrgValue(): Any = when (this) {
        Null -> JSONObject.NULL
        is Obj -> toOrg()
        is Arr -> toOrgArr()
        else -> toAny()!!
    }

    private fun toOrg(): JSONObject = JSONObject().also { o -> (this as Obj).v.forEach { (k, x) -> o.put(k, x.toOrgValue()) } }
    private fun toOrgArr(): JSONArray = JSONArray().also { a -> (this as Arr).v.forEach { a.put(it.toOrgValue()) } }

    companion object {
        fun of(vararg pairs: Pair<String, J>): J = Obj(linkedMapOf(*pairs))
        fun num(n: Number): J = Num(n.toDouble())
        fun str(s: String): J = Str(s)

        /** From Firestore / org.json values. Timestamps and dates become epoch milliseconds. */
        fun from(any: Any?): J = when (any) {
            null, JSONObject.NULL -> Null
            is Boolean -> Bool(any)
            is Number -> Num(any.toDouble())
            is String -> Str(any)
            is Date -> Num(any.time.toDouble())
            is com.google.firebase.Timestamp -> Num(any.toDate().time.toDouble())
            is JSONObject -> Obj(any.keys().asSequence().associateWith { from(any.opt(it)) })
            is JSONArray -> Arr((0 until any.length()).map { from(any.opt(it)) })
            is List<*> -> Arr(any.map { from(it) })
            is Map<*, *> -> Obj(any.entries.associate { it.key.toString() to from(it.value) })
            else -> Null
        }

        fun parse(text: String): J {
            val t = text.trim()
            return when {
                t.startsWith("{") -> from(JSONObject(t))
                t.startsWith("[") -> from(JSONArray(t))
                else -> from(JSONArray("[$t]").opt(0))
            }
        }
    }
}

fun Map<String, J>.toJ(): J = J.Obj(this)
