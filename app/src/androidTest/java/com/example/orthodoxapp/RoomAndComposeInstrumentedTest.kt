package com.example.orthodoxapp

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.orthodoxapp.data.local.AppDatabase
import com.example.orthodoxapp.data.model.SyncQueue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomAndComposeInstrumentedTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun syncQueue_persistsAndRetrievesPendingItems() = runBlocking {
        val item = SyncQueue(entityType = "EXPENSE", entityId = 77L, action = "CREATE")
        val rowId = db.syncDao().addToQueue(item)
        assertTrue(rowId > 0)

        val next = db.syncDao().getNextInQueue()
        assertNotNull(next)
        assertEquals("EXPENSE", next?.entityType)
        assertEquals(77L, next?.entityId)
    }

    @Test
    fun compose_rendersTransactionStatusText() {
        composeRule.setContent {
            Text("SUBMITTED")
        }
        composeRule.onNodeWithText("SUBMITTED").assertIsDisplayed()
    }
}
