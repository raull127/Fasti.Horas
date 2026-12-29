package com.graficasbk.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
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
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun employeeDao(): EmployeeDao
    abstract fun workShiftDao(): WorkShiftDao
    abstract fun modificationLogDao(): ModificationLogDao
    abstract fun dailyScheduleMetaDao(): DailyScheduleMetaDao

    companion object {
        private const val DATABASE_NAME = "graficas_bk.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}