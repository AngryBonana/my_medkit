package com.example.medtracker.data

import android.content.Context
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.medtracker.MedkitApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

internal class MedkitServices(private val context: MedkitApplication) {
    val api = BackendClient()
    val sessions = SessionStore(context)
    val medicines = MedicineRepository(context)
    val syncLock = Mutex()

    @Synchronized
    fun startAccount(session: AccountSession) {
        val previous = sessions.session.value
        sessions.save(session)
        try {
            medicines.adoptGuestMedicines(session.owner)
        } catch (error: SQLiteException) {
            sessions.save(previous)
            throw error
        }
        scheduleSync()
    }

    @Synchronized
    fun logout() {
        sessions.save(null)
        try {
            val work = WorkManager.getInstance(context)
            work.cancelUniqueWork(IMMEDIATE_SYNC)
            work.cancelUniqueWork(PERIODIC_SYNC)
        } catch (_: IllegalStateException) {
            Log.w("MedicineSync", "Could not cancel scheduled work")
        }
    }

    @Synchronized
    fun resume() {
        val account = sessions.session.value ?: return
        try {
            medicines.adoptGuestMedicines(account.owner)
        } catch (_: SQLiteException) {
            Log.w("MedicineSync", "Could not finish importing guest data")
        }
        scheduleSync()
    }

    @Synchronized
    fun <T> edit(owner: String, edit: MedicineRepository.() -> T): T {
        val current = sessions.session.value
        check((current?.owner ?: GUEST_OWNER) == owner) { "The active account changed" }
        val result = medicines.edit()
        if (current?.token != null) scheduleSync()
        return result
    }

    private fun scheduleSync() {
        if (sessions.session.value?.token == null) return
        try {
            val work = WorkManager.getInstance(context)
            work.enqueueUniqueWork(
                IMMEDIATE_SYNC,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                OneTimeWorkRequestBuilder<MedicineSyncWorker>().setConstraints(network).build(),
            )
            work.enqueueUniquePeriodicWork(
                PERIODIC_SYNC,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<MedicineSyncWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(network).build(),
            )
        } catch (_: IllegalStateException) {
            Log.w("MedicineSync", "Could not schedule sync")
        }
    }

    companion object {
        private const val IMMEDIATE_SYNC = "medkit-sync-now"
        private const val PERIODIC_SYNC = "medkit-sync-periodic"
        private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun get(context: Context): MedkitServices = (context.applicationContext as MedkitApplication).services
    }
}

class MedicineSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val services = MedkitServices.get(applicationContext)
        services.syncLock.withLock {
            val account = services.sessions.session.value ?: return@withLock Result.success()
            val token = account.token ?: return@withLock Result.success()
            try {
                val local = services.medicines
                var uploads = 0
                while (uploads < 50) {
                    if (!stillActive(services, account)) return@withLock Result.success()
                    val next = local.nextMutation(account.owner) ?: break
                    val remote = services.api.put(token, next, local.readPhoto(next))
                    if (!stillActive(services, account)) return@withLock Result.success()
                    local.acknowledge(account.owner, next, remote)
                    uploads++
                }

                var more = true
                var pages = 0
                while (more && pages < 20) {
                    if (!stillActive(services, account)) return@withLock Result.success()
                    val page = services.api.changes(token, local.cursor(account.owner))
                    if (!stillActive(services, account)) return@withLock Result.success()
                    local.applyPage(account.owner, page.items)
                    more = page.hasMore
                    pages++
                }
                if (more || uploads == 50) Result.retry() else Result.success()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: BackendStatus) {
                if (error.status == 401) {
                    services.sessions.expire(account)
                    Result.success()
                } else {
                    Result.retry()
                }
            } catch (_: Exception) {
                Result.retry()
            }
        }
    }

    private suspend fun stillActive(services: MedkitServices, account: AccountSession): Boolean {
        currentCoroutineContext().ensureActive()
        return services.sessions.session.value == account
    }
}
