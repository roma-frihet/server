package com.romafrihet.server.school

/** NEIS 학교기본정보 한 행에서 쓰는 값이다. */
data class NeisSchool(
    val officeCode: String,
    val officeName: String,
    val schoolCode: String,
    val name: String,
    val kind: SchoolKind,
    val region: String,
    val address: String?,
)
