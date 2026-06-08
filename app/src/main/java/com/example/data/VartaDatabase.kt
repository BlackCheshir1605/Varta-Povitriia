package com.example.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface RegionSettingDao {
    @Query("SELECT * FROM region_settings")
    fun getAllSettingsFlow(): Flow<List<RegionSetting>>

    @Query("SELECT * FROM region_settings")
    suspend fun getAllSettings(): List<RegionSetting>

    @Query("SELECT * FROM region_settings WHERE regionId = :regionId")
    suspend fun getSettingById(regionId: String): RegionSetting?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSettings(settings: List<RegionSetting>)

    @Update
    suspend fun updateSetting(setting: RegionSetting)
}

@Dao
interface AlertHistoryDao {
    @Query("SELECT * FROM alert_history ORDER BY endTime DESC")
    fun getAllHistoryFlow(): Flow<List<AlertHistory>>

    @Query("SELECT * FROM alert_history WHERE regionId = :regionId")
    fun getHistoryForRegionFlow(regionId: String): Flow<List<AlertHistory>>

    @Query("SELECT * FROM alert_history WHERE regionId = :regionId")
    suspend fun getHistoryForRegion(regionId: String): List<AlertHistory>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(history: AlertHistory)

    @Query("DELETE FROM alert_history")
    suspend fun clearHistory()
}

@Database(entities = [RegionSetting::class, AlertHistory::class], version = 1, exportSchema = false)
abstract class VartaDatabase : RoomDatabase() {
    abstract fun regionSettingDao(): RegionSettingDao
    abstract fun alertHistoryDao(): AlertHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: VartaDatabase? = null

        fun getDatabase(context: Context): VartaDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    VartaDatabase::class.java,
                    "varta_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
