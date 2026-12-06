package com.romafrihet.server.school.projection

import com.romafrihet.server.school.SchoolKind
import java.time.LocalDateTime

data class SchoolSummaryProjection(
    val id: Long,
    val officeCode: String,
    val officeName: String,
    val schoolCode: String,
    val name: String,
    val kind: SchoolKind,
    val region: String,
    val address: String?,
    val isClosed: Boolean,
    val syncedAt: LocalDateTime?,
)
