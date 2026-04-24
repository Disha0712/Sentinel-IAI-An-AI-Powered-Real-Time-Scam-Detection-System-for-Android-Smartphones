package com.example.minorproject.data

import androidx.room.*

@Entity(tableName = "scan_logs")
data class ScanLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageHash: String,        // SHA-256 of raw text — never store raw text
    val scamProbability: Float,
    val threatLevel: String,        // "SAFE" | "WARNING" | "DANGER"
    val inferenceTimeMs: Long,
    val sourceApp: String = "",     // e.g. "com.whatsapp" — links result to source
    val textPreview: String = "",   // first ~80 chars for report display (no sensitive data)
    val timestamp: Long = System.currentTimeMillis()
)

data class ScanStats(
    val totalScanned: Int,
    val totalHighRisk: Int
)

@Dao
interface ScanLogDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(log: ScanLogEntity)

    @Query("SELECT COUNT(*) FROM scan_logs")
    suspend fun totalScanned(): Int

    @Query("SELECT COUNT(*) FROM scan_logs WHERE threatLevel = 'DANGER'")
    suspend fun totalHighRisk(): Int

    @Query("SELECT EXISTS(SELECT 1 FROM scan_logs WHERE messageHash = :hash LIMIT 1)")
    suspend fun existsByHash(hash: String): Boolean

    @Query("SELECT * FROM scan_logs ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentScans(limit: Int = 50): List<ScanLogEntity>

    @Query("SELECT * FROM scan_logs WHERE sourceApp = :app ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getBySourceApp(app: String, limit: Int = 50): List<ScanLogEntity>

    @Query("SELECT * FROM scan_logs WHERE threatLevel IN ('WARNING', 'DANGER') ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getThreatsOnly(limit: Int = 50): List<ScanLogEntity>
}

@Database(entities = [ScanLogEntity::class], version = 2, exportSchema = false)
abstract class SentinelDatabase : RoomDatabase() {
    abstract fun scanLogDao(): ScanLogDao

    companion object {
        @Volatile private var INSTANCE: SentinelDatabase? = null

        fun getInstance(context: android.content.Context): SentinelDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SentinelDatabase::class.java,
                    "sentinel_db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
    }
}

