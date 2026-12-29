package com.romafrihet.server.student

import com.romafrihet.server.student.projection.StudentSchoolCountProjection
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface StudentProfileRepository :
    JpaRepository<StudentProfile, Long>,
    StudentProfileRepositoryExtension {
    @EntityGraph(attributePaths = ["school"])
    fun findByUserId(userId: UUID): StudentProfile?

    fun existsByUserId(userId: UUID): Boolean

    fun existsByLoginId(loginId: String): Boolean

    @Query(
        """
        select new com.romafrihet.server.student.projection.StudentSchoolCountProjection(p.school.id, count(p))
        from StudentProfile p
        where p.school.id in :schoolIds
        group by p.school.id
        """,
    )
    fun findSchoolCounts(schoolIds: Collection<Long>): List<StudentSchoolCountProjection>

    fun existsBySchoolIdAndGradeAndClassNumberAndSeatNumber(
        schoolId: Long,
        grade: Int,
        classNumber: Int,
        seatNumber: Int,
    ): Boolean
}
