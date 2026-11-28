package dev.realitech.downloader.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

object Status {
    const val QUEUED = 0
    const val RUNNING = 1
    const val DONE = 2
    const val FAILED = 3
    const val CANCELED = 4
}

@Entity(tableName = "downloads")
data class DownloadItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val platform: String,
    val thumbnail: String?,
    val quality: String,
    /** Download every item of a multi-item post instead of only the first. */
    val batch: Boolean,
    val isPrivate: Boolean,
    val status: Int,
    /** content:// uri (gallery) or absolute file path (private folder / Android 9 and older). */
    val location: String? = null,
    val mime: String? = null,
    val sizeBytes: Long = 0,
    /** "ErrorKind|detail" */
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val isActive: Boolean get() = status == Status.QUEUED || status == Status.RUNNING
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY id DESC")
    fun observeAll(): Flow<List<DownloadItem>>

    @Query("SELECT * FROM downloads WHERE status = 0 ORDER BY id LIMIT 1")
    suspend fun nextQueued(): DownloadItem?

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun get(id: Long): DownloadItem?

    @Insert
    suspend fun insert(item: DownloadItem): Long

    @Update
    suspend fun update(item: DownloadItem)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun delete(id: Long)

    /** Rows left RUNNING by a killed process can never finish. */
    @Query("UPDATE downloads SET status = 3, error = 'INTERRUPTED|' WHERE status = 1")
    suspend fun failStale()

    @Query("UPDATE downloads SET status = 4 WHERE id = :id AND status = 0")
    suspend fun cancelIfQueued(id: Long): Int

    /** Atomically takes a queued row; 0 means it was cancelled or taken in the meantime. */
    @Query("UPDATE downloads SET status = 1, error = NULL WHERE id = :id AND status = 0")
    suspend fun claim(id: Long): Int
}

@Database(entities = [DownloadItem::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun downloads(): DownloadDao

    companion object {
        fun create(context: Context): AppDb =
            Room.databaseBuilder(context, AppDb::class.java, "savekit.db").build()
    }
}
