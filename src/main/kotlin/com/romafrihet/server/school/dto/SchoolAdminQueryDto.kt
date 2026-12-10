package com.romafrihet.server.school.dto

import com.romafrihet.server.school.SchoolKind

/** isClosed가 null이면 폐교한 학교도 함께 본다. */
data class SchoolAdminQueryDto(
    val keyword: String?,
    val region: String?,
    val kind: SchoolKind?,
    val isClosed: Boolean?,
)
