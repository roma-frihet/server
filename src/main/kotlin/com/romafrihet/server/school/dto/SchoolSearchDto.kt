package com.romafrihet.server.school.dto

import com.romafrihet.server.school.SchoolKind

/** 검색 결과 한 줄이다. 이미 저장한 학교면 id가 있다. */
data class SchoolSearchDto(
    val id: Long?,
    val officeCode: String,
    val schoolCode: String,
    val name: String,
    val officeName: String,
    val kind: SchoolKind,
    val region: String,
    val address: String?,
    val isClosed: Boolean,
)
