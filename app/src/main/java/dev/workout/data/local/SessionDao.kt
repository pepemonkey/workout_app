package dev.workout.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    // Sessions

    @Query("SELECT * FROM session WHERE id = :id AND deletedAt IS NULL")
    suspend fun getSession(id: String): SessionEntity?

    @Query("SELECT * FROM session WHERE id = :id AND deletedAt IS NULL")
    fun observeSession(id: String): Flow<SessionEntity?>

    @Query(
        "SELECT * FROM session WHERE status = 'IN_PROGRESS' AND deletedAt IS NULL " +
            "ORDER BY startedAt DESC LIMIT 1",
    )
    suspend fun getInProgressSession(): SessionEntity?

    @Query(
        "SELECT * FROM session WHERE status = 'IN_PROGRESS' AND deletedAt IS NULL " +
            "ORDER BY startedAt DESC LIMIT 1",
    )
    fun observeInProgressSession(): Flow<SessionEntity?>

    @Insert
    suspend fun insertSession(session: SessionEntity)

    @Update
    suspend fun updateSession(session: SessionEntity)

    @Query(
        """
        SELECT s.id, s.routineName, s.startedAt, s.completedAt, s.zoneId,
            (SELECT COUNT(*) FROM session_set ss
                JOIN session_exercise se ON ss.sessionExerciseId = se.id
                WHERE se.sessionId = s.id AND se.deletedAt IS NULL AND ss.deletedAt IS NULL
                    AND ss.completed = 1) AS completedSets,
            (SELECT COUNT(*) FROM session_set ss
                JOIN session_exercise se ON ss.sessionExerciseId = se.id
                WHERE se.sessionId = s.id AND se.deletedAt IS NULL AND ss.deletedAt IS NULL) AS totalSets
        FROM session s
        WHERE s.status = 'COMPLETED' AND s.deletedAt IS NULL
        ORDER BY s.completedAt DESC, s.startedAt DESC
        """,
    )
    fun observeCompletedSessionSummaries(): Flow<List<SessionSummaryRow>>

    @Query(
        """
        SELECT routineId, MAX(completedAt) AS completedAt FROM session
        WHERE status = 'COMPLETED' AND deletedAt IS NULL AND completedAt IS NOT NULL
        GROUP BY routineId
        """,
    )
    fun observeLastCompletedByRoutine(): Flow<List<LastCompletedRow>>

    // Session exercises

    @Query("SELECT * FROM session_exercise WHERE sessionId = :sessionId AND deletedAt IS NULL ORDER BY sortOrder")
    suspend fun getSessionExercises(sessionId: String): List<SessionExerciseEntity>

    @Query("SELECT * FROM session_exercise WHERE sessionId = :sessionId AND deletedAt IS NULL ORDER BY sortOrder")
    fun observeSessionExercises(sessionId: String): Flow<List<SessionExerciseEntity>>

    @Query("SELECT * FROM session_exercise WHERE id = :id AND deletedAt IS NULL")
    suspend fun getSessionExercise(id: String): SessionExerciseEntity?

    @Insert
    suspend fun insertSessionExercises(exercises: List<SessionExerciseEntity>)

    // Sets

    @Query("SELECT * FROM session_set WHERE id = :id AND deletedAt IS NULL")
    suspend fun getSet(id: String): SessionSetEntity?

    @Query(
        "SELECT * FROM session_set WHERE sessionExerciseId = :sessionExerciseId AND deletedAt IS NULL " +
            "ORDER BY setNumber",
    )
    suspend fun getSetsForSessionExercise(sessionExerciseId: String): List<SessionSetEntity>

    @Query(
        """
        SELECT ss.* FROM session_set ss
        JOIN session_exercise se ON ss.sessionExerciseId = se.id
        WHERE se.sessionId = :sessionId AND se.deletedAt IS NULL AND ss.deletedAt IS NULL
        ORDER BY ss.setNumber
        """,
    )
    suspend fun getSetsForSession(sessionId: String): List<SessionSetEntity>

    @Query(
        """
        SELECT ss.* FROM session_set ss
        JOIN session_exercise se ON ss.sessionExerciseId = se.id
        WHERE se.sessionId = :sessionId AND se.deletedAt IS NULL AND ss.deletedAt IS NULL
        ORDER BY ss.setNumber
        """,
    )
    fun observeSetsForSession(sessionId: String): Flow<List<SessionSetEntity>>

    @Insert
    suspend fun insertSets(sets: List<SessionSetEntity>)

    @Update
    suspend fun updateSets(sets: List<SessionSetEntity>)
}
