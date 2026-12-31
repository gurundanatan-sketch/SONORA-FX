package id.natarastudio.sonorafx.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "favorites")
data class Favorite(@PrimaryKey val soundId: String, val createdAt: Long = System.currentTimeMillis())

@Entity(tableName = "collections")
data class SoundCollection(
    @PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String,
    /** ID suara dipisah koma, sesuai urutan. */
    val soundIds: String = "", val position: Int = 0, val updatedAt: Long = System.currentTimeMillis(),
) {
    val ids: List<String> get() = soundIds.split(",").filter { it.isNotEmpty() }
}

@Entity(tableName = "history")
data class History(@PrimaryKey(autoGenerate = true) val id: Long = 0, val soundId: String, val type: String, val licenseVersion: String = "", val at: Long = System.currentTimeMillis())

@Entity(tableName = "downloads")
data class Download(
    @PrimaryKey val soundId: String, val status: String, val progress: Int = 0, val path: String = "",
    val bytes: Long = 0, val licenseId: String = "", val licenseVersion: String = "", val error: String = "",
    val at: Long = System.currentTimeMillis(),
)

@Entity(tableName = "board")
data class Pad(@PrimaryKey(autoGenerate = true) val id: Long = 0, val board: String, val soundId: String, val position: Int, val volume: Float = 1f, val delayMs: Int = 0)

@Dao
interface LibraryDao {
    @Query("SELECT * FROM favorites ORDER BY createdAt DESC") fun favorites(): Flow<List<Favorite>>
    @Query("SELECT * FROM favorites") suspend fun favoritesNow(): List<Favorite>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addFavorite(f: Favorite)
    @Query("DELETE FROM favorites WHERE soundId = :id") suspend fun removeFavorite(id: String)

    @Query("SELECT * FROM collections ORDER BY position, id") fun collections(): Flow<List<SoundCollection>>
    @Query("SELECT * FROM collections ORDER BY position, id") suspend fun collectionsNow(): List<SoundCollection>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveCollection(c: SoundCollection)
    @Delete suspend fun deleteCollection(c: SoundCollection)

    @Query("SELECT * FROM history ORDER BY at DESC LIMIT 200") fun history(): Flow<List<History>>
    @Insert suspend fun addHistory(h: History)
    @Query("DELETE FROM history") suspend fun clearHistory()

    @Query("SELECT * FROM downloads ORDER BY at DESC") fun downloads(): Flow<List<Download>>
    @Query("SELECT * FROM downloads WHERE soundId = :id") suspend fun download(id: String): Download?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun saveDownload(d: Download)
    @Query("DELETE FROM downloads WHERE soundId = :id") suspend fun deleteDownload(id: String)

    @Query("SELECT * FROM board ORDER BY position, id") fun pads(): Flow<List<Pad>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun savePad(p: Pad)
    @Delete suspend fun deletePad(p: Pad)

    @Query("DELETE FROM favorites") suspend fun clearFavorites()
    @Query("DELETE FROM collections") suspend fun clearCollections()
}

@Database(entities = [Favorite::class, SoundCollection::class, History::class, Download::class, Pad::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): LibraryDao

    companion object {
        @Volatile private var instance: AppDb? = null
        fun get(context: Context): AppDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDb::class.java, "sonora.db").build().also { instance = it }
        }
    }
}
