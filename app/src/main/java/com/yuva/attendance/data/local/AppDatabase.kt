package com.yuva.attendance.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.yuva.attendance.ui.i18n.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.yuvaDataStore by preferencesDataStore(name = "yuva_preferences")

class PreferencesStore(private val context: Context) {
    private val keyDarkMode = booleanPreferencesKey("dark_mode")
    private val keyLanguage = stringPreferencesKey("app_language")

    val darkMode: Flow<Boolean> = context.yuvaDataStore.data.map { it[keyDarkMode] ?: false }
    val language: Flow<AppLanguage> = context.yuvaDataStore.data.map {
        when (it[keyLanguage]) {
            "hi" -> AppLanguage.HINDI
            else -> AppLanguage.ENGLISH
        }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.yuvaDataStore.edit { it[keyDarkMode] = enabled }
    }

    suspend fun setLanguage(lang: AppLanguage) {
        context.yuvaDataStore.edit { it[keyLanguage] = lang.code }
    }
}

@Entity(tableName = "cached_users")
data class CachedUserEntity(
    @PrimaryKey val uid: String,
    val employeeCode: String,
    val name: String,
    val mobile: String,
    val role: String,
    val status: String,
    val department: String,
    val shiftId: String,
    val location: String
)

@Entity(tableName = "cached_attendance")
data class CachedAttendanceEntity(
    @PrimaryKey val recordId: String,
    val userId: String,
    val employeeCode: String,
    val employeeName: String,
    val dateKey: String,
    val checkInTime: String,
    val checkOutTime: String,
    val status: String,
    val shiftId: String,
    val location: String,
    val workingMinutes: Long
)

@Entity(tableName = "pending_sync")
data class PendingSyncEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val userId: String,
    val employeeCode: String,
    val employeeName: String,
    val dateKey: String,
    val timeStr: String,
    val status: String,
    val location: String,
    val tokenId: String,
    val createdAtMs: Long
)

@Dao
interface YuvaDao {
    @Query("SELECT * FROM cached_users ORDER BY name ASC")
    fun observeUsers(): Flow<List<CachedUserEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUsers(items: List<CachedUserEntity>)

    @Query("DELETE FROM cached_users")
    suspend fun clearUsers()

    @Query("SELECT * FROM cached_attendance ORDER BY dateKey DESC, checkInTime DESC")
    fun observeAttendance(): Flow<List<CachedAttendanceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttendance(items: List<CachedAttendanceEntity>)

    @Query("DELETE FROM cached_attendance")
    suspend fun clearAttendance()

    @Query("SELECT * FROM pending_sync ORDER BY createdAtMs ASC")
    fun observePendingSync(): Flow<List<PendingSyncEntity>>

    @Query("SELECT * FROM pending_sync ORDER BY createdAtMs ASC")
    suspend fun getPendingSyncList(): List<PendingSyncEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueuePendingSync(item: PendingSyncEntity)

    @Query("DELETE FROM pending_sync WHERE id = :id")
    suspend fun deletePendingSync(id: Long)
}

@Database(
    entities = [CachedUserEntity::class, CachedAttendanceEntity::class, PendingSyncEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun yuvaDao(): YuvaDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "yuva_offline.db"
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
        }
    }
}
