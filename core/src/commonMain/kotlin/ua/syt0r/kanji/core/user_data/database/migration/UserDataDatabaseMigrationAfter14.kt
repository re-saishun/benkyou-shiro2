package ua.syt0r.kanji.core.user_data.database.migration

import app.cash.sqldelight.db.SqlDriver
import ua.syt0r.kanji.core.user_data.database.UserDataDatabaseContract

object UserDataDatabaseMigrationAfter14 : UserDataDatabaseContract.Migration {

    override val version: Long = 14

    override suspend fun execute(driver: SqlDriver) {
        driver.execute(
            identifier = null,
            sql = """
                CREATE TABLE IF NOT EXISTS grammar_test_cache (
                    deck_id INTEGER PRIMARY KEY NOT NULL,
                    questions_json TEXT NOT NULL,
                    generated_at INTEGER NOT NULL,
                    generated_by TEXT NOT NULL DEFAULT 'system',
                    FOREIGN KEY(deck_id) REFERENCES grammar_deck(id) ON UPDATE NO ACTION ON DELETE CASCADE
                );
            """.trimIndent(),
            parameters = 0
        )
    }

}
