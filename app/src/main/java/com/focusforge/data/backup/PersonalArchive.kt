package com.focusforge.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.focusforge.data.db.FocusForgeDatabase
import com.focusforge.data.prefs.FocusForgePreferences
import com.focusforge.domain.model.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PersonalArchive @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val database: FocusForgeDatabase,
    private val preferences: FocusForgePreferences
) {
    private val lock = Mutex()
    private val prefs get() = context.getSharedPreferences("quick-study", 0)
    private val tables = listOf("block_rules", "blocked_sites", "focus_plans", "streaks", "streak_check_ins",
        "usage_logs", "journal_entries", "focus_sessions", "behavior_events", "daily_step_logs", "daily_progress_logs")

    private fun read(uri: Uri): ByteArray {
        val out = ByteArrayOutputStream()
        requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            val buffer = ByteArray(16384)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(out.size() + count <= ArchiveCipher.MAX + 64)
                out.write(buffer, 0, count)
            }
        }
        return out.toByteArray()
    }

    private fun snapshot(db: SupportSQLiteDatabase): JSONObject {
        val root = JSONObject().put("format", 1).put("schema", db.version)
        for (table in tables) {
            val rows = JSONArray()
            db.query("SELECT * FROM $table").use { cur ->
                val names = cur.columnNames
                while (cur.moveToNext()) {
                    val row = JSONObject()
                    names.forEachIndexed { i, name ->
                        if (!cur.isNull(i)) row.put(name, cur.getString(i))
                    }
                    rows.put(row)
                }
            }
            root.put(table, rows)
        }
        return root
    }

    private fun assertEmpty(db: SupportSQLiteDatabase) {
        for (table in tables) {
            val condition = when (table) {
                "daily_progress_logs" -> " WHERE totalXpEarnedToday != 0 OR offlineQuestNote != '' OR focusMinutes != 0 OR steps != 0 OR screenMinutes != 0 OR resistedCount != 0 OR unlockedCount != 0"
                else -> ""
            }
            db.query("SELECT 1 FROM $table$condition LIMIT 1").use {
                if (it.moveToFirst()) throw Occupied()
            }
        }
        if (prefs.contains("studyStart") || prefs.contains("weekStart") || prefs.contains("choiceStart") ||
            prefs.getInt("medalDays", 0) > 0) throw Occupied()
    }

    private fun checkRow(table: String, row: JSONObject) {
        if (row.has("date")) LocalDate.parse(row.getString("date"))
        listOf("scheduleStart", "scheduleEnd", "startTime", "endTime").forEach {
            if (row.has(it)) LocalTime.parse(row.getString(it))
        }
        when (table) {
            "block_rules" -> BlockType.valueOf(row.getString("blockType"))
            "focus_sessions" -> {
                FocusType.valueOf(row.getString("type"))
                SessionStatus.valueOf(row.getString("status"))
            }
            "journal_entries" -> JournalMood.valueOf(row.getString("mood"))
            "daily_progress_logs" -> require(row.getInt("totalXpEarnedToday") >= 0)
        }
    }

    private fun populate(db: SupportSQLiteDatabase, root: JSONObject) {
        require(root.getInt("format") == 1 && root.getInt("schema") == db.version)
        assertEmpty(db)
        for (table in tables) {
            // Identifiers only come from the live schema. File values are always bound parameters.
            val names = db.query("SELECT * FROM $table LIMIT 0").use { it.columnNames }
            val cols = names.joinToString { "`$it`" }
            val placeholders = names.joinToString { "?" }
            val rows = root.getJSONArray(table)
            val verb = if (table == "daily_progress_logs") "INSERT OR REPLACE" else "INSERT"
            db.compileStatement("$verb INTO $table ($cols) VALUES ($placeholders)").use { stmt ->
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)
                    checkRow(table, row)
                    stmt.clearBindings()
                    names.forEachIndexed { col, name ->
                        if (row.isNull(name)) stmt.bindNull(col + 1)
                        else stmt.bindString(col + 1, row.getString(name))
                    }
                    stmt.executeInsert()
                }
            }
        }
    }

    private fun applyQuick(values: Map<String, Any?>) {
        val editor = prefs.edit().clear()
        values.forEach { (k, v) ->
            when (k) {
                "lastRecap" -> editor.putLong(k, (v as Number).toLong())
                "duration", "goal", "weekDays", "weekMinutes", "choiceHour", "medalDays" ->
                    editor.putInt(k, (v as Number).toInt())
                "showRank", "extraHold", "choiceBrief", "openProtection" -> editor.putBoolean(k, v as Boolean)
                "choiceStart", "studyStart", "weekStart" -> editor.putString(k, LocalDate.parse(v as String).toString())
                else -> if (v is String) editor.putString(k, v)
            }
        }
        check(editor.commit())
    }

    private fun JSONObject.values(): Map<String, Any> = keys().asSequence().associateWith { get(it) }
    private class Occupied : Exception()

    private suspend fun restore(payload: JSONObject) {
        val previous = preferences.portableSettings()
        val old = prefs.all.toMap()
        var changing = false
        try {
            database.withTransaction {
                populate(database.openHelper.writableDatabase, payload)
                database.dailyProgressLogDao().reconcile(null)
                changing = true
                preferences.restoreSettings(payload.getJSONObject("settings").values())
                applyQuick(payload.getJSONObject("personal").values())
            }
        } catch (failure: Throwable) {
            if (changing) withContext(NonCancellable) {
                preferences.restoreSettings(previous)
                applyQuick(old)
            }
            throw failure
        }
    }

    suspend fun transfer(uri: Uri, pass: CharArray, importing: Boolean): String = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                val state = preferences.getSnapshot()
                if (state.activeTimerSessionId != 0L || state.strictLockUntilEpochMs > System.currentTimeMillis())
                    return@withLock "Finish the active session or timed lock first."
                if (importing) {
                    val plain = ArchiveCipher.open(read(uri), pass)
                    val root = try { JSONObject(plain.toString(Charsets.UTF_8)) } finally { plain.fill(0) }
                    restore(root)
                    "Personal data restored. Reopen FocusForge and check permissions."
                } else {
                    val root = database.withTransaction { snapshot(database.openHelper.readableDatabase) }
                    root.put("settings", JSONObject(preferences.portableSettings()))
                    root.put("personal", JSONObject(prefs.all.filterKeys { it != "openProtection" }))
                    val plain = root.toString().toByteArray()
                    if (plain.size > ArchiveCipher.MAX) return@withLock "This archive exceeds the 24 MB limit."
                    val encrypted = try { ArchiveCipher.seal(plain, pass) } finally { plain.fill(0) }
                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(encrypted) }
                    check(read(uri).contentEquals(encrypted))
                    "Backup saved and verified."
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Occupied) { "Restore stopped. This installation already has personal data. Use an empty installation to keep both histories safe." }
            catch (_: Exception) {
                if (importing) "Could not restore. Check the passphrase, file and backup version."
                else "Backup could not be verified. Choose a different file location and retry."
            } finally { pass.fill(' ') }
        }
    }
}
