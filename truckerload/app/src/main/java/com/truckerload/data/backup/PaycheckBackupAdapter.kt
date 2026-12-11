package com.truckerload.data.backup

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import com.google.gson.TypeAdapter
import com.google.gson.TypeAdapterFactory
import com.google.gson.reflect.TypeToken
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonWriter
import com.truckerload.domain.model.Paycheck
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Paycheck JSON shared with iOS: `deductions` is a plain number in dollars (`{"cents":N}` is
 * still read), and `depositDate` is left out when unknown (0). Other fields use Gson defaults.
 */
internal object PaycheckBackupAdapterFactory : TypeAdapterFactory {
    override fun <T : Any?> create(gson: Gson, type: TypeToken<T>): TypeAdapter<T>? {
        if (type.rawType != Paycheck::class.java) return null
        val delegate = gson.getDelegateAdapter(this, type)
        val elements = gson.getAdapter(JsonElement::class.java)
        val adapter = object : TypeAdapter<T>() {
            override fun write(out: JsonWriter, value: T?) {
                val tree = delegate.toJsonTree(value)
                if (tree is JsonObject) PaycheckBackupJson.toShared(tree)
                elements.write(out, tree)
            }

            override fun read(reader: JsonReader): T? {
                val tree = elements.read(reader)
                if (tree is JsonObject) PaycheckBackupJson.fromShared(tree)
                return delegate.fromJsonTree(tree)
            }
        }
        return adapter.nullSafe()
    }
}

internal object PaycheckBackupJson {
    private const val DEDUCTIONS = "deductions"
    private const val DEPOSIT_DATE = "depositDate"
    private const val CENTS = "cents"
    private const val CENTS_SCALE = 2

    fun toShared(obj: JsonObject) {
        val cents = (obj.get(DEDUCTIONS) as? JsonObject)?.get(CENTS)?.asLong
        if (cents != null) obj.add(DEDUCTIONS, JsonPrimitive(BigDecimal.valueOf(cents, CENTS_SCALE)))
        val deposit = obj.get(DEPOSIT_DATE) as? JsonPrimitive
        if (deposit != null && deposit.isNumber && deposit.asLong == 0L) obj.remove(DEPOSIT_DATE)
    }

    fun fromShared(obj: JsonObject) {
        val raw = obj.get(DEDUCTIONS)
        val dollars = (raw as? JsonPrimitive)?.takeIf { it.isNumber }?.asBigDecimal
        if (dollars != null) {
            val cents = dollars.setScale(CENTS_SCALE, RoundingMode.HALF_UP).unscaledValue().toLong()
            obj.add(DEDUCTIONS, JsonObject().apply { addProperty(CENTS, cents) })
        }
    }
}
