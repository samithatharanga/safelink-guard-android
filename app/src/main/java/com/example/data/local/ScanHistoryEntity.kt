package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "scan_history")
data class ScanHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val timestamp: Long,
    val inputText: String,
    val messageSnippet: String,
    val extractedUrlsJoined: String,
    val riskScore: Int,
    val verdict: String,
    val flagCount: Int,
    val sourceType: String
)
