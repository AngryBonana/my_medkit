package com.example.medtracker

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.medtracker.data.GUEST_OWNER
import com.example.medtracker.data.MedicineRepository
import com.example.medtracker.data.RemoteMedicine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class MedicineRepositoryTest {
    private lateinit var context: Context
    private lateinit var repository: MedicineRepository
    private val owner = "test#1"
    private val otherOwner = "test#2"

    @Before
    fun open() {
        context = InstrumentationRegistry.getInstrumentation().context
        context.deleteDatabase("medkit_local.db")
        repository = MedicineRepository(context)
    }

    @After
    fun close() {
        repository.close()
        context.deleteDatabase("medkit_local.db")
    }

    @Test
    fun guestDataPersistsAndIsAdoptedByOneAccount() {
        addGuestMedicine()
        val original = repository.list(GUEST_OWNER).single()
        reopen()
        assertEquals(original, repository.list(GUEST_OWNER).single())

        repository.adoptGuestMedicines(owner)
        repository.adoptGuestMedicines(owner)
        assertTrue(repository.list(GUEST_OWNER).isEmpty())
        assertTrue(repository.list(otherOwner).isEmpty())
        assertEquals(original, repository.list(owner).single())
    }

    @Test
    fun newerDeleteSurvivesRestartAndLostResponseToCreate() {
        addGuestMedicine()
        repository.adoptGuestMedicines(owner)
        val create = requireNotNull(repository.nextMutation(owner))
        repository.delete(owner, create.id)
        reopen()

        val retry = requireNotNull(repository.nextMutation(owner))
        assertEquals(create.pendingMutation, retry.pendingMutation)
        repository.acknowledge(owner, retry, RemoteMedicine(
            retry.id, retry.name, retry.manufactureDate, retry.expiryDate,
            null, false, 1, requireNotNull(retry.pendingMutation),
        ))

        val deletion = requireNotNull(repository.nextMutation(owner))
        assertTrue(deletion.deleted)
        assertEquals(1L, deletion.revision)
        assertNotEquals(create.pendingMutation, deletion.pendingMutation)
        assertTrue(repository.list(owner).isEmpty())
    }

    private fun addGuestMedicine() {
        repository.add(GUEST_OWNER, "Тест", null, LocalDate.of(2025, 1, 1), LocalDate.of(2026, 1, 1))
    }

    private fun reopen() {
        repository.close()
        repository = MedicineRepository(context)
    }
}
