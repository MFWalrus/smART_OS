package com.smartos.launcher.workspace

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "spaces")
data class Space(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val notes: String = "", val position: Int = 0)

@Entity(tableName = "space_links", foreignKeys = [ForeignKey(entity = Space::class, parentColumns = ["id"], childColumns = ["spaceId"], onDelete = ForeignKey.CASCADE)], indices = [Index("spaceId")])
data class SpaceLink(@PrimaryKey(autoGenerate = true) val id: Long = 0, val spaceId: Long, val label: String, val target: String)

@Dao interface SpaceDao {
    @Query("SELECT * FROM spaces ORDER BY position, name COLLATE NOCASE") fun observe(): Flow<List<Space>>
    @Query("SELECT * FROM space_links WHERE spaceId = :id ORDER BY label COLLATE NOCASE") fun links(id: Long): Flow<List<SpaceLink>>
    @Insert suspend fun insert(space: Space): Long
    @Update suspend fun update(space: Space)
    @Delete suspend fun delete(space: Space)
    @Insert suspend fun insertLink(link: SpaceLink)
    @Delete suspend fun deleteLink(link: SpaceLink)
}
@Database(entities = [Space::class, SpaceLink::class], version = 1, exportSchema = false)
abstract class WorkspaceStore : RoomDatabase() {
    abstract fun spaces(): SpaceDao
    companion object {
        @Volatile private var instance: WorkspaceStore? = null
        fun get(context: Context): WorkspaceStore = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, WorkspaceStore::class.java, "smart-spaces.db").build().also { instance = it }
        }
    }
}
