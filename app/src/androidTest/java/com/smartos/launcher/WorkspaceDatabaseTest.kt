package com.smartos.launcher

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.smartos.launcher.workspace.Space
import com.smartos.launcher.workspace.SpaceLink
import com.smartos.launcher.workspace.WorkspaceStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkspaceDatabaseTest {
    @Test fun upgradePreservesVersionOneWorkspaceAndLinks() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "workspace-migration-test.db"
        context.deleteDatabase(name)
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { old ->
            old.execSQL("CREATE TABLE IF NOT EXISTS spaces (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, notes TEXT NOT NULL, position INTEGER NOT NULL)")
            old.execSQL("CREATE TABLE IF NOT EXISTS space_links (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, spaceId INTEGER NOT NULL, label TEXT NOT NULL, target TEXT NOT NULL, FOREIGN KEY(spaceId) REFERENCES spaces(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
            old.execSQL("CREATE INDEX IF NOT EXISTS index_space_links_spaceId ON space_links (spaceId)")
            old.execSQL("INSERT INTO spaces (id,name,notes,position) VALUES (1,'Existing','keep me',0)")
            old.execSQL("INSERT INTO space_links (id,spaceId,label,target) VALUES (1,1,'First','help'),(2,1,'Second','battery')")
            old.version = 1
        }
        val database = Room.databaseBuilder(context, WorkspaceStore::class.java, name).addMigrations(WorkspaceStore.migration1to2).build()
        try {
            assertEquals("keep me", database.spaces().observe().first().single().notes)
            assertEquals(listOf("First", "Second"), database.spaces().links(1).first().map { it.label })
        } finally { database.close(); context.deleteDatabase(name) }
    }
    @Test fun linksCanBeReorderedWithoutChangingOtherSpaces() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), WorkspaceStore::class.java).build()
        try {
            val dao = database.spaces()
            val firstId = dao.insert(Space(name = "First"))
            val secondId = dao.insert(Space(name = "Second"))
            dao.insertLink(SpaceLink(spaceId = firstId, label = "Zulu", target = "help"))
            dao.insertLink(SpaceLink(spaceId = firstId, label = "Alpha", target = "battery"))
            dao.insertLink(SpaceLink(spaceId = secondId, label = "Other", target = "help"))
            val initial = dao.links(firstId).first()
            assertEquals(listOf("Zulu", "Alpha"), initial.map { it.label })
            dao.swapLinks(initial[0], initial[1])
            assertEquals(listOf("Alpha", "Zulu"), dao.links(firstId).first().map { it.label })
            assertEquals(listOf("Other"), dao.links(secondId).first().map { it.label })
        } finally { database.close() }
    }
    @Test fun workspaceOrderCanBeSwapped() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), WorkspaceStore::class.java).build()
        try {
            val dao = database.spaces()
            dao.insert(Space(name = "First", position = 0))
            dao.insert(Space(name = "Second", position = 0))
            val before = dao.observe().first()
            dao.swapSpaces(before[0], before[1])
            assertEquals(listOf("Second", "First"), dao.observe().first().map { it.name })
        } finally { database.close() }
    }
    @Test fun workspaceAndLinksPersistAndCascadeOnDelete() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), WorkspaceStore::class.java).build()
        try {
            val dao = database.spaces()
            val id = dao.insert(Space(name = "RAMBOUSE", notes = "test note"))
            dao.insertLink(SpaceLink(spaceId = id, label = "site", target = "https://example.com"))
            val space = dao.observe().first().single()
            assertEquals("RAMBOUSE", space.name)
            assertEquals("test note", space.notes)
            assertEquals("site", dao.links(id).first().single().label)
            dao.delete(space)
            assertTrue(dao.observe().first().isEmpty())
            assertTrue(dao.links(id).first().isEmpty())
        } finally { database.close() }
    }
}
