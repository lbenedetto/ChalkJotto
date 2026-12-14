package com.benedetto.chalkjotto.database.content

import androidx.room.Entity
import androidx.room.PrimaryKey

/** The `PRAGMA user_version` of the `assets/content.db` last copied in. A single row, [id] 0. */
@Entity(tableName = "content_version")
data class ContentVersion(
    @PrimaryKey val id: Int = 0,
    val version: Long
)
