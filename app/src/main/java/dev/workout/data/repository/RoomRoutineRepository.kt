package dev.workout.data.repository

import androidx.room.withTransaction
import dev.workout.data.local.AppDatabase
import dev.workout.data.local.ExerciseEntity
import dev.workout.data.local.RoutineEntity
import dev.workout.data.local.toDomain
import dev.workout.domain.model.NewRoutine
import dev.workout.domain.model.Cardio
import dev.workout.domain.model.ExerciseDraft
import dev.workout.domain.model.ExerciseKind
import dev.workout.domain.model.Routine
import dev.workout.domain.model.RoutineDraft
import dev.workout.domain.model.Swim
import dev.workout.domain.model.Weight
import dev.workout.domain.repository.RoutineInUseException
import dev.workout.domain.repository.RoutineRepository
import java.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class RoomRoutineRepository(
    private val db: AppDatabase,
    private val clock: Clock,
    private val newId: () -> String = ::randomId,
) : RoutineRepository {

    private val dao = db.routineDao()
    private val sessionDao = db.sessionDao()

    override fun observeRoutines(): Flow<List<Routine>> =
        combine(dao.observeRoutines(), dao.observeExercises()) { routines, exercises ->
            val byRoutine = exercises.groupBy { it.routineId }
            routines.map { it.toDomain(byRoutine[it.id].orEmpty()) }
        }

    override suspend fun getRoutine(id: String): Routine? = db.withTransaction {
        dao.getRoutine(id)?.toDomain(dao.getExercisesForRoutine(id))
    }

    override suspend fun seedIfEmpty(routines: List<NewRoutine>): Boolean = db.withTransaction {
        if (dao.countAllRoutinesIncludingDeleted() > 0) return@withTransaction false
        val now = clock.millis()
        routines.forEachIndexed { routineIndex, routine ->
            val routineId = newId()
            dao.insertRoutine(
                RoutineEntity(
                    id = routineId,
                    name = routine.name,
                    sortOrder = routineIndex,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            dao.insertExercises(
                routine.exercises.mapIndexed { exerciseIndex, exercise ->
                    ExerciseEntity(
                        id = newId(),
                        routineId = routineId,
                        name = exercise.name,
                        sortOrder = exerciseIndex,
                        targetSets = targetSetsFor(exercise.kind, exercise.targetSets),
                        targetReps = exercise.targetReps,
                        targetWeight = Weight.normalize(exercise.targetWeight),
                        kind = exercise.kind.name,
                        targetDurationSec = exercise.targetDurationSec.coerceAtLeast(0),
                        targetDistance = Cardio.normalizeDistance(exercise.targetDistance),
                        targetIncline = Cardio.normalizeIncline(exercise.targetIncline),
                        targetIntervalSec = exercise.targetIntervalSec.coerceAtLeast(0),
                        targetYards = Swim.normalizeYards(exercise.targetYards),
                        createdAt = now,
                        updatedAt = now,
                    )
                },
            )
        }
        true
    }

    override suspend fun createRoutine(draft: RoutineDraft): Routine {
        requireValid(draft)
        val id = db.withTransaction {
            val now = clock.millis()
            val routine = RoutineEntity(
                id = newId(),
                name = draft.name.trim(),
                sortOrder = dao.maxSortOrderIncludingDeleted() + 1,
                createdAt = now,
                updatedAt = now,
            )
            dao.insertRoutine(routine)
            dao.insertExercises(
                draft.exercises.mapIndexed { index, exercise -> newExercise(routine.id, index, exercise, now) },
            )
            routine.id
        }
        return checkNotNull(getRoutine(id))
    }

    override suspend fun updateRoutine(id: String, draft: RoutineDraft): Routine {
        requireValid(draft)
        db.withTransaction {
            val routine = requireNotNull(dao.getRoutine(id)) { "Unknown routine $id" }
            requireNotInUse(id)
            val now = clock.millis()

            val name = draft.name.trim()
            if (routine.name != name) dao.updateRoutine(routine.copy(name = name, updatedAt = now))

            val existing = dao.getExercisesForRoutine(id).associateBy { it.id }
            val keptIds = draft.exercises.mapNotNull { it.id }.toSet()
            require(keptIds.size == draft.exercises.count { it.id != null }) { "Duplicate exercise in draft" }
            keptIds.forEach { require(it in existing) { "Exercise $it isn't in routine $id" } }

            val changed = mutableListOf<ExerciseEntity>()
            val added = mutableListOf<ExerciseEntity>()
            draft.exercises.forEachIndexed { index, exercise ->
                val current = exercise.id?.let(existing::getValue)
                if (current == null) {
                    added += newExercise(id, index, exercise, now)
                } else {
                    val updated = current.copy(
                        name = exercise.name.trim(),
                        sortOrder = index,
                        targetSets = targetSetsFor(exercise.kind, exercise.targetSets),
                        targetReps = exercise.targetReps,
                        targetWeight = Weight.normalize(exercise.targetWeight),
                        kind = exercise.kind.name,
                        targetDurationSec = exercise.targetDurationSec,
                        targetDistance = Cardio.normalizeDistance(exercise.targetDistance),
                        targetIncline = Cardio.normalizeIncline(exercise.targetIncline),
                        targetIntervalSec = exercise.targetIntervalSec.coerceAtLeast(0),
                        targetYards = Swim.normalizeYards(exercise.targetYards),
                    )
                    if (updated != current) changed += updated.copy(updatedAt = now)
                }
            }
            existing.values.filter { it.id !in keptIds }.forEach {
                changed += it.copy(deletedAt = now, updatedAt = now)
            }
            if (changed.isNotEmpty()) dao.updateExercises(changed)
            if (added.isNotEmpty()) dao.insertExercises(added)
        }
        return checkNotNull(getRoutine(id))
    }

    override suspend fun deleteRoutine(id: String) {
        db.withTransaction {
            val routine = requireNotNull(dao.getRoutine(id)) { "Unknown routine $id" }
            requireNotInUse(id)
            val now = clock.millis()
            dao.updateExercises(dao.getExercisesForRoutine(id).map { it.copy(deletedAt = now, updatedAt = now) })
            dao.updateRoutine(routine.copy(deletedAt = now, updatedAt = now))
        }
    }

    private fun requireValid(draft: RoutineDraft) {
        val problems = draft.problems()
        require(problems.isEmpty()) { problems.joinToString(" ") }
    }

    private suspend fun requireNotInUse(routineId: String) {
        if (sessionDao.getInProgressSession()?.routineId == routineId) throw RoutineInUseException(routineId)
    }

    private fun newExercise(routineId: String, index: Int, draft: ExerciseDraft, now: Long) = ExerciseEntity(
        id = newId(),
        routineId = routineId,
        name = draft.name.trim(),
        sortOrder = index,
        targetSets = targetSetsFor(draft.kind, draft.targetSets),
        targetReps = draft.targetReps,
        targetWeight = Weight.normalize(draft.targetWeight),
        kind = draft.kind.name,
        targetDurationSec = draft.targetDurationSec,
        targetDistance = Cardio.normalizeDistance(draft.targetDistance),
        targetIncline = Cardio.normalizeIncline(draft.targetIncline),
        targetIntervalSec = draft.targetIntervalSec.coerceAtLeast(0),
        targetYards = Swim.normalizeYards(draft.targetYards),
        createdAt = now,
        updatedAt = now,
    )

    /** A cardio or swim exercise is always one entry per session. */
    private fun targetSetsFor(kind: ExerciseKind, sets: Int): Int =
        if (kind == ExerciseKind.CARDIO || kind == ExerciseKind.SWIM) 1 else sets
}
