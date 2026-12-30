package com.smartos.launcher.workspace

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "spaces")
data class Space(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val notes: String = "", val position: Int = 0)

@Entity(tableName = "space_links", foreignKeys = [ForeignKey(entity = Space::class, parentColumns = ["id"], childColumns = ["spaceId"], onDelete = ForeignKey.CASCADE)], indices = [Index("spaceId")])
data class SpaceLink(@PrimaryKey(autoGenerate = true) val id: Long = 0, val spaceId: Long, val label: String, val target: String, @ColumnInfo(defaultValue = "0") val position: Int = 0)

@Dao interface SpaceDao {
    @Query("SELECT * FROM spaces ORDER BY position, name COLLATE NOCASE") fun observe(): Flow<List<Space>>
    @Query("SELECT * FROM space_links WHERE spaceId = :id ORDER BY position, label COLLATE NOCASE") fun links(id: Long): Flow<List<SpaceLink>>
    @Insert suspend fun insert(space: Space): Long
    @Update suspend fun update(space: Space)
    @Query("SELECT * FROM spaces ORDER BY position, name COLLATE NOCASE") suspend fun orderedSpaces(): List<Space>
    @Query("UPDATE spaces SET position = :position WHERE id = :id") suspend fun setSpacePosition(id: Long, position: Int)
    @Transaction suspend fun swapSpaces(first: Space, second: Space) {
        val ordered = orderedSpaces().toMutableList()
        val firstIndex = ordered.indexOfFirst { it.id == first.id }
        val secondIndex = ordered.indexOfFirst { it.id == second.id }
        require(firstIndex >= 0 && secondIndex >= 0) { "A workspace is no longer available." }
        java.util.Collections.swap(ordered, firstIndex, secondIndex)
        ordered.forEachIndexed { index, space -> setSpacePosition(space.id, index) }
    }
    @Delete suspend fun delete(space: Space)
    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM space_links WHERE spaceId = :id") suspend fun nextLinkPosition(id: Long): Int
    @Insert suspend fun insertLinkRaw(link: SpaceLink)
    @Transaction suspend fun insertLink(link: SpaceLink) { insertLinkRaw(link.copy(position = nextLinkPosition(link.spaceId))) }
    @Update suspend fun updateLink(link: SpaceLink)
    @Transaction suspend fun swapLinks(first: SpaceLink, second: SpaceLink) {
        updateLink(first.copy(position = second.position))
        updateLink(second.copy(position = first.position))
    }
    @Delete suspend fun deleteLink(link: SpaceLink)
}
@Database(entities = [Space::class, SpaceLink::class], version = 2, exportSchema = false)
abstract class WorkspaceStore : RoomDatabase() {
    abstract fun spaces(): SpaceDao
    companion object {
        val migration1to2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE space_links ADD COLUMN position INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE space_links SET position = (SELECT COUNT(*) FROM space_links AS previous WHERE previous.spaceId = space_links.spaceId AND previous.id < space_links.id)")
            }
        }
        @Volatile private var instance: WorkspaceStore? = null
        fun get(context: Context): WorkspaceStore = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, WorkspaceStore::class.java, "smart-spaces.db").addMigrations(migration1to2).build().also { instance = it }
        }
    }
}
