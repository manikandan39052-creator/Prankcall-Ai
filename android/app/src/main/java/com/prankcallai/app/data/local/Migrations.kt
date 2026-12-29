package com.prankcallai.app.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DatabaseMigrations {
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE calls ADD COLUMN remoteCallId TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE calls ADD COLUMN mode TEXT NOT NULL DEFAULT 'DEV_MODE'")
            db.execSQL("ALTER TABLE calls ADD COLUMN recipientNumber TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE calls ADD COLUMN callerId TEXT NOT NULL DEFAULT 'DEV-LOCAL-AI'")
            db.execSQL("ALTER TABLE calls ADD COLUMN scenario TEXT NOT NULL DEFAULT 'Friendly Comedy Surprise'")
            db.execSQL("ALTER TABLE calls ADD COLUMN consentToTranscribe INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE calls ADD COLUMN estimatedCostInr REAL")
        }
    }
}
