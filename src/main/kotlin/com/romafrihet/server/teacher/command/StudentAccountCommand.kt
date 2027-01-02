package com.romafrihet.server.teacher.command

import java.util.UUID

class StudentAccountCommand private constructor() {
    data class Create(
        val userId: UUID,
        val classroomId: Long,
        val consentFormVersion: String,
        val students: List<Student>,
    )

    data class Student(val grade: Int, val classNumber: Int, val seatNumber: Int, val name: String)

    data class Delete(val userId: UUID, val classroomId: Long, val membershipId: Long)
}
