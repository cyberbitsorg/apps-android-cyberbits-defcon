package com.cyberbits.defcon.data

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Upgrades real v1/v2 databases (app/schemas) through the hand-written migrations. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var helper: MigrationTestHelper

    @Before fun setUp() {
        context.deleteDatabase(DB_NAME)
        context.getDatabasePath(DB_NAME).parentFile?.mkdirs()
        helper = MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(),
            context.getDatabasePath(DB_NAME),
            AndroidSQLiteDriver(),
            DefconDatabase::class,
            { Room.databaseBuilder(context, DefconDatabase::class.java, DB_NAME).build() },
        )
    }

    @After fun tearDown() {
        context.deleteDatabase(DB_NAME)
    }

    @Test fun v1UpgradesToCurrentKeepingData() {
        val v1 = helper.createDatabase(1)
        try {
            v1.execute(INSERT_ARTICLE)
            v1.execute(
                "INSERT INTO defcon_history (id, score, level, computedAt, weightedMax, volumeBonus, triggerRaw, triggerArticleTitle) " +
                    "VALUES ('h1', 42.0, 3, 1, 40.0, 2.0, NULL, 'Driver')"
            )
        } finally {
            v1.close()
        }

        val current = helper.runMigrationsAndValidate(3, DefconDatabase.MIGRATIONS.toList())
        try {
            assertEquals("[]", text(current, "SELECT tags FROM articles WHERE id = 'a1'"))
            assertEquals("Driver", text(current, "SELECT triggerArticleTitle FROM defcon_history WHERE id = 'h1'"))
            assertNull(text(current, "SELECT triggerArticlePublishedAt FROM defcon_history WHERE id = 'h1'"))
        } finally {
            current.close()
        }
    }

    @Test fun v2UpgradesToCurrentKeepingData() {
        val v2 = helper.createDatabase(2)
        try {
            v2.execute(INSERT_ARTICLE)
            v2.execute(
                "INSERT INTO defcon_history (id, score, level, computedAt, weightedMax, volumeBonus, triggerRaw, triggerArticleTitle, triggerArticlePublishedAt) " +
                    "VALUES ('h1', 42.0, 3, 1, 40.0, 2.0, NULL, 'Driver', 99)"
            )
        } finally {
            v2.close()
        }

        val current = helper.runMigrationsAndValidate(3, listOf(DefconDatabase.MIGRATION_2_3))
        try {
            assertEquals("[]", text(current, "SELECT tags FROM articles WHERE id = 'a1'"))
            assertEquals("99", text(current, "SELECT triggerArticlePublishedAt FROM defcon_history WHERE id = 'h1'"))
        } finally {
            current.close()
        }
    }

    /** Runs a statement that returns no rows. */
    private fun SQLiteConnection.execute(sql: String) {
        val stmt = prepare(sql)
        try {
            stmt.step()
        } finally {
            stmt.close()
        }
    }

    /** First column of the first row, as text. */
    private fun text(db: SQLiteConnection, sql: String): String? {
        val stmt = db.prepare(sql)
        try {
            check(stmt.step()) { "no row for: $sql" }
            return if (stmt.isNull(0)) null else stmt.getText(0)
        } finally {
            stmt.close()
        }
    }

    private companion object {
        const val DB_NAME = "migration-test.db"

        // Columns as they existed in v1 and v2 (no tags yet); isRead = 1 with readAt set.
        const val INSERT_ARTICLE =
            "INSERT INTO articles (id, guid, title, summary, url, source, publishedAt, defconScore, categories, isRead, readAt, fingerprint, triggerRaw) " +
                "VALUES ('a1', 'g1', 'Title', 'Summary', 'https://example.com/a', 'HACKREAD', 1, 42.0, '[]', 1, 7, 'fp', NULL)"
    }
}
