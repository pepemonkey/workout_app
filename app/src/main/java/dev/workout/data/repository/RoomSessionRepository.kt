package dev.workout.data.repository

import androidx.room.withTransaction
import dev.workout.data.local.AppDatabase
import dev.workout.data.local.SessionEntity
import dev.workout.data.local.SessionExerciseEntity
import dev.workout.data.local.SessionSetEntity
import dev.workout.data.local.toDomain
import dev.workout.domain.model.Cardio
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.LoggedField
import dev.workout.domain.model.NextTarget
import dev.workout.domain.model.Session
import dev.workout.domain.model.SessionStatus
import dev.workout.domain.model.SessionSummary
import dev.workout.domain.model.Swim
import dev.workout.domain.model.Weight
import dev.workout.domain.repository.SessionAlreadyInProgressException
import dev.workout.domain.repository.SessionRepository
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Room-backed sessions. Every write sets updatedAt from [clock]; removals are soft deletes.
 * Time is stored as UTC epoch ms; the session's zone comes from the clock's zone.
 */
class RoomSessionRepository(
    private val db: AppDatabase,
    private val clock: Clock,
    private val newId: () -> String = ::randomId,
) : SessionRepository {

    private val dao = db.sessionDao()
    private val routineDao = db.routineDao()

    override fun observeInProgressSession(): Flow<Session?> =
        dao.observeInProgressSession()
            .map { it?.id }
            .distinctUntilChanged()
            .flatMapLatestSession()

    override fun observeSession(id: String): Flow<Session?> = flowOf(id).flatMapLatestSession()

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun Flow<String?>.flatMapLatestSession(): Flow<Session?> = flatMapLatest { id ->
        if (id == null) {
            flowOf(null)
        } else {
            combine(
                dao.observeSession(id),
                dao.observeSessionExercises(id),
                dao.observeSetsForSession(id),
            ) { session, exercises, sets -> session?.toDomain(exercises, sets) }
        }
    }.distinctUntilChanged()

    override suspend fun getSession(id: String): Session? = db.withTransaction {
        dao.getSession(id)?.toDomain(dao.getSessionExercises(id), dao.getSetsForSession(id))
    }

    override suspend fun startSession(routineId: String): Session {
        val sessionId = db.withTransaction {
            dao.getInProgressSession()?.let { throw SessionAlreadyInProgressException(it.id) }
            val routine = requireNotNull(routineDao.getRoutine(routineId)) { "Unknown routine $routineId" }
            val exercises = routineDao.getExercisesForRoutine(routineId)
            val now = clock.millis()
            val session = SessionEntity(
                id = newId(),
                routineId = routine.id,
                routineName = routine.name,
                status = SessionStatus.IN_PROGRESS.name,
                startedAt = now,
                completedAt = null,
                zoneId = clock.zone.id,
                notes = null,
                createdAt = now,
                updatedAt = now,
            )
            dao.insertSession(session)
            val sessionExercises = exercises.map { exercise ->
                SessionExerciseEntity(
                    id = newId(),
                    sessionId = session.id,
                    exerciseId = exercise.id,
                    exerciseName = exercise.name,
                    sortOrder = exercise.sortOrder,
                    kind = exercise.kind,
                    createdAt = now,
                    updatedAt = now,
                )
            }
            dao.insertSessionExercises(sessionExercises)
            dao.insertSets(
                exercises.zip(sessionExercises).flatMap { (exercise, sessionExercise) ->
                    val kind = ExerciseKind.valueOf(exercise.kind)
                    // A cardio or swim exercise is one entry (time/distance/incline or count/interval);
                    // weights get targetSets rows.
                    val singleEntry = kind == ExerciseKind.CARDIO || kind == ExerciseKind.SWIM
                    val cardio = kind == ExerciseKind.CARDIO
                    val swim = kind == ExerciseKind.SWIM
                    (1..(if (singleEntry) 1 else exercise.targetSets)).map { setNumber ->
                        SessionSetEntity(
                            id = newId(),
                            sessionExerciseId = sessionExercise.id,
                            setNumber = setNumber,
                            reps = null,
                            weight = null,
                            targetReps = if (cardio) 0 else exercise.targetReps,
                            targetWeight = if (cardio || swim) 0.0 else exercise.targetWeight,
                            targetDurationSec = if (cardio) exercise.targetDurationSec else 0,
                            targetDistance = if (cardio) exercise.targetDistance else 0.0,
                            targetIncline = if (cardio) exercise.targetIncline else 0.0,
                            targetIntervalSec = if (swim) exercise.targetIntervalSec else 0,
                            targetYards = if (swim) exercise.targetYards else 0,
                            completed = false,
                            createdAt = now,
                            updatedAt = now,
                        )
                    }
                },
            )
            session.id
        }
        return checkNotNull(getSession(sessionId))
    }

    override suspend fun updateSetReps(setId: String, reps: Int) {
        require(reps >= 0) { "reps must not be negative" }
        db.withTransaction {
            val set = editableSet(setId)
            if (set.reps == reps) return@withTransaction
            dao.updateSets(listOf(set.copy(reps = reps, updatedAt = clock.millis())))
        }
    }

    override suspend fun updateSetWeight(setId: String, weight: Double) {
        val normalized = Weight.normalize(weight)
        db.withTransaction { carryWeightDown(editableSet(setId), normalized) }
    }

    /**
     * Writes [weight] (null = not logged) to [set] and to the later unchecked sets of its exercise.
     * Clearing carries down too: the field saves on every keystroke, so backspacing "135" to empty
     * passes through 13 and 1, and those must not be left behind on the later sets.
     */
    private suspend fun carryWeightDown(set: SessionSetEntity, weight: Double?) {
        val now = clock.millis()
        val changed = dao.getSetsForSessionExercise(set.sessionExerciseId)
            .filter { other ->
                other.id == set.id || (other.setNumber > set.setNumber && !other.completed)
            }
            .filter { it.weight != weight }
            .map { it.copy(weight = weight, updatedAt = now) }
        if (changed.isNotEmpty()) dao.updateSets(changed)
    }

    override suspend fun clearSetValue(setId: String, field: LoggedField) {
        db.withTransaction {
            val set = editableSet(setId)
            if (field == LoggedField.WEIGHT) {
                if (set.weight != null) carryWeightDown(set, null)
                return@withTransaction
            }
            val cleared = when (field) {
                LoggedField.REPS -> set.copy(reps = null)
                LoggedField.WEIGHT -> error("handled above")
                LoggedField.DURATION -> set.copy(durationSec = null)
                LoggedField.DISTANCE -> set.copy(distance = null)
                LoggedField.INCLINE -> set.copy(incline = null)
                LoggedField.INTERVAL -> set.copy(intervalSec = null)
            }
            if (cleared == set) return@withTransaction
            dao.updateSets(listOf(cleared.copy(updatedAt = clock.millis())))
        }
    }

    override suspend fun updateSetDuration(setId: String, durationSec: Int) {
        require(durationSec >= 0) { "time must not be negative" }
        db.withTransaction {
            val set = editableSet(setId)
            if (set.durationSec == durationSec) return@withTransaction
            dao.updateSets(listOf(set.copy(durationSec = durationSec, updatedAt = clock.millis())))
        }
    }

    override suspend fun updateSetDistance(setId: String, distance: Double) {
        val normalized = Cardio.normalizeDistance(distance)
        db.withTransaction {
            val set = editableSet(setId)
            if (set.distance == normalized) return@withTransaction
            dao.updateSets(listOf(set.copy(distance = normalized, updatedAt = clock.millis())))
        }
    }

    override suspend fun updateSetIncline(setId: String, incline: Double) {
        val normalized = Cardio.normalizeIncline(incline)
        db.withTransaction {
            val set = editableSet(setId)
            if (set.incline == normalized) return@withTransaction
            dao.updateSets(listOf(set.copy(incline = normalized, updatedAt = clock.millis())))
        }
    }

    override suspend fun updateSetInterval(setId: String, intervalSec: Int) {
        require(intervalSec >= 0) { "interval must not be negative" }
        db.withTransaction {
            val set = editableSet(setId)
            if (set.intervalSec == intervalSec) return@withTransaction
            dao.updateSets(listOf(set.copy(intervalSec = intervalSec, updatedAt = clock.millis())))
        }
    }

    override suspend fun setSetCompleted(setId: String, completed: Boolean) {
        db.withTransaction {
            val set = editableSet(setId)
            if (set.completed == completed) return@withTransaction
            val kind = kindOf(set.sessionExerciseId)
            // Checking a set that wasn't logged means "did as planned": fill it from the target.
            // Values already entered are never overwritten.
            val updated = if (completed && kind == ExerciseKind.SWIM) {
                set.copy(
                    completed = true,
                    reps = set.reps ?: set.targetReps,
                    intervalSec = set.intervalSec ?: set.targetIntervalSec,
                )
            } else if (completed && kind == ExerciseKind.CARDIO) {
                set.copy(
                    completed = true,
                    durationSec = set.durationSec ?: set.targetDurationSec,
                    distance = set.distance ?: set.targetDistance,
                    incline = set.incline ?: set.targetIncline,
                )
            } else if (completed) {
                set.copy(
                    completed = true,
                    reps = set.reps ?: set.targetReps,
                    weight = set.weight ?: set.targetWeight,
                )
            } else {
                set.copy(completed = false)
            }
            dao.updateSets(listOf(updated.copy(updatedAt = clock.millis())))
        }
    }

    override suspend fun addSet(sessionExerciseId: String) {
        db.withTransaction {
            val sessionExercise = requireNotNull(dao.getSessionExercise(sessionExerciseId)) {
                "Unknown session exercise $sessionExerciseId"
            }
            inProgressSession(sessionExercise.sessionId)
            require(!isSingleEntry(sessionExerciseId)) { "A cardio or swim exercise has a single entry" }
            val existing = dao.getSetsForSessionExercise(sessionExerciseId)
            val last = existing.lastOrNull()
            // The new set copies the last set's target; nothing is logged yet.
            val (targetReps, targetWeight) = if (last != null) {
                last.targetReps to last.targetWeight
            } else {
                // Every set was removed: fall back to the exercise's current targets.
                val exercise = routineDao.getExercise(sessionExercise.exerciseId)
                (exercise?.targetReps ?: 0) to (exercise?.targetWeight ?: 0.0)
            }
            val now = clock.millis()
            dao.insertSets(
                listOf(
                    SessionSetEntity(
                        id = newId(),
                        sessionExerciseId = sessionExerciseId,
                        setNumber = (last?.setNumber ?: 0) + 1,
                        reps = null,
                        weight = null,
                        targetReps = targetReps,
                        targetWeight = targetWeight,
                        completed = false,
                        createdAt = now,
                        updatedAt = now,
                    ),
                ),
            )
        }
    }

    override suspend fun removeSet(setId: String) {
        db.withTransaction {
            val set = editableSet(setId)
            require(!isSingleEntry(set.sessionExerciseId)) { "A cardio or swim exercise has a single entry" }
            val now = clock.millis()
            val remaining = dao.getSetsForSessionExercise(set.sessionExerciseId).filter { it.id != set.id }
            val renumbered = remaining.mapIndexedNotNull { index, other ->
                val number = index + 1
                if (other.setNumber == number) null else other.copy(setNumber = number, updatedAt = now)
            }
            dao.updateSets(listOf(set.copy(deletedAt = now, updatedAt = now)) + renumbered)
        }
    }

    override suspend fun updateNotes(sessionId: String, notes: String?) {
        db.withTransaction {
            val session = inProgressSession(sessionId)
            val cleaned = notes?.takeIf { it.isNotBlank() }
            if (session.notes == cleaned) return@withTransaction
            dao.updateSession(session.copy(notes = cleaned, updatedAt = clock.millis()))
        }
    }

    override suspend fun discardSession(sessionId: String) {
        db.withTransaction {
            val session = inProgressSession(sessionId)
            dao.updateSession(
                session.copy(status = SessionStatus.DISCARDED.name, updatedAt = clock.millis()),
            )
        }
    }

    override suspend fun finishSession(sessionId: String, nextTargets: List<NextTarget>, notes: String?) {
        db.withTransaction {
            val session = inProgressSession(sessionId)
            val now = clock.millis()
            dao.updateSession(
                session.copy(
                    status = SessionStatus.COMPLETED.name,
                    completedAt = now,
                    notes = notes?.takeIf { it.isNotBlank() },
                    updatedAt = now,
                ),
            )
            nextTargets.forEach { target ->
                require(
                    target.sets >= 1 && target.reps >= 0 && (target.durationSec ?: 0) >= 0 &&
                        (target.intervalSec ?: 0) >= 0,
                ) { "Targets need at least one set and no negative values" }
                val exercise = requireNotNull(routineDao.getExercise(target.exerciseId)) {
                    "Unknown exercise ${target.exerciseId}"
                }
                require(exercise.routineId == session.routineId) {
                    "Exercise ${target.exerciseId} is not in this session's routine"
                }
                val singleEntry = exercise.kind == ExerciseKind.CARDIO.name ||
                    exercise.kind == ExerciseKind.SWIM.name
                val updated = exercise.copy(
                    // A cardio or swim exercise always has one entry.
                    targetSets = if (singleEntry) exercise.targetSets else target.sets,
                    targetReps = target.reps,
                    targetWeight = Weight.normalize(target.weight),
                    targetDurationSec = target.durationSec ?: exercise.targetDurationSec,
                    targetDistance = target.distance?.let(Cardio::normalizeDistance) ?: exercise.targetDistance,
                    targetIncline = target.incline?.let(Cardio::normalizeIncline) ?: exercise.targetIncline,
                    targetIntervalSec = target.intervalSec ?: exercise.targetIntervalSec,
                    targetYards = target.yards?.let(Swim::normalizeYards) ?: exercise.targetYards,
                )
                // Only targets that actually changed are written.
                if (updated != exercise) routineDao.updateExercise(updated.copy(updatedAt = now))
            }
        }
    }

    override fun observeCompletedSessions(): Flow<List<SessionSummary>> =
        dao.observeCompletedSessionSummaries().map { rows -> rows.map { it.toDomain() } }

    override fun observeLastCompletedByRoutine(): Flow<Map<String, Instant>> =
        dao.observeLastCompletedByRoutine()
            .map { rows -> rows.associate { it.routineId to Instant.ofEpochMilli(it.completedAt) } }
            .distinctUntilChanged()

    /** A live set whose session is IN_PROGRESS; finished sessions are read-only. */
    private suspend fun editableSet(setId: String): SessionSetEntity {
        val set = requireNotNull(dao.getSet(setId)) { "Unknown set $setId" }
        val sessionExercise = requireNotNull(dao.getSessionExercise(set.sessionExerciseId)) {
            "Unknown session exercise ${set.sessionExerciseId}"
        }
        inProgressSession(sessionExercise.sessionId)
        return set
    }

    private suspend fun kindOf(sessionExerciseId: String): ExerciseKind? =
        dao.getSessionExercise(sessionExerciseId)?.let { ExerciseKind.valueOf(it.kind) }

    /** Cardio and swim exercises are logged as one entry; weights get one row per set. */
    private suspend fun isSingleEntry(sessionExerciseId: String): Boolean =
        when (kindOf(sessionExerciseId)) {
            ExerciseKind.CARDIO, ExerciseKind.SWIM -> true
            else -> false
        }

    private suspend fun inProgressSession(sessionId: String): SessionEntity {
        val session = requireNotNull(dao.getSession(sessionId)) { "Unknown session $sessionId" }
        check(session.status == SessionStatus.IN_PROGRESS.name) {
            "Session $sessionId is ${session.status}, not IN_PROGRESS"
        }
        return session
    }
}
