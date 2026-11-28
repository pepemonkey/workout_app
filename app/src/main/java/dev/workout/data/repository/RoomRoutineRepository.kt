package dev.workout.data.repository

import androidx.room.withTransaction
import dev.workout.data.local.AppDatabase
import dev.workout.data.local.ExerciseEntity
import dev.workout.data.local.RoutineEntity
import dev.workout.data.local.toDomain
import dev.workout.domain.model.NewRoutine
import dev.workout.domain.model.Routine
import dev.workout.domain.model.Weight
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
                        targetSets = exercise.targetSets,
                        targetReps = exercise.targetReps,
                        targetWeight = Weight.normalize(exercise.targetWeight),
                        createdAt = now,
                        updatedAt = now,
                    )
                },
            )
        }
        true
    }
}
