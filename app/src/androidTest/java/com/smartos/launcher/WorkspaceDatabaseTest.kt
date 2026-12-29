package com.smartos.launcher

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
