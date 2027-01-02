package com.romafrihet.server.student

import com.romafrihet.server.student.dto.StudentProfileQueryDto
import com.romafrihet.server.student.projection.StudentProfileSummaryProjection
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import java.util.UUID

interface StudentProfileRepositoryExtension {
    fun queryProfiles(query: StudentProfileQueryDto, pageable: Pageable): Page<StudentProfileSummaryProjection>

    /** 반에 들어가는 동안 계정이 지워지지 않게 한다. 공유 잠금이라 들어가기끼리는 기다리지 않는다. */
    fun queryForShare(userId: UUID): StudentProfile?

    /** 계정을 지우는 동안 학생이 반에 들어가지 못하게 한다. */
    fun queryForUpdate(userId: UUID): StudentProfile?
}
