package com.example.appic.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.appic.database.dao.FieldDao
import com.example.appic.database.dao.MachineDao
import com.example.appic.database.models.Field
import com.example.appic.database.models.Machine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FieldDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var fieldDao: FieldDao
    private lateinit var machineDao: MachineDao
    private var machineId: Int = 0

    private fun field(
        title: String,
        groupId: Int = 0,
        order: Int = 0,
        isRead: Boolean = false
    ) = Field(0, machineId, title, "текст", 1000L, 1000L, order, groupId, isRead, "{}")

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fieldDao = db.fieldDao()!!
        machineDao = db.machineDao()!!
        machineId = machineDao.insert(Machine(0, "Станок А", 0, 0)).toInt()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun insertedFieldCanBeRead() {
        val id = fieldDao.insert(field("Ремонт")).toInt()
        val loaded = fieldDao.getById(id)
        assertEquals("Ремонт", loaded!!.title)
    }

    @Test
    fun ungroupedQueryReturnsOnlyGroupZero() {
        fieldDao.insert(field("Без группы", groupId = 0))
        fieldDao.insert(field("В группе", groupId = 5))

        val ungrouped = fieldDao.getByMachineId(machineId)!!

        assertEquals(1, ungrouped.size)
        assertEquals("Без группы", ungrouped[0]!!.title)
    }

    @Test
    fun groupQueryReturnsOnlyThatGroup() {
        fieldDao.insert(field("A", groupId = 5))
        fieldDao.insert(field("B", groupId = 5))
        fieldDao.insert(field("C", groupId = 7))

        assertEquals(2, fieldDao.getByGroupId(5)!!.size)
        assertEquals(1, fieldDao.getByGroupId(7)!!.size)
    }

    @Test
    fun markAsReadSetsFlag() {
        val id = fieldDao.insert(field("Новая", isRead = false)).toInt()
        fieldDao.markAsRead(id)
        assertTrue(fieldDao.getById(id)!!.isRead)
    }

    @Test
    fun maxOrderForUngroupedIgnoresGroups() {
        fieldDao.insert(field("A", groupId = 0, order = 3))
        fieldDao.insert(field("B", groupId = 9, order = 50))
        assertEquals(3, fieldDao.getMaxOrderForUngrouped(machineId))
    }

    @Test
    fun reorderUngroupedNormalizesOrder() {
        fieldDao.insert(field("A", order = 10))
        fieldDao.insert(field("B", order = 20))
        fieldDao.insert(field("C", order = 30))

        fieldDao.reorderUngrouped(machineId)

        val orders = fieldDao.getByMachineId(machineId)!!.map { it!!.order }
        assertEquals(listOf(0, 1, 2), orders)
    }

    @Test
    fun moveToGroupChangesGroupAndOrder() {
        val id = fieldDao.insert(field("Запись", groupId = 0)).toInt()
        fieldDao.moveToGroup(id, 5, 0, 2000L)

        val moved = fieldDao.getById(id)!!
        assertEquals(5, moved.groupId)
        assertEquals(2000L, moved.updatedAt)
        assertTrue(fieldDao.getByMachineId(machineId)!!.isEmpty())
    }

    @Test
    fun deleteByMachineIdRemovesEverything() {
        fieldDao.insert(field("A", groupId = 0))
        fieldDao.insert(field("B", groupId = 5))

        fieldDao.deleteByMachineId(machineId)

        assertTrue(fieldDao.getByMachineId(machineId)!!.isEmpty())
        assertTrue(fieldDao.getByGroupId(5)!!.isEmpty())
    }
}