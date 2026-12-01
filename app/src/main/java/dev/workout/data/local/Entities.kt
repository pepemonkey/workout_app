package dev.workout.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// Every table: UUID string id, createdAt/updatedAt (epoch ms UTC), nullable deletedAt for soft delete.

@Entity(tableName = "routine")
data class RoutineEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sortOrder: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
)

@Entity(
    tableName = "exercise",
    foreignKeys = [
        ForeignKey(entity = RoutineEntity::class, parentColumns = ["id"], childColumns = ["routineId"]),
    ],
    indices = [Index("routineId")],
)
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val routineId: String,
    val name: String,
    val sortOrder: Int,
    val targetSets: Int,
    val targetReps: Int,
    val targetWeight: Double,
    /** WEIGHTS, CARDIO or SWIM (schema v3). */
    @ColumnInfo(defaultValue = "WEIGHTS") val kind: String = "WEIGHTS",
    /** Cardio target time, whole seconds. */
    @ColumnInfo(defaultValue = "0") val targetDurationSec: Int = 0,
    /** Cardio target distance, miles. */
    @ColumnInfo(defaultValue = "0") val targetDistance: Double = 0.0,
    /** Cardio target incline, percent (schema v4). */
    @ColumnInfo(defaultValue = "0") val targetIncline: Double = 0.0,
    /** Swim target interval, whole seconds (schema v5). */
    @ColumnInfo(defaultValue = "0") val targetIntervalSec: Int = 0,
    /** Swim target yards per rep (schema v5). */
    @ColumnInfo(defaultValue = "0") val targetYards: Int = 0,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
)

@Entity(
    tableName = "session",
    foreignKeys = [
        ForeignKey(entity = RoutineEntity::class, parentColumns = ["id"], childColumns = ["routineId"]),
    ],
    indices = [Index("routineId"), Index("status")],
)
data class SessionEntity(
    @PrimaryKey val id: String,
    val routineId: String,
    /** Snapshot of the routine name when the session started. */
    val routineName: String,
    /** IN_PROGRESS, COMPLETED or DISCARDED. */
    val status: String,
    val startedAt: Long,
    val completedAt: Long?,
    val zoneId: String,
    val notes: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
)

@Entity(
    tableName = "session_exercise",
    foreignKeys = [
        ForeignKey(entity = SessionEntity::class, parentColumns = ["id"], childColumns = ["sessionId"]),
        ForeignKey(entity = ExerciseEntity::class, parentColumns = ["id"], childColumns = ["exerciseId"]),
    ],
    indices = [Index("sessionId"), Index("exerciseId")],
)
data class SessionExerciseEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val exerciseId: String,
    /** Snapshot of the exercise name when the session started. */
    val exerciseName: String,
    val sortOrder: Int,
    /** Snapshot of the exercise kind when the session started (schema v3). */
    @ColumnInfo(defaultValue = "WEIGHTS") val kind: String = "WEIGHTS",
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
)

@Entity(
    tableName = "session_set",
    foreignKeys = [
        ForeignKey(
            entity = SessionExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionExerciseId"],
        ),
    ],
    indices = [Index("sessionExerciseId")],
)
data class SessionSetEntity(
    @PrimaryKey val id: String,
    val sessionExerciseId: String,
    val setNumber: Int,
    /** What was actually done; null = not logged yet. */
    val reps: Int?,
    /** What was actually done, in pounds; null = not logged yet. */
    val weight: Double?,
    /** The plan for this set, copied when the set is created (schema v2). */
    val targetReps: Int,
    val targetWeight: Double,
    /** Cardio plan for this set, copied when the set is created (schema v3). */
    @ColumnInfo(defaultValue = "0") val targetDurationSec: Int = 0,
    @ColumnInfo(defaultValue = "0") val targetDistance: Double = 0.0,
    /** Cardio time actually done, whole seconds; null = not logged yet. */
    val durationSec: Int? = null,
    /** Cardio distance actually done, miles; null = not logged yet. */
    val distance: Double? = null,
    /** Cardio incline set for this entry (schema v4). */
    @ColumnInfo(defaultValue = "0") val targetIncline: Double = 0.0,
    /** Cardio incline actually used, percent; null = not logged yet. */
    val incline: Double? = null,
    /** Swim plan for this entry: interval, whole seconds (schema v5). */
    @ColumnInfo(defaultValue = "0") val targetIntervalSec: Int = 0,
    /** Swim plan for this entry: yards per rep (schema v5). */
    @ColumnInfo(defaultValue = "0") val targetYards: Int = 0,
    /** Swim interval actually done, whole seconds; null = not logged yet. */
    val intervalSec: Int? = null,
    val completed: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
)

/** Latest completion per routine, for the Routines screen. */
data class LastCompletedRow(
    val routineId: String,
    val completedAt: Long,
)

/** Result row for the History list query. */
data class SessionSummaryRow(
    val id: String,
    val routineName: String,
    val startedAt: Long,
    val completedAt: Long?,
    val zoneId: String,
    val completedSets: Int,
    val totalSets: Int,
)
