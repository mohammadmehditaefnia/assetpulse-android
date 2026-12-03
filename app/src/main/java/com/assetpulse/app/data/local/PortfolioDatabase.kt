package com.assetpulse.app.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "holdings")
data class HoldingEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val assetType: String,
    val quantity: Double,
    val note: String = "",
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_prices")
data class CachedPriceEntity(
    @PrimaryKey
    val assetKey: String,
    val price: Double,
    val sourceIndex: Int,
    val sourceName: String,
    val updatedAtMs: Long
)

@Dao
interface HoldingDao {
    @Query("SELECT * FROM holdings ORDER BY updatedAtMs DESC")
    fun observeAllHoldings(): Flow<List<HoldingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHolding(holding: HoldingEntity): Long

    @Delete
    suspend fun deleteHolding(holding: HoldingEntity)

    @Query("DELETE FROM holdings WHERE id = :id")
    suspend fun deleteHoldingById(id: Long)
}

@Dao
interface CachedPriceDao {
    @Query("SELECT * FROM cached_prices")
    fun observeCachedPrices(): Flow<List<CachedPriceEntity>>

    @Query("SELECT * FROM cached_prices")
    suspend fun getCachedPricesOnce(): List<CachedPriceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPrices(prices: List<CachedPriceEntity>)
}

@Database(
    entities = [HoldingEntity::class, CachedPriceEntity::class],
    version = 1,
    exportSchema = false
)
abstract class PortfolioDatabase : RoomDatabase() {
    abstract fun holdingDao(): HoldingDao
    abstract fun cachedPriceDao(): CachedPriceDao

    companion object {
        @Volatile
        private var INSTANCE: PortfolioDatabase? = null

        fun getInstance(context: Context): PortfolioDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    PortfolioDatabase::class.java,
                    "assetpulse_private_vault.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
