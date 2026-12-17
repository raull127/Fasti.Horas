package com.graficasbk.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import com.graficasbk.app.data.local.entity.DailyScheduleMetaEntity
import com.graficasbk.app.data.local.entity.EmployeeEntity
import com.graficasbk.app.data.local.entity.ModificationLogEntity
import com.graficasbk.app.data.local.entity.WorkShiftEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EmployeeDao {
    @Query("SELECT * FROM employees WHERE isCurrentUser = 1 LIMIT 1")
    fun observeCurrentUser(): Flow<EmployeeEntity?>

    @Query("SELECT * FROM employees WHERE isCurrentUser = 1 LIMIT 1")
    suspend fun getCurrentUser(): EmployeeEntity?

    @Query("SELECT * FROM employees WHERE legajo = :legajo LIMIT 1")
    suspend fun getEmployeeByLegajo(legajo: String): EmployeeEntity?

    @Query(
        "SELECT * FROM employees WHERE isRegisteredAccount = 1 " +
                "ORDER BY isCurrentUser DESC, fullName ASC"
    )
    fun observeRegisteredAccounts(): Flow<List<EmployeeEntity>>

    @Query(
        "SELECT * FROM employees WHERE isRegisteredAccount = 1 " +
                "ORDER BY isCurrentUser DESC, fullName ASC"
    )
    suspend fun getRegisteredAccounts(): List<EmployeeEntity>

    @Query("SELECT * FROM employees ORDER BY fullName ASC")
    fun observeAllEmployees(): Flow<List<EmployeeEntity>>

    @Query("SELECT * FROM employees ORDER BY fullName ASC")
    suspend fun getAllEmployees(): List<EmployeeEntity>

    @Upsert
    suspend fun upsertEmployee(employee: EmployeeEntity)

    @Upsert
    suspend fun upsertEmployees(employees: List<EmployeeEntity>)

    @Query("UPDATE employees SET isCurrentUser = 0")
    suspend fun clearCurrentUserFlags()

    @Query("UPDATE employees SET isCurrentUser = 1 WHERE legajo = :legajo")
    suspend fun setCurrentUser(legajo: String)

    @Query("UPDATE employees SET isRegisteredAccount = 0, isCurrentUser = 0 WHERE legajo = :legajo")
    suspend fun unregisterAccount(legajo: String)
}

@Dao
interface WorkShiftDao {
    @Query("SELECT * FROM work_shifts WHERE employeeLegajo = :legajo ORDER BY dateIso ASC")
    fun observeShiftsForEmployee(legajo: String): Flow<List<WorkShiftEntity>>

    @Query(
        "SELECT * FROM work_shifts " +
                "WHERE employeeLegajo = :legajo AND dateIso BETWEEN :startDateIso AND :endDateIso " +
                "ORDER BY dateIso ASC"
    )
    fun observeShiftsInRange(
        legajo: String,
        startDateIso: String,
        endDateIso: String
    ): Flow<List<WorkShiftEntity>>

    @Query("SELECT * FROM work_shifts WHERE dateIso = :dateIso ORDER BY status DESC, startTimeIso ASC")
    fun observeShiftsByDate(dateIso: String): Flow<List<WorkShiftEntity>>

    @Query("SELECT * FROM work_shifts WHERE employeeLegajo = :legajo AND dateIso = :dateIso LIMIT 1")
    suspend fun getShift(legajo: String, dateIso: String): WorkShiftEntity?

    @Query("SELECT * FROM work_shifts WHERE employeeLegajo = :legajo ORDER BY dateIso ASC")
    suspend fun getAllShiftsForEmployee(legajo: String): List<WorkShiftEntity>

    @Query("SELECT * FROM work_shifts ORDER BY dateIso ASC, employeeLegajo ASC")
    suspend fun getAllShifts(): List<WorkShiftEntity>

    @Query("SELECT DISTINCT dateIso FROM work_shifts ORDER BY dateIso DESC")
    fun observeDatesWithShifts(): Flow<List<String>>

    @Upsert
    suspend fun upsertShift(shift: WorkShiftEntity)

    @Upsert
    suspend fun upsertShifts(shifts: List<WorkShiftEntity>)

    @Query("DELETE FROM work_shifts WHERE employeeLegajo = :legajo AND dateIso = :dateIso")
    suspend fun deleteShift(legajo: String, dateIso: String)

    // Evita crash por colisión de clave primaria (dateIso, employeeLegajo)
    @Query("UPDATE OR IGNORE work_shifts SET employeeLegajo = :newLegajo WHERE employeeLegajo = :oldLegajo")
    suspend fun migrateEmployeeLegajoIgnoringConflicts(oldLegajo: String, newLegajo: String)

    @Query("DELETE FROM work_shifts WHERE employeeLegajo = :legajo")
    suspend fun deleteAllShiftsForEmployee(legajo: String)

    @Query("DELETE FROM work_shifts WHERE dateIso = :dateIso")
    suspend fun deleteAllShiftsByDate(dateIso: String)
}

@Dao
interface ModificationLogDao {
    @Query("SELECT * FROM modification_logs ORDER BY timestampMillis DESC, id DESC")
    fun observeAllLogs(): Flow<List<ModificationLogEntity>>

    @Insert
    suspend fun insertLog(log: ModificationLogEntity)

    @Query("DELETE FROM modification_logs")
    suspend fun clearAllLogs()
}

@Dao
interface DailyScheduleMetaDao {
    @Query("SELECT * FROM daily_schedule_meta WHERE dateIso = :dateIso LIMIT 1")
    fun observeMetaByDate(dateIso: String): Flow<DailyScheduleMetaEntity?>

    @Query("SELECT * FROM daily_schedule_meta WHERE dateIso = :dateIso LIMIT 1")
    suspend fun getMetaByDate(dateIso: String): DailyScheduleMetaEntity?

    @Query("SELECT * FROM daily_schedule_meta ORDER BY dateIso ASC")
    suspend fun getAllMetas(): List<DailyScheduleMetaEntity>

    @Query("SELECT * FROM daily_schedule_meta ORDER BY dateIso DESC")
    fun observeAllMetas(): Flow<List<DailyScheduleMetaEntity>>

    @Upsert
    suspend fun upsertMeta(meta: DailyScheduleMetaEntity)

    @Query("UPDATE daily_schedule_meta SET imageFilePath = NULL WHERE dateIso = :dateIso")
    suspend fun clearImagePath(dateIso: String)

    @Query("DELETE FROM daily_schedule_meta WHERE dateIso = :dateIso")
    suspend fun deleteMetaByDate(dateIso: String)
}