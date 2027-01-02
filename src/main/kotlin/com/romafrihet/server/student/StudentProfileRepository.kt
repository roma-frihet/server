package com.romafrihet.server.student

import com.romafrihet.server.student.projection.StudentAccountProjection
import com.romafrihet.server.student.projection.StudentSchoolCountProjection
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface StudentProfileRepository :
    JpaRepository<StudentProfile, Long>,
    StudentProfileRepositoryExtension {
    @EntityGraph(attributePaths = ["school"])
    fun findByUserId(userId: UUID): StudentProfile?

    fun existsByUserId(userId: UUID): Boolean

    fun existsByLoginId(loginId: String): Boolean

    fun existsByUserIdAndMustChangePasswordTrue(userId: UUID): Boolean

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from StudentProfile p where p.userId = :userId")
    fun deleteByUserId(userId: UUID)

    @Query("select p.loginId from StudentProfile p where p.loginId in :loginIds")
    fun findLoginIdsIn(loginIds: Collection<String>): List<String>

    @Query("select p.studentCode from StudentProfile p where p.studentCode in :codes")
    fun findStudentCodes(codes: Collection<String>): List<String>

    @Query(
        """
        select new com.romafrihet.server.student.projection.StudentAccountProjection(
            p.userId, p.loginId, p.studentCode, p.createdByUserId
        )
        from StudentProfile p
        where p.userId in :userIds
        """,
    )
    fun findAccountsByUserIdIn(userIds: Collection<UUID>): List<StudentAccountProjection>

    @Query(
        """
        select new com.romafrihet.server.student.projection.StudentSchoolCountProjection(p.school.id, count(p))
        from StudentProfile p
        where p.school.id in :schoolIds
        group by p.school.id
        """,
    )
    fun findSchoolCounts(schoolIds: Collection<Long>): List<StudentSchoolCountProjection>
}
