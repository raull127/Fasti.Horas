package com.graficasbk.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.graficasbk.app.data.local.dao.DailyScheduleMetaDao
import com.graficasbk.app.data.local.dao.EmployeeDao
import com.graficasbk.app.data.local.dao.ModificationLogDao
import com.graficasbk.app.data.local.dao.WorkShiftDao
import com.graficasbk.app.data.local.entity.DailyScheduleMetaEntity
import com.graficasbk.app.data.local.entity.EmployeeEntity
import com.graficasbk.app.data.local.entity.ModificationLogEntity
import com.graficasbk.app.data.local.entity.WorkShiftEntity

@Database(
    entities = [
        EmployeeEntity::class,
        WorkShiftEntity::class,
        ModificationLogEntity::class,
        DailyScheduleMetaEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun employeeDao(): EmployeeDao
    abstract fun workShiftDao(): WorkShiftDao
    abstract fun modificationLogDao(): ModificationLogDao
    abstract fun dailyScheduleMetaDao(): DailyScheduleMetaDao

    companion object {
        private const val DATABASE_NAME = "graficas_bk.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_schedule_meta` (
                        `dateIso` TEXT NOT NULL,
                        `storeName` TEXT NOT NULL,
                        `scheduleVersion` INTEGER NOT NULL,
                        `imageFilePath` TEXT,
                        `expectedAssignments` INTEGER,
                        `expectedTotalHours` INTEGER,
                        PRIMARY KEY(`dateIso`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `employees` ADD COLUMN `isRegisteredAccount` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "UPDATE `employees` SET `isRegisteredAccount` = 1 WHERE `isCurrentUser` = 1"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `work_shifts` ADD COLUMN `displayOrder` INTEGER DEFAULT NULL")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}