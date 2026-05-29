package com.example.data.database

import android.content.Context
import androidx.room.*
import com.example.data.ExportJob
import com.example.data.ExportPreset
import kotlinx.coroutines.flow.Flow

@Dao
interface EncoderDao {
    // Presets
    @Query("SELECT * FROM presets ORDER BY isBuiltIn DESC, name ASC")
    fun getAllPresets(): Flow<List<ExportPreset>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPreset(preset: ExportPreset)

    @Delete
    suspend fun deletePreset(preset: ExportPreset)

    @Query("SELECT * FROM presets WHERE id = :id LIMIT 1")
    suspend fun getPresetById(id: String): ExportPreset?

    // Jobs
    @Query("SELECT * FROM export_jobs ORDER BY startTimeMs DESC")
    fun getAllJobs(): Flow<List<ExportJob>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJob(job: ExportJob)

    @Update
    suspend fun updateJob(job: ExportJob)

    @Query("SELECT * FROM export_jobs WHERE id = :id LIMIT 1")
    suspend fun getJobById(id: String): ExportJob?

    @Query("DELETE FROM export_jobs")
    suspend fun clearAllJobs()

    @Query("DELETE FROM export_jobs WHERE id = :id")
    suspend fun deleteJobById(id: String)
}

@Database(entities = [ExportPreset::class, ExportJob::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): EncoderDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "proencode_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
