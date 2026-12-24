package com.macuguita.server_assembler.base.data

import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.mojang.serialization.Codec
import com.mojang.serialization.DataResult
import com.mojang.serialization.JsonOps

/** Reads a value from JSON. Throws a [JsonParseException] if [text] is not JSON or does not fit. */
fun <T : Any> Codec<T>.parseJson(text: String): T =
    parse(JsonOps.INSTANCE, JsonParser.parseString(text)).getOrThrowJson()

/** Writes [value] as JSON. */
fun <T : Any> Codec<T>.toJson(value: T): String = encodeStart(JsonOps.INSTANCE, value).getOrThrowJson().toString()

/** The value, but not a partial one. */
fun <T : Any> DataResult<T>.getOrThrowJson(): T =
    result().orElseThrow { JsonParseException(error().map { it.message() }.orElse("Unknown error")) }
