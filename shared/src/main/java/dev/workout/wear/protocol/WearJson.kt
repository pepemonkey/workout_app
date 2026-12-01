package dev.workout.wear.protocol

import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets

/**
 * The wire format for the Wear Data Layer: UTF-8 JSON.
 *
 * Unknown keys are ignored and defaults are always written, so a phone and a watch on different app
 * versions can still talk. A payload that can't be parsed decodes to null instead of throwing — the
 * bytes come off another device and are never trusted.
 */
object WearJson {
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeState(state: WatchState): ByteArray =
        json.encodeToString(WatchState.serializer(), state).toByteArray(StandardCharsets.UTF_8)

    fun decodeState(bytes: ByteArray): WatchState? =
        try {
            json.decodeFromString(WatchState.serializer(), String(bytes, StandardCharsets.UTF_8))
        } catch (e: Exception) {
            null
        }

    fun encodeCommand(command: WatchCommand): ByteArray =
        json.encodeToString(WatchCommand.serializer(), command).toByteArray(StandardCharsets.UTF_8)

    fun decodeCommand(bytes: ByteArray): WatchCommand? =
        try {
            json.decodeFromString(WatchCommand.serializer(), String(bytes, StandardCharsets.UTF_8))
        } catch (e: Exception) {
            null
        }
}
