/*
 * Amri (أَمْرِي) - Local SQLite Custom Commands Database (100% Offline)
 * Copyright © 2026 يزن نزار فايز أبو سنيمة (Yazan Nizar Fayez Abo Snima)
 * All rights reserved. جميع الحقوق محفوظة.
 */
package com.amri.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import kotlin.math.abs

data class CustomCommand(
    val trigger: String,
    val action: String
)

private class CommandsDbHelper(ctx: Context) :
    SQLiteOpenHelper(ctx.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_NAME (
                $COL_NORM TEXT PRIMARY KEY,
                $COL_TRIGGER TEXT NOT NULL,
                $COL_ACTION TEXT NOT NULL,
                $COL_UPDATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    companion object {
        const val DB_NAME = "amri_commands.db"
        const val DB_VERSION = 1
        const val TABLE_NAME = "custom_commands"
        const val COL_NORM = "trigger_norm"
        const val COL_TRIGGER = "trigger_text"
        const val COL_ACTION = "action_text"
        const val COL_UPDATED_AT = "updated_at"
    }
}

object CustomCommandsStore {
    private const val LEGACY_PREFS_NAME = "amri_custom_commands"
    private const val LEGACY_KEY_LIST = "commands_json"
    private const val MAX_COMMANDS = 100

    @Volatile
    private var dbHelper: CommandsDbHelper? = null

    @Volatile
    private var migrated = false

    private fun helper(ctx: Context): CommandsDbHelper {
        val existing = dbHelper
        if (existing != null) return existing
        return synchronized(this) {
            dbHelper ?: CommandsDbHelper(ctx.applicationContext).also { dbHelper = it }
        }
    }

    /** ترحيل تلقائي آمن لأي أوامر محفوظة سابقاً في SharedPreferences إلى قاعدة بيانات SQLite */
    private fun ensureMigrated(ctx: Context) {
        if (migrated) return
        synchronized(this) {
            if (migrated) return
            migrated = true
            try {
                val sp = ctx.applicationContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
                val raw = sp.getString(LEGACY_KEY_LIST, null) ?: return
                val arr = JSONArray(raw)
                val db = helper(ctx).writableDatabase
                db.beginTransaction()
                try {
                    val now = System.currentTimeMillis()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val trigger = obj.optString("trigger", "").trim()
                        val action = obj.optString("action", "").trim()
                        if (trigger.isEmpty() || action.isEmpty()) continue
                        val values = ContentValues().apply {
                            put(CommandsDbHelper.COL_NORM, normalize(trigger))
                            put(CommandsDbHelper.COL_TRIGGER, trigger)
                            put(CommandsDbHelper.COL_ACTION, action)
                            put(CommandsDbHelper.COL_UPDATED_AT, now - i)
                        }
                        db.insertWithOnConflict(
                            CommandsDbHelper.TABLE_NAME,
                            null,
                            values,
                            SQLiteDatabase.CONFLICT_IGNORE
                        )
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                sp.edit().remove(LEGACY_KEY_LIST).apply()
            } catch (_: Exception) {
                // تجاهل أي خطأ في الترحيل القديم للحفاظ على استقرار التطبيق
            }
        }
    }

    fun normalize(s: String): String {
        return s
            .replace(Regex("[\\u064B-\\u0652\\u0640]"), "")
            .replace(Regex("[\u0623\u0625\u0622]"), "\u0627")
            .replace('\u0629', '\u0647')
            .replace('\u0649', '\u064A')
            .replace(Regex("[.,!?؟،؛:\"'()\\[\\]]"), " ")
            .replace(Regex("\\s+"), " ")
            .lowercase()
            .trim()
    }

    fun getAll(ctx: Context): List<CustomCommand> {
        ensureMigrated(ctx)
        return try {
            val db = helper(ctx).readableDatabase
            buildList {
                db.query(
                    CommandsDbHelper.TABLE_NAME,
                    arrayOf(CommandsDbHelper.COL_TRIGGER, CommandsDbHelper.COL_ACTION),
                    null,
                    null,
                    null,
                    null,
                    "${CommandsDbHelper.COL_UPDATED_AT} DESC",
                    MAX_COMMANDS.toString()
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val trigger = cursor.getString(0)?.trim().orEmpty()
                        val action = cursor.getString(1)?.trim().orEmpty()
                        if (trigger.isNotEmpty() && action.isNotEmpty()) {
                            add(CustomCommand(trigger, action))
                        }
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(ctx: Context, trigger: String, action: String): Boolean {
        val cleanTrigger = trigger.trim()
        val cleanAction = action.trim()
        if (cleanTrigger.isEmpty() || cleanAction.isEmpty()) return false
        if (SecurityGuard.isBlockedCommand(cleanTrigger) || SecurityGuard.isBlockedCommand(cleanAction)) {
            return false
        }
        ensureMigrated(ctx)
        return try {
            val db = helper(ctx).writableDatabase
            val values = ContentValues().apply {
                put(CommandsDbHelper.COL_NORM, normalize(cleanTrigger))
                put(CommandsDbHelper.COL_TRIGGER, cleanTrigger)
                put(CommandsDbHelper.COL_ACTION, cleanAction)
                put(CommandsDbHelper.COL_UPDATED_AT, System.currentTimeMillis())
            }
            val rowId = db.insertWithOnConflict(
                CommandsDbHelper.TABLE_NAME,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
            // الحفاظ على قاعدة بيانات خفيفة جداً ومناسبة لهاتف Redmi 9A
            db.execSQL(
                """
                DELETE FROM ${CommandsDbHelper.TABLE_NAME}
                WHERE ${CommandsDbHelper.COL_NORM} NOT IN (
                    SELECT ${CommandsDbHelper.COL_NORM}
                    FROM ${CommandsDbHelper.TABLE_NAME}
                    ORDER BY ${CommandsDbHelper.COL_UPDATED_AT} DESC
                    LIMIT $MAX_COMMANDS
                )
                """.trimIndent()
            )
            rowId != -1L
        } catch (_: Exception) {
            false
        }
    }

    fun remove(ctx: Context, trigger: String): Boolean {
        val normTrigger = normalize(trigger)
        if (normTrigger.isEmpty()) return false
        ensureMigrated(ctx)
        return try {
            val db = helper(ctx).writableDatabase
            val exact = db.delete(
                CommandsDbHelper.TABLE_NAME,
                "${CommandsDbHelper.COL_NORM} = ?",
                arrayOf(normTrigger)
            )
            if (exact > 0) return true
            val partial = db.delete(
                CommandsDbHelper.TABLE_NAME,
                "${CommandsDbHelper.COL_NORM} LIKE ?",
                arrayOf("%$normTrigger%")
            )
            partial > 0
        } catch (_: Exception) {
            false
        }
    }

    fun findMatch(ctx: Context, said: String): CustomCommand? {
        val normSaid = normalize(said)
        if (normSaid.isEmpty()) return null
        val all = getAll(ctx)
        // 1) مطابقة تامة أولاً
        all.firstOrNull { normalize(it.trigger) == normSaid }?.let { return it }
        // 2) مطابقة تقريبية خفيفة (Fuzzy) لتجاوز الأخطاء البسيطة في النطق
        var best: CustomCommand? = null
        var bestScore = 0.0
        for (cmd in all) {
            val normTrigger = normalize(cmd.trigger)
            if (normTrigger.length < 3) continue
            val score = similarity(normSaid, normTrigger)
            if (score >= 0.78 && score > bestScore) {
                bestScore = score
                best = cmd
            }
        }
        return best
    }

    /** نسبة تشابه سريعة وخفيفة بين نصين (Levenshtein مُطبّع) */
    fun similarity(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val maxLen = maxOf(a.length, b.length)
        if (abs(a.length - b.length) > maxLen * 0.42) return 0.0
        val dist = levenshtein(a, b)
        return 1.0 - (dist.toDouble() / maxLen.toDouble())
    }

    private fun levenshtein(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..n) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    curr[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }
}
