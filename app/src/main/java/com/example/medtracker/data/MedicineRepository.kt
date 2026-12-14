package com.example.medtracker.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.util.AtomicFile
import androidx.core.database.sqlite.transaction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.UUID

internal const val GUEST_OWNER = ""

internal data class StoredMedicine(
    val id: String,
    val name: String,
    val manufactureDate: String,
    val expiryDate: String,
    val photoUri: String?,
    val deleted: Boolean = false,
    val revision: Long = 0,
    val pendingMutation: String? = null,
) {
    fun toMedicine() = Medicine(
        id, name, photoUri?.let(Uri::parse), LocalDate.parse(manufactureDate), LocalDate.parse(expiryDate),
    )
}

internal class MedicineRepository(private val context: Context) :
    SQLiteOpenHelper(context, "medkit_local.db", null, 1) {

    private val version = MutableStateFlow(0L)
    val changes = version.asStateFlow()

    override fun onCreate(db: SQLiteDatabase) {
        for (table in listOf("medicines", "in_flight")) {
            db.execSQL("""
            CREATE TABLE $table (
                owner TEXT NOT NULL, id TEXT NOT NULL, name TEXT NOT NULL,
                manufacture_date TEXT NOT NULL, expiry_date TEXT NOT NULL, photo_uri TEXT,
                deleted INTEGER NOT NULL, revision INTEGER NOT NULL, pending_mutation TEXT,
                PRIMARY KEY (owner, id)
            )
            """.trimIndent())
        }
        db.execSQL("CREATE TABLE sync_state (owner TEXT PRIMARY KEY, cursor INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Unsupported local migration from $oldVersion to $newVersion")
    }

    @Synchronized
    fun list(owner: String): List<Medicine> = select(owner, "deleted = 0").map { it.toMedicine() }

    // Keep the exact outgoing snapshot across restarts, including when a newer edit is already queued.
    @Synchronized
    fun nextMutation(owner: String): StoredMedicine? {
        val db = writableDatabase
        val inFlight = db.query(
            "in_flight", null, "owner = ?", arrayOf(owner), null, null, null, "1",
        ).use { if (it.moveToFirst()) it.medicine() else null }
        if (inFlight != null) return inFlight
        val next = db.query(
            "medicines", null, "owner = ? AND pending_mutation IS NOT NULL", arrayOf(owner),
            null, null, "rowid", "1",
        ).use { if (it.moveToFirst()) it.medicine() else null } ?: return null
        db.execSQL(
            "INSERT INTO in_flight SELECT * FROM medicines WHERE owner = ? AND id = ?",
            arrayOf(owner, next.id),
        )
        return next
    }

    @Synchronized
    fun add(owner: String, name: String, photo: Uri?, made: LocalDate, expiry: LocalDate) {
        val item = StoredMedicine(
            id = newId(), name = name.trim(), manufactureDate = made.toString(), expiryDate = expiry.toString(),
            photoUri = photo?.toString(), pendingMutation = newId(),
        )
        store(writableDatabase, owner, item)
        invalidate()
    }

    @Synchronized
    fun setPhoto(owner: String, id: String, photo: Uri?): Medicine? {
        val current = find(owner, id)?.takeUnless { it.deleted } ?: return null
        val updated = current.copy(photoUri = photo?.toString(), pendingMutation = newId())
        store(writableDatabase, owner, updated)
        invalidate()
        return updated.toMedicine()
    }

    @Synchronized
    fun delete(owner: String, id: String) {
        val current = find(owner, id)?.takeUnless { it.deleted } ?: return
        val db = writableDatabase
        if (owner == GUEST_OWNER) {
            db.delete("medicines", "owner = ? AND id = ?", arrayOf(owner, id))
        } else {
            store(db, owner, current.copy(
                name = "", manufactureDate = "", expiryDate = "", photoUri = null,
                deleted = true, pendingMutation = newId(),
            ))
        }
        invalidate()
    }

    @Synchronized
    fun adoptGuestMedicines(owner: String) {
        val count = writableDatabase.update(
            "medicines", ContentValues().apply { put("owner", owner) }, "owner = ?", arrayOf(GUEST_OWNER),
        )
        if (count > 0) invalidate()
    }

    @Synchronized
    fun cursor(owner: String): Long = readableDatabase.rawQuery(
        "SELECT cursor FROM sync_state WHERE owner = ?", arrayOf(owner),
    ).use { if (it.moveToFirst()) it.getLong(0) else 0L }

    @Synchronized
    fun acknowledge(owner: String, sent: StoredMedicine, remote: RemoteMedicine) {
        writableDatabase.transaction {
            val current = find(owner, sent.id)
            if (current != null && (current.revision <= remote.revision || remote.revision == 0L)) {
                val updated = when {
                    current.pendingMutation != sent.pendingMutation -> current.copy(revision = remote.revision)
                    remote.mutationId == sent.pendingMutation -> current.copy(
                        revision = remote.revision,
                        pendingMutation = null,
                    )
                    else -> materialize(remote)
                }
                store(this, owner, updated)
            }
            delete("in_flight", "owner = ? AND id = ?", arrayOf(owner, sent.id))
        }
        invalidate()
    }

    @Synchronized
    fun applyPage(owner: String, items: List<RemoteMedicine>) {
        if (items.isEmpty()) return
        writableDatabase.transaction {
            val before = cursor(owner)
            for (remote in items) {
                if (remote.revision <= before) continue
                val local = find(owner, remote.id)
                if (local?.pendingMutation == null && (local == null || local.revision < remote.revision)) {
                    store(this, owner, materialize(remote))
                }
            }
            val values = ContentValues().apply {
                put("owner", owner)
                put("cursor", maxOf(before, items.last().revision))
            }
            replaceOrThrow("sync_state", null, values)
        }
        invalidate()
    }

    fun readPhoto(item: StoredMedicine): ByteArray? {
        if (item.deleted) return null
        val uri = item.photoUri?.let(Uri::parse) ?: return null
        val path = uri.path ?: return null
        // Every photo written by the current camera/crop or download flow is a private file.
        val file = File(path)
        return if (file.isFile) file.readBytes() else null
    }

    private fun materialize(remote: RemoteMedicine): StoredMedicine {
        val photoUri = remote.photo?.let { bytes ->
            val directory = File(context.filesDir, "images").apply { mkdirs() }
            val file = File(directory, "sync_${newId()}.jpg")
            val atomic = AtomicFile(file)
            val stream = atomic.startWrite()
            try {
                stream.write(bytes)
                atomic.finishWrite(stream)
            } catch (error: IOException) {
                atomic.failWrite(stream)
                throw error
            }
            Uri.fromFile(file).toString()
        }
        return StoredMedicine(
            remote.id, remote.name, remote.manufactureDate, remote.expiryDate, photoUri,
            remote.deleted, remote.revision,
        )
    }

    private fun select(owner: String, where: String): List<StoredMedicine> = readableDatabase.query(
        "medicines", null, "owner = ? AND $where", arrayOf(owner), null, null, null,
    ).use { rows -> buildList { while (rows.moveToNext()) add(rows.medicine()) } }

    private fun find(owner: String, id: String): StoredMedicine? = readableDatabase.query(
        "medicines", null, "owner = ? AND id = ?", arrayOf(owner, id), null, null, null,
    ).use { if (it.moveToFirst()) it.medicine() else null }

    private fun Cursor.medicine(): StoredMedicine = StoredMedicine(
        id = getString(getColumnIndexOrThrow("id")),
        name = getString(getColumnIndexOrThrow("name")),
        manufactureDate = getString(getColumnIndexOrThrow("manufacture_date")),
        expiryDate = getString(getColumnIndexOrThrow("expiry_date")),
        photoUri = getString(getColumnIndexOrThrow("photo_uri")),
        deleted = getInt(getColumnIndexOrThrow("deleted")) != 0,
        revision = getLong(getColumnIndexOrThrow("revision")),
        pendingMutation = getString(getColumnIndexOrThrow("pending_mutation")),
    )

    private fun store(db: SQLiteDatabase, owner: String, item: StoredMedicine) {
        val values = ContentValues().apply {
            put("owner", owner)
            put("id", item.id)
            put("name", item.name)
            put("manufacture_date", item.manufactureDate)
            put("expiry_date", item.expiryDate)
            put("photo_uri", item.photoUri)
            put("deleted", if (item.deleted) 1 else 0)
            put("revision", item.revision)
            put("pending_mutation", item.pendingMutation)
        }
        db.replaceOrThrow("medicines", null, values)
    }

    private fun newId() = UUID.randomUUID().toString()

    private fun invalidate() {
        version.value += 1
    }
}
