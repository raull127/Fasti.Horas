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
    @Query(
        "SELECT * FROM work_shifts " +
                "WHERE ownerLegajo = :ownerLegajo AND employeeLegajo = :legajo " +
                "ORDER BY dateIso ASC"
    )
    fun observeShiftsForEmployee(ownerLegajo: String, legajo: String): Flow<List<WorkShiftEntity>>

    @Query(
        "SELECT * FROM work_shifts " +
                "WHERE ownerLegajo = :ownerLegajo AND employeeLegajo = :legajo " +
                "AND dateIso BETWEEN :startDateIso AND :endDateIso " +
                "ORDER BY dateIso ASC"
    )
    fun observeShiftsInRange(
        ownerLegajo: String,
        legajo: String,
        startDateIso: String,
        endDateIso: String
    ): Flow<List<WorkShiftEntity>>

    @Query(
        "SELECT * FROM work_shifts " +
                "WHERE ownerLegajo = :ownerLegajo AND dateIso = :dateIso " +
                "ORDER BY status DESC, startTimeIso ASC"
    )
    fun observeShiftsByDate(ownerLegajo: String, dateIso: String): Flow<List<WorkShiftEntity>>

    @Query(
        "SELECT * FROM work_shifts " +
                "WHERE ownerLegajo = :ownerLegajo AND employeeLegajo = :legajo AND dateIso = :dateIso " +
                "LIMIT 1"
    )
    suspend fun getShift(ownerLegajo: String, legajo: String, dateIso: String): WorkShiftEntity?

    @Query(
        "SELECT * FROM work_shifts " +
                "WHERE ownerLegajo = :ownerLegajo AND employeeLegajo = :legajo " +
                "ORDER BY dateIso ASC"
    )
    suspend fun getAllShiftsForEmployee(ownerLegajo: String, legajo: String): List<WorkShiftEntity>

    @Query(
        "SELECT * FROM work_shifts " +
                "WHERE ownerLegajo = :ownerLegajo " +
                "ORDER BY dateIso ASC, employeeLegajo ASC"
    )
    suspend fun getAllShifts(ownerLegajo: String): List<WorkShiftEntity>

    @Query(
        "SELECT DISTINCT dateIso FROM work_shifts " +
                "WHERE ownerLegajo = :ownerLegajo " +
                "ORDER BY dateIso DESC"
    )
    fun observeDatesWithShifts(ownerLegajo: String): Flow<List<String>>

    @Query(
        "SELECT DISTINCT employeeLegajo FROM work_shifts " +
                "WHERE ownerLegajo = :ownerLegajo AND dateIso >= :fromDateIso"
    )
    fun observeDistinctEmployeeLegajosSince(
        ownerLegajo: String,
        fromDateIso: String
    ): Flow<List<String>>

    @Upsert
    suspend fun upsertShift(shift: WorkShiftEntity)

    @Upsert
    suspend fun upsertShifts(shifts: List<WorkShiftEntity>)

    @Query(
        "DELETE FROM work_shifts " +
                "WHERE ownerLegajo = :ownerLegajo AND employeeLegajo = :legajo AND dateIso = :dateIso"
    )
    suspend fun deleteShift(ownerLegajo: String, legajo: String, dateIso: String)

    // Migra turnos propios y el propietario de la planilla al cambiar de legajo en Perfil
    @Query("UPDATE OR IGNORE work_shifts SET ownerLegajo = :newOwner WHERE ownerLegajo = :oldOwner")
    suspend fun migrateOwnerLegajoIgnoringConflicts(oldOwner: String, newOwner: String)

    @Query(
        "UPDATE OR IGNORE work_shifts SET employeeLegajo = :newLegajo " +
                "WHERE ownerLegajo = :ownerLegajo AND employeeLegajo = :oldLegajo"
    )
    suspend fun migrateEmployeeLegajoIgnoringConflicts(
        ownerLegajo: String,
        oldLegajo: String,
        newLegajo: String
    )

    @Query("DELETE FROM work_shifts WHERE ownerLegajo = :ownerLegajo AND dateIso = :dateIso")
    suspend fun deleteAllShiftsByDate(ownerLegajo: String, dateIso: String)

    @Query("DELETE FROM work_shifts WHERE ownerLegajo = :ownerLegajo")
    suspend fun deleteAllForOwner(ownerLegajo: String)
}

@Dao
interface ModificationLogDao {
    @Query(
        "SELECT * FROM modification_logs " +
                "WHERE ownerLegajo = :ownerLegajo " +
                "ORDER BY timestampMillis DESC, id DESC"
    )
    fun observeAllLogs(ownerLegajo: String): Flow<List<ModificationLogEntity>>

    @Insert
    suspend fun insertLog(log: ModificationLogEntity)

    @Query(
        "DELETE FROM modification_logs " +
                "WHERE ownerLegajo = :ownerLegajo " +
                "AND id NOT IN (" +
                "  SELECT id FROM modification_logs " +
                "  WHERE ownerLegajo = :ownerLegajo " +
                "  ORDER BY timestampMillis DESC, id DESC " +
                "  LIMIT :maxEntries" +
                ")"
    )
    suspend fun trimLogsForOwner(ownerLegajo: String, maxEntries: Int)

    @Query("DELETE FROM modification_logs WHERE ownerLegajo = :ownerLegajo")
    suspend fun clearAllLogs(ownerLegajo: String)

    @Query("UPDATE modification_logs SET ownerLegajo = :newOwner WHERE ownerLegajo = :oldOwner")
    suspend fun migrateOwnerLegajo(oldOwner: String, newOwner: String)
}

@Dao
interface DailyScheduleMetaDao {
    @Query(
        "SELECT * FROM daily_schedule_meta " +
                "WHERE ownerLegajo = :ownerLegajo AND dateIso = :dateIso LIMIT 1"
    )
    fun observeMetaByDate(ownerLegajo: String, dateIso: String): Flow<DailyScheduleMetaEntity?>

    @Query(
        "SELECT * FROM daily_schedule_meta " +
                "WHERE ownerLegajo = :ownerLegajo AND dateIso = :dateIso LIMIT 1"
    )
    suspend fun getMetaByDate(ownerLegajo: String, dateIso: String): DailyScheduleMetaEntity?

    @Query("SELECT * FROM daily_schedule_meta WHERE ownerLegajo = :ownerLegajo ORDER BY dateIso ASC")
    suspend fun getAllMetas(ownerLegajo: String): List<DailyScheduleMetaEntity>

    @Query("SELECT * FROM daily_schedule_meta WHERE ownerLegajo = :ownerLegajo ORDER BY dateIso DESC")
    fun observeAllMetas(ownerLegajo: String): Flow<List<DailyScheduleMetaEntity>>

    @Upsert
    suspend fun upsertMeta(meta: DailyScheduleMetaEntity)

    @Query(
        "UPDATE daily_schedule_meta SET imageFilePath = NULL " +
                "WHERE ownerLegajo = :ownerLegajo AND dateIso = :dateIso"
    )
    suspend fun clearImagePath(ownerLegajo: String, dateIso: String)

    @Query("DELETE FROM daily_schedule_meta WHERE ownerLegajo = :ownerLegajo AND dateIso = :dateIso")
    suspend fun deleteMetaByDate(ownerLegajo: String, dateIso: String)

    @Query("UPDATE OR IGNORE daily_schedule_meta SET ownerLegajo = :newOwner WHERE ownerLegajo = :oldOwner")
    suspend fun migrateOwnerLegajoIgnoringConflicts(oldOwner: String, newOwner: String)

    @Query("DELETE FROM daily_schedule_meta WHERE ownerLegajo = :ownerLegajo")
    suspend fun deleteAllForOwner(ownerLegajo: String)
}