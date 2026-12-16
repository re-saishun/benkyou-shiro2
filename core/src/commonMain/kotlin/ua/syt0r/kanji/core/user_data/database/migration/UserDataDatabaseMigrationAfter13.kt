package ua.syt0r.kanji.core.user_data.database.migration

import app.cash.sqldelight.db.SqlDriver
import ua.syt0r.kanji.core.user_data.database.UserDataDatabaseContract

object UserDataDatabaseMigrationAfter13 : UserDataDatabaseContract.Migration {

    override val version: Long = 13

    override suspend fun execute(driver: SqlDriver) {
        driver.execute(
            identifier = null,
            sql = """
                CREATE TABLE IF NOT EXISTS live_test_history (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    room_id TEXT NOT NULL UNIQUE,
                    room_code TEXT NOT NULL,
                    room_name TEXT NOT NULL DEFAULT '',
                    category TEXT NOT NULL,
                    sub_mode TEXT NOT NULL,
                    points INTEGER NOT NULL,
                    rank INTEGER NOT NULL,
                    total_participants INTEGER NOT NULL,
                    app_version TEXT NOT NULL,
                    recorded_at INTEGER NOT NULL
                );
            """.trimIndent(),
            parameters = 0
        )
    }

}
