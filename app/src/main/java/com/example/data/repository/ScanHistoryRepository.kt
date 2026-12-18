package com.example.data.repository

import com.example.data.local.ScanHistoryDao
import com.example.data.local.ScanHistoryEntity
import com.example.domain.RiskAnalysisResult
import com.example.domain.RiskVerdict
import com.example.domain.ScanRecord
import com.example.domain.ScanSourceType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ScanHistoryRepository(private val dao: ScanHistoryDao) {

    val scanHistoryFlow: Flow<List<ScanRecord>> = dao.observeAll().map { entities ->
        entities.map { it.toDomain() }
    }

    suspend fun saveResult(result: RiskAnalysisResult): Long {
        val cleanedSnippet = result.inputText
            .replace(Regex("\\s+"), " ")
            .trim()
            .let { if (it.length > 140) it.take(137) + "..." else it }

        val entity = ScanHistoryEntity(
            timestamp = result.analyzedAtMillis,
            inputText = result.inputText,
            messageSnippet = cleanedSnippet,
            extractedUrlsJoined = result.extractedUrls.joinToString("\n"),
            riskScore = result.score,
            verdict = result.verdict.name,
            flagCount = result.flags.size,
            sourceType = result.sourceType.name
        )
        return dao.insert(entity)
    }

    suspend fun deleteScan(id: Long) {
        dao.deleteById(id)
    }

    suspend fun clearAllScans() {
        dao.clearAll()
    }

    private fun ScanHistoryEntity.toDomain(): ScanRecord {
        val parsedVerdict = runCatching { RiskVerdict.valueOf(verdict) }
            .getOrDefault(RiskVerdict.SAFE)
        val parsedSource = runCatching { ScanSourceType.valueOf(sourceType) }
            .getOrDefault(ScanSourceType.MESSAGE)
        val urls = if (extractedUrlsJoined.isBlank()) {
            emptyList()
        } else {
            extractedUrlsJoined.split("\n").filter { it.isNotBlank() }
        }
        return ScanRecord(
            id = id,
            timestamp = timestamp,
            inputText = inputText,
            messageSnippet = messageSnippet,
            extractedUrls = urls,
            riskScore = riskScore,
            verdict = parsedVerdict,
            flagCount = flagCount,
            sourceType = parsedSource
        )
    }
}
