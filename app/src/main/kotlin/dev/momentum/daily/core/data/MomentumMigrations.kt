package dev.momentum.daily.core.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Schema migration registry (§14).
 * Never ships destructive migration fallback for real user data.
 * Version 1 is the initial exported schema (`app/schemas/dev.momentum.daily.core.data.MomentumDatabase/1.json`).
 */
object MomentumMigrations {
    val ALL: Array<Migration> = emptyArray()
}
