package com.romafrihet.server.school.dto

import com.romafrihet.server.school.SchoolKind

data class SchoolDto(
    val id: Long,
    val officeCode: String,
    val schoolCode: String,
    val name: String,
    val officeName: String,
    val kind: SchoolKind,
    val region: String,
    val address: String?,
)
