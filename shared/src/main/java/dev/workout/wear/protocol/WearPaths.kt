package dev.workout.wear.protocol

/** Data Layer paths shared by the phone and the watch. */
object WearPaths {
    /** DataItem the phone publishes; the DataMap holds the encoded WatchState under STATE_KEY. */
    const val STATE = "/workout/state"
    const val STATE_KEY = "json"

    /** MessageClient path for watch → phone commands; payload = encoded WatchCommand. */
    const val COMMAND = "/workout/command"
}
