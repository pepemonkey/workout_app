package dev.workout.data.repository

import java.util.UUID

/** IDs are UUID strings generated on the device, so offline records can't collide with server records. */
fun randomId(): String = UUID.randomUUID().toString()
