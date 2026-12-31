package org.clc.justgoup.cache

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver

class AndroidDatabaseDriverFactory(private val context: Context) : DatabaseDriverFactory {
    override fun createDriver(): SqlDriver {
        return AndroidSqliteDriver(
            schema = JustGoUpDatabase.Schema,
            context = context,
            name = "justgoup.db",
            callback = object : AndroidSqliteDriver.Callback(JustGoUpDatabase.Schema) {
                // SQLite ignores foreign keys, including ON DELETE CASCADE, unless enabled per connection.
                override fun onOpen(db: SupportSQLiteDatabase) {
                    super.onOpen(db)
                    db.setForeignKeyConstraintsEnabled(true)
                }
            }
        )
    }
}
