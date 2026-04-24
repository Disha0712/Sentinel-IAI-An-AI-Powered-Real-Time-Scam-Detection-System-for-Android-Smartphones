package com.example.minorproject.security

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * COMMUNITY THREAT DATABASE
 * Anonymous, crowd-sourced threat intelligence.
 *
 * When 3+ users report same threat → auto-flagged as verified.
 */
@Database(entities = [CommunityThreat::class], version = 1, exportSchema = false)
abstract class CommunityThreatDatabase : RoomDatabase() {
    abstract fun dao(): CommunityThreatDao

    companion object {
        @Volatile
        private var INSTANCE: CommunityThreatDatabase? = null

        fun getDatabase(context: Context): CommunityThreatDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    CommunityThreatDatabase::class.java,
                    "community_threats_db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }

        /** Add threat report to community database */
        suspend fun addThreat(
            contentHash: String,
            threatType: String,
            confidence: Float
        ) = withContext(Dispatchers.IO) {
            try {
                val dao = INSTANCE?.dao() ?: return@withContext

                val existing = dao.getThreat(contentHash)

                if (existing != null) {
                    dao.updateThreat(
                        existing.copy(
                            reportCount = existing.reportCount + 1,
                            lastReported = System.currentTimeMillis()
                        )
                    )
                } else {
                    dao.insert(
                        CommunityThreat(
                            hash = contentHash,
                            type = threatType,
                            firstReported = System.currentTimeMillis(),
                            lastReported = System.currentTimeMillis(),
                            confidence = confidence,
                            reportCount = 1
                        )
                    )
                }
            } catch (e: Exception) {
                android.util.Log.e("CommunityDB", "Error adding threat: ${e.message}")
            }
        }

        /** Check if threat is in community database */
        suspend fun checkThreat(contentHash: String): CommunityThreat? {
            return withContext(Dispatchers.IO) {
                try {
                    INSTANCE?.dao()?.getThreat(contentHash)
                } catch (e: Exception) {
                    android.util.Log.e("CommunityDB", "Error checking threat: ${e.message}")
                    null
                }
            }
        }

        /** Get total community threat count */
        suspend fun getThreatCount(): Int {
            return withContext(Dispatchers.IO) {
                try {
                    INSTANCE?.dao()?.getThreatCount() ?: 0
                } catch (e: Exception) {
                    0
                }
            }
        }
    }
}

@Entity(tableName = "community_threats")
data class CommunityThreat(
    @PrimaryKey val hash: String,
    val type: String,
    val firstReported: Long,
    val lastReported: Long,
    val confidence: Float,
    val reportCount: Int
)

@Dao
interface CommunityThreatDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(threat: CommunityThreat)

    @Update
    suspend fun updateThreat(threat: CommunityThreat)

    @Query("SELECT * FROM community_threats WHERE hash = :hash LIMIT 1")
    suspend fun getThreat(hash: String): CommunityThreat?

    @Query("SELECT COUNT(*) FROM community_threats")
    suspend fun getThreatCount(): Int

    @Query("SELECT * FROM community_threats WHERE reportCount >= 3 ORDER BY lastReported DESC")
    suspend fun getVerifiedThreats(): List<CommunityThreat>
}
