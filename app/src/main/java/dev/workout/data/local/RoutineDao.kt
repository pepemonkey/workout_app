package dev.workout.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RoutineDao {
    @Query("SELECT * FROM routine WHERE deletedAt IS NULL ORDER BY sortOrder")
    fun observeRoutines(): Flow<List<RoutineEntity>>

    @Query("SELECT * FROM exercise WHERE deletedAt IS NULL ORDER BY sortOrder")
    fun observeExercises(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM routine WHERE id = :id AND deletedAt IS NULL")
    suspend fun getRoutine(id: String): RoutineEntity?

    @Query("SELECT * FROM exercise WHERE routineId = :routineId AND deletedAt IS NULL ORDER BY sortOrder")
    suspend fun getExercisesForRoutine(routineId: String): List<ExerciseEntity>

    @Query("SELECT * FROM exercise WHERE id = :id AND deletedAt IS NULL")
    suspend fun getExercise(id: String): ExerciseEntity?

    /**
     * Counts every routine row, soft-deleted ones included. Used only by seeding, which must never
     * run again once any routine has existed.
     */
    @Query("SELECT COUNT(*) FROM routine")
    suspend fun countAllRoutinesIncludingDeleted(): Int

    /**
     * Highest routine sortOrder, soft-deleted rows included, or -1 if there are none. Used to put a
     * new routine after every routine that has ever existed.
     */
    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM routine")
    suspend fun maxSortOrderIncludingDeleted(): Int

    @Insert
    suspend fun insertRoutine(routine: RoutineEntity)

    @Insert
    suspend fun insertExercises(exercises: List<ExerciseEntity>)

    @Update
    suspend fun updateRoutine(routine: RoutineEntity)

    @Update
    suspend fun updateExercise(exercise: ExerciseEntity)

    @Update
    suspend fun updateExercises(exercises: List<ExerciseEntity>)
}
