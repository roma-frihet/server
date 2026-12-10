package com.romafrihet.server.teacher

import com.romafrihet.server.teacher.projection.TeacherSchoolCountProjection
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface TeacherProfileRepository :
    JpaRepository<TeacherProfile, Long>,
    TeacherProfileRepositoryExtension {
    @EntityGraph(attributePaths = ["school"])
    fun findByUserId(userId: UUID): TeacherProfile?

    fun existsByUserId(userId: UUID): Boolean

    fun findAllByUserIdIn(userIds: Collection<UUID>): List<TeacherProfile>

    @Query(
        """
        select new com.romafrihet.server.teacher.projection.TeacherSchoolCountProjection(p.school.id, count(p))
        from TeacherProfile p
        where p.school.id in :schoolIds
        group by p.school.id
        """,
    )
    fun findSchoolCounts(schoolIds: Collection<Long>): List<TeacherSchoolCountProjection>
}
