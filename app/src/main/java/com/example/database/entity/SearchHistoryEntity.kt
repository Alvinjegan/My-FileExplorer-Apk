package com.example.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.database.DatabaseContract

@Entity(
  tableName = DatabaseContract.Tables.SEARCH_HISTORY,
  indices = [Index(value = ["query"], unique = true)],
)
data class SearchHistoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val query: String,
  val filterCategory: String? = null,
  val searchedAtEpochMs: Long,
)
