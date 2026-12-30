package com.smartos.launcher

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.smartos.launcher.dashboard.Dashboard
import com.smartos.launcher.workspace.Space
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class DashboardTest {
    @get:Rule val compose = createComposeRule()

    @Test fun layoutMigrationKeepsModesIndependent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val old = context.getSharedPreferences("dashboard", Context.MODE_PRIVATE)
        val mobile = context.getSharedPreferences("dashboard_mobile", Context.MODE_PRIVATE)
        val workstation = context.getSharedPreferences("dashboard_workstation", Context.MODE_PRIVATE)
        old.edit().clear().putString("order", "Clock|Battery").putString("note", "shared note").commit()
        mobile.edit().clear().commit(); workstation.edit().clear().commit()
        val m = com.smartos.launcher.dashboard.dashboardLayoutPreferences(context, false)
        val w = com.smartos.launcher.dashboard.dashboardLayoutPreferences(context, true)
        assertEquals("Clock|Battery", m.getString("order", null))
        assertEquals("Clock|Battery", w.getString("order", null))
        m.edit().putString("order", "Battery|Clock").commit()
        assertEquals("Clock|Battery", w.getString("order", null))
        assertEquals("shared note", old.getString("note", null))
        old.edit().clear().commit(); mobile.edit().clear().commit(); workstation.edit().clear().commit()
    }
    @Test fun favoriteAndDuplicateNamedSpacesUseTheirActualTargets() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("dashboard", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("dashboard_mobile", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("dashboard_workstation", Context.MODE_PRIVATE).edit().clear().commit()
        val launched = AtomicReference("")
        val selected = AtomicLong(-1)
        compose.setContent {
            MaterialTheme {
                Dashboard("50%", "memory", "storage", false, listOf(AppEntry("Favorite Example", "example.app", "Main")),
                    listOf(Space(id = 11, name = "Same Name"), Space(id = 12, name = "Same Name")),
                    { app -> launched.set(app.packageName); true }, { id -> selected.set(id) }, {})
            }
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Favorite Example"))
        compose.onNodeWithText("Favorite Example").performClick()
        assertEquals("example.app", launched.get())
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Same Name"))
        compose.onAllNodesWithText("Same Name")[1].performScrollTo().performClick()
        assertEquals(12L, selected.get())
    }
}
