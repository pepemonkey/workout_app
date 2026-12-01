package dev.workout.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v1 → v2: session_set gets a per-set target snapshot (targetReps, targetWeight), and reps/weight
 * become nullable "what was actually done" values.
 *
 * In v1 the reps/weight columns held the prefilled target, edited to what was done, so existing rows
 * copy them into both the target and the logged values. Changing nullability needs a table rebuild.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `session_set_new` (" +
                "`id` TEXT NOT NULL, `sessionExerciseId` TEXT NOT NULL, `setNumber` INTEGER NOT NULL, " +
                "`reps` INTEGER, `weight` REAL, `targetReps` INTEGER NOT NULL, `targetWeight` REAL NOT NULL, " +
                "`completed` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                "`deletedAt` INTEGER, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`sessionExerciseId`) REFERENCES `session_exercise`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE NO ACTION )",
        )
        db.execSQL(
            "INSERT INTO `session_set_new` (`id`, `sessionExerciseId`, `setNumber`, `reps`, `weight`, " +
                "`targetReps`, `targetWeight`, `completed`, `createdAt`, `updatedAt`, `deletedAt`) " +
                "SELECT `id`, `sessionExerciseId`, `setNumber`, `reps`, `weight`, `reps`, `weight`, " +
                "`completed`, `createdAt`, `updatedAt`, `deletedAt` FROM `session_set`",
        )
        db.execSQL("DROP TABLE `session_set`")
        db.execSQL("ALTER TABLE `session_set_new` RENAME TO `session_set`")
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_session_set_sessionExerciseId` " +
                "ON `session_set` (`sessionExerciseId`)",
        )
    }
}

/**
 * v2 → v3: cardio exercises. Every new column has a default, so plain ADD COLUMN is enough and every
 * existing row becomes a weights exercise with zero cardio values. Nothing is rebuilt or dropped.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `exercise` ADD COLUMN `kind` TEXT NOT NULL DEFAULT 'WEIGHTS'")
        db.execSQL("ALTER TABLE `exercise` ADD COLUMN `targetDurationSec` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `exercise` ADD COLUMN `targetDistance` REAL NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `session_exercise` ADD COLUMN `kind` TEXT NOT NULL DEFAULT 'WEIGHTS'")
        db.execSQL("ALTER TABLE `session_set` ADD COLUMN `targetDurationSec` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `session_set` ADD COLUMN `targetDistance` REAL NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `session_set` ADD COLUMN `durationSec` INTEGER")
        db.execSQL("ALTER TABLE `session_set` ADD COLUMN `distance` REAL")
    }
}

/**
 * v3 → v4: cardio incline, in percent. Same approach as v2 → v3: plain ADD COLUMN with defaults, so
 * existing rows get zero incline targets and an unlogged incline.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `exercise` ADD COLUMN `targetIncline` REAL NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `session_set` ADD COLUMN `targetIncline` REAL NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `session_set` ADD COLUMN `incline` REAL")
    }
}

/**
 * v4 → v5: swim exercises — interval in whole seconds and yards per rep. Same approach as v3 → v4:
 * plain ADD COLUMN with defaults, so existing rows get zero swim targets and an unlogged interval.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `exercise` ADD COLUMN `targetIntervalSec` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `exercise` ADD COLUMN `targetYards` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `session_set` ADD COLUMN `targetIntervalSec` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `session_set` ADD COLUMN `targetYards` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `session_set` ADD COLUMN `intervalSec` INTEGER")
    }
}

val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
