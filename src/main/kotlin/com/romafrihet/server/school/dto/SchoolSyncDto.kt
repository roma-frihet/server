package com.romafrihet.server.school.dto

import com.romafrihet.server.school.SchoolSyncStatus
import com.romafrihet.server.school.SchoolSyncTrigger
import java.time.LocalDateTime

data class SchoolSyncDto(
    val trigger: SchoolSyncTrigger,
    val status: SchoolSyncStatus,
    val fetchedCount: Int,
    val createdCount: Int,
    val closedCount: Int,
    val errorMessage: String?,
    val startedAt: LocalDateTime,
    val finishedAt: LocalDateTime?,
)
