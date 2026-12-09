package com.truckerload.data.backup

import com.google.gson.TypeAdapter
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
import com.truckerload.domain.money.Money
import com.truckerload.domain.money.UnitPrice

/**
 * Writes the same object shape Gson used for these value classes, without reading
 * the `cents` / `thousandths` fields by reflection. R8 does not keep those fields
 * as named members on the boxed value class.
 */
internal object MoneyBackupAdapter : TypeAdapter<Money>() {
    override fun write(out: JsonWriter, value: Money?) {
        if (value == null) {
            out.nullValue()
            return
        }
        out.beginObject()
        out.name(CENTS)
        out.value(value.cents)
        out.endObject()
    }

    override fun read(reader: JsonReader): Money? = readLong(reader, CENTS)?.let(Money::fromCents)

    private const val CENTS = "cents"
}

internal object UnitPriceBackupAdapter : TypeAdapter<UnitPrice>() {
    override fun write(out: JsonWriter, value: UnitPrice?) {
        if (value == null) {
            out.nullValue()
            return
        }
        out.beginObject()
        out.name(THOUSANDTHS)
        out.value(value.thousandths)
        out.endObject()
    }

    override fun read(reader: JsonReader): UnitPrice? =
        readLong(reader, THOUSANDTHS)?.let(UnitPrice::fromThousandths)

    private const val THOUSANDTHS = "thousandths"
}

private fun readLong(reader: JsonReader, name: String): Long? {
    if (reader.peek() == JsonToken.NULL) {
        reader.nextNull()
        return null
    }
    if (reader.peek() == JsonToken.NUMBER) return reader.nextLong()
    reader.beginObject()
    var value = 0L
    while (reader.hasNext()) {
        if (reader.nextName() == name) {
            value = reader.nextLong()
        } else {
            reader.skipValue()
        }
    }
    reader.endObject()
    return value
}
