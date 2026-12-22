package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomMigrationTest {

    @Test
    fun migrate3To8_preservesAudioRecordsCreatesAllTablesAndDropsDeadNamingPresets() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v3_to_v8_${System.currentTimeMillis()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        try {
            // 1. Seed a real SQLite DB at schema version 3 with audio_records + legacy naming_presets
            val config = SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `audio_records` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `title` TEXT NOT NULL,
                                `artist` TEXT NOT NULL,
                                `album` TEXT NOT NULL,
                                `genre` TEXT NOT NULL,
                                `year` TEXT NOT NULL,
                                `albumArtUri` TEXT,
                                `originalFileName` TEXT NOT NULL,
                                `outputFileName` TEXT NOT NULL,
                                `filePath` TEXT NOT NULL,
                                `uriString` TEXT NOT NULL,
                                `format` TEXT NOT NULL,
                                `bitrateKbps` INTEGER NOT NULL,
                                `sampleRateHz` INTEGER NOT NULL,
                                `channels` INTEGER NOT NULL,
                                `durationMs` INTEGER NOT NULL,
                                `fileSizeBytes` INTEGER NOT NULL,
                                `favorite` INTEGER NOT NULL,
                                `timestamp` INTEGER NOT NULL,
                                `waveformPoints` TEXT NOT NULL,
                                `transcriptText` TEXT NOT NULL,
                                `lyricsText` TEXT NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `naming_presets` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `name` TEXT NOT NULL,
                                `template` TEXT NOT NULL,
                                `isDefault` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO `audio_records` (
                                id, title, artist, album, genre, year, albumArtUri,
                                originalFileName, outputFileName, filePath, uriString, format,
                                bitrateKbps, sampleRateHz, channels, durationMs, fileSizeBytes,
                                favorite, timestamp, waveformPoints, transcriptText, lyricsText
                            ) VALUES (
                                1, 'Legacy Cut', 'Artist A', 'Album A', 'Voice', '2025', NULL,
                                'clip.mp4', 'Legacy_Cut.m4a', '/tmp/Legacy_Cut.m4a', 'file:///tmp/Legacy_Cut.m4a', 'm4a',
                                192, 44100, 2, 45000, 512000,
                                1, 1700000000000, '0.1,0.5,0.2', '', ''
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "INSERT INTO `naming_presets` (id, name, template, isDefault) VALUES (1, 'Default', '{title}', 1)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()

            FrameworkSQLiteOpenHelperFactory().create(config).use { helper ->
                helper.writableDatabase.query("SELECT COUNT(*) FROM audio_records").use { c ->
                    assertTrue(c.moveToFirst())
                    assertEquals(1, c.getInt(0))
                }
            }

            // 2. Open with Room at version 9 running MIGRATION_3_4 .. MIGRATION_8_9
            val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
                .allowMainThreadQueries()
                .addMigrations(
                    AppDatabase.MIGRATION_3_4,
                    AppDatabase.MIGRATION_4_5,
                    AppDatabase.MIGRATION_5_6,
                    AppDatabase.MIGRATION_6_7,
                    AppDatabase.MIGRATION_7_8,
                    AppDatabase.MIGRATION_8_9
                )
                .build()

            try {
                // Triggers Room's schema integrity validation against v8 entities
                val records = migratedDb.audioRecordDao().getAllRecordsSnapshot()
                assertEquals(1, records.size)
                val migrated = records.first()
                assertEquals("Legacy Cut", migrated.title)
                assertEquals("", migrated.collectionName)
                assertEquals("", migrated.smartTags)
                assertEquals("", migrated.aiSummary)
                assertEquals(1_700_000_000_000L, migrated.updatedAtMs)
                assertEquals(1.0f, migrated.playbackSpeed, 0.001f)
                assertEquals(1.0f, migrated.playbackPitch, 0.001f)
                assertEquals(null, migrated.loopStartMs)
                assertEquals(null, migrated.loopEndMs)
                assertTrue(migrated.favorite)

                // Verify naming_presets was dropped and error_logs + playlists exist
                val sqliteDb = migratedDb.openHelper.writableDatabase
                val tableNames = mutableSetOf<String>()
                sqliteDb.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
                    while (cursor.moveToNext()) {
                        tableNames.add(cursor.getString(0))
                    }
                }
                assertFalse(tableNames.contains("naming_presets"))
                assertTrue(tableNames.contains("audio_records"))
                assertTrue(tableNames.contains("audio_bookmarks"))
                assertTrue(tableNames.contains("playlists"))
                assertTrue(tableNames.contains("playlist_items"))
                assertTrue(tableNames.contains("error_logs"))

                assertEquals(0, migratedDb.errorLogDao().getAllSnapshot().size)
            } finally {
                migratedDb.close()
            }
        } finally {
            context.deleteDatabase(dbName)
            File(dbFile.absolutePath + "-wal").delete()
            File(dbFile.absolutePath + "-shm").delete()
        }
    }
}
