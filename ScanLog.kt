package com.example.minorproject.data

import androidx.room.*

@Entity(tableName = "scan_logs")
data class ScanLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageHash: String,
    val scamProbability: Float,
    val threatLevel: String,
    val inferenceTimeMs: Long,
    val sourceApp: String = "",
    val textPreview: String = "",
    val mlProbability: Float = 0f,
    val urlRisk: Float = 0f,
    val otpRisk: Float = 0f,
    val behavioralRisk: Float = 0f,
    val timestamp: Long = System.currentTimeMillis()
)

@Dao
interface ScanLogDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(log: ScanLogEntity)
    @Query("SELECT COUNT(*) FROM scan_logs")
    suspend fun totalScanned(): Int
    @Query("SELECT COUNT(*) FROM scan_logs WHERE threatLevel = 'DANGER'")
    suspend fun totalHighRisk(): Int
    @Query("SELECT COUNT(*) FROM scan_logs WHERE threatLevel = 'WARNING'")
    suspend fun totalWarning(): Int
    @Query("SELECT * FROM scan_logs ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentScans(limit: Int = 50): List<ScanLogEntity>
    @Query("SELECT * FROM scan_logs WHERE threatLevel IN ('WARNING','DANGER') ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getThreatsOnly(limit: Int = 50): List<ScanLogEntity>
    @Query("DELETE FROM scan_logs")
    suspend fun clearAll()
}

@Database(entities = [ScanLogEntity::class], version = 3, exportSchema = false)
abstract class SentinelDatabase : RoomDatabase() {
    abstract fun scanLogDao(): ScanLogDao
    companion object {
        @Volatile private var INSTANCE: SentinelDatabase? = null
        fun getInstance(context: android.content.Context): SentinelDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext, SentinelDatabase::class.java, "sentinel_db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
    }
}
