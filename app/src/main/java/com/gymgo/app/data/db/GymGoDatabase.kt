package com.gymgo.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlanCycleEntity::class,
        PlanDayEntity::class,
        PlanExerciseEntity::class,
        WorkoutSessionEntity::class,
        LoggedExerciseEntity::class,
        LoggedSetEntity::class,
        BodyMetricEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class GymGoDatabase : RoomDatabase() {
    abstract fun planDao(): PlanDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun bodyMetricDao(): BodyMetricDao

    companion object {
        const val DB_NAME = "gymgo.db"

        @Volatile
        private var INSTANCE: GymGoDatabase? = null

        fun getInstance(context: Context): GymGoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: build(context.applicationContext).also { INSTANCE = it }
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE plan_exercises ADD COLUMN setRestSecondsJson TEXT")
                db.execSQL("ALTER TABLE logged_exercises ADD COLUMN setRestSecondsJson TEXT")
                db.execSQL("ALTER TABLE logged_sets ADD COLUMN restSeconds INTEGER")
            }
        }

        private fun build(context: Context): GymGoDatabase {
            return Room.databaseBuilder(context, GymGoDatabase::class.java, DB_NAME)
                .addMigrations(MIGRATION_1_2)
                .fallbackToDestructiveMigration(dropAllTables = false)
                .build()
        }

        fun closeAndReset() {
            synchronized(this) {
                INSTANCE?.close()
                INSTANCE = null
            }
        }
    }
}
