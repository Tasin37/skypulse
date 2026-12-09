package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.example.data.model.SavedLocation
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "saved_locations")
data class SavedLocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val region: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    val timezone: String,
    val isSelected: Boolean = false,
    val isCurrentLocation: Boolean = false,
    val lastTempC: Double? = null,
    val lastWeatherCode: Int? = null,
    val lastIsDay: Boolean = true,
    val sortOrder: Int = 0
)

fun SavedLocationEntity.toDomain(): SavedLocation = SavedLocation(
    id = id,
    name = name,
    region = region,
    country = country,
    latitude = latitude,
    longitude = longitude,
    timezone = timezone,
    isSelected = isSelected,
    isCurrentLocation = isCurrentLocation,
    lastTempC = lastTempC,
    lastWeatherCode = lastWeatherCode,
    lastIsDay = lastIsDay,
    sortOrder = sortOrder
)

@Entity(tableName = "cached_weather")
data class CachedWeatherEntity(
    @PrimaryKey val locationKey: String,
    val forecastJson: String,
    val updatedAtMillis: Long
)

@Dao
interface WeatherDao {
    @Query("SELECT * FROM saved_locations ORDER BY isCurrentLocation DESC, sortOrder ASC, id ASC")
    fun observeSavedLocations(): Flow<List<SavedLocationEntity>>

    @Query("SELECT * FROM saved_locations ORDER BY isCurrentLocation DESC, sortOrder ASC, id ASC")
    suspend fun getSavedLocationsOnce(): List<SavedLocationEntity>

    @Query("SELECT * FROM saved_locations WHERE isSelected = 1 LIMIT 1")
    fun observeSelectedLocation(): Flow<SavedLocationEntity?>

    @Query("SELECT * FROM saved_locations WHERE isSelected = 1 LIMIT 1")
    suspend fun getSelectedLocationOnce(): SavedLocationEntity?

    @Query("SELECT * FROM saved_locations WHERE isCurrentLocation = 1 LIMIT 1")
    suspend fun getCurrentLocationEntry(): SavedLocationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocation(entity: SavedLocationEntity): Long

    @Query("UPDATE saved_locations SET isSelected = 0")
    suspend fun clearSelectedFlags()

    @Query("UPDATE saved_locations SET isSelected = 1 WHERE id = :id")
    suspend fun markLocationSelected(id: Long)

    @Transaction
    suspend fun selectLocation(id: Long) {
        clearSelectedFlags()
        markLocationSelected(id)
    }

    @Query("UPDATE saved_locations SET lastTempC = :tempC, lastWeatherCode = :code, lastIsDay = :isDay WHERE id = :id")
    suspend fun updateLocationSnapshot(id: Long, tempC: Double, code: Int, isDay: Boolean)

    @Query("DELETE FROM saved_locations WHERE id = :id")
    suspend fun deleteLocationById(id: Long)

    @Query("SELECT * FROM cached_weather WHERE locationKey = :locationKey LIMIT 1")
    suspend fun getCachedWeather(locationKey: String): CachedWeatherEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedWeather(entity: CachedWeatherEntity)
}

@Database(
    entities = [SavedLocationEntity::class, CachedWeatherEntity::class],
    version = 1,
    exportSchema = false
)
abstract class WeatherDatabase : RoomDatabase() {
    abstract fun weatherDao(): WeatherDao

    companion object {
        @Volatile
        private var instance: WeatherDatabase? = null

        fun getInstance(context: Context): WeatherDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    WeatherDatabase::class.java,
                    "skypulse_weather.db"
                ).build().also { instance = it }
            }
        }
    }
}
