package dev.workout.data.seed

import dev.workout.domain.model.NewExercise
import dev.workout.domain.model.NewRoutine
import dev.workout.domain.repository.RoutineRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class SeedFileDto(val routines: List<SeedRoutineDto>)

@Serializable
data class SeedRoutineDto(val name: String, val exercises: List<SeedExerciseDto>)

@Serializable
data class SeedExerciseDto(val name: String, val sets: Int, val reps: Int, val weight: Double)

/**
 * Loads the bundled routines into the database on first launch. The repository inserts them in one
 * transaction and skips seeding if any routine already exists.
 *
 * @param readSeedJson returns the contents of `assets/seed_routines.json`.
 */
class SeedLoader(
    private val routineRepository: RoutineRepository,
    private val readSeedJson: () -> String,
) {
    /** Returns true if routines were inserted. */
    suspend fun seedIfNeeded(): Boolean {
        val routines = parse(readSeedJson())
        return routineRepository.seedIfEmpty(routines)
    }

    companion object {
        const val ASSET_NAME = "seed_routines.json"

        private val json = Json { ignoreUnknownKeys = false }

        fun parse(text: String): List<NewRoutine> =
            json.decodeFromString<SeedFileDto>(text).routines.map { routine ->
                NewRoutine(
                    name = routine.name,
                    exercises = routine.exercises.map {
                        NewExercise(
                            name = it.name,
                            targetSets = it.sets,
                            targetReps = it.reps,
                            targetWeight = it.weight,
                        )
                    },
                )
            }
    }
}
