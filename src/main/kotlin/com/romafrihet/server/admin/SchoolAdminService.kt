package com.romafrihet.server.admin

import com.romafrihet.server.admin.command.AdminCommand
import com.romafrihet.server.admin.dto.AdminSchoolDto
import com.romafrihet.server.school.SchoolRepository
import com.romafrihet.server.school.dto.SchoolAdminQueryDto
import com.romafrihet.server.student.StudentProfileRepository
import com.romafrihet.server.teacher.TeacherProfileRepository
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 동기화한 전국 학교를 페이지로 본다. 학교마다 교사와 학생 수를 붙여 실제로 쓰는 학교를 알아볼 수 있게 한다.
 * 수는 교사·학생 기능에 있어 학교 기능이 셀 수 없으므로(순환) 관리자 기능이 엮는다.
 */
@Service
@Transactional(readOnly = true)
class SchoolAdminService(
    private val schoolRepository: SchoolRepository,
    private val teacherProfileRepository: TeacherProfileRepository,
    private val studentProfileRepository: StudentProfileRepository,
) {
    fun findAll(command: AdminCommand.SchoolQuery): Page<AdminSchoolDto> {
        val page =
            schoolRepository.queryForAdmin(
                SchoolAdminQueryDto(
                    keyword = command.keyword,
                    region = command.region,
                    kind = command.kind,
                    isClosed = command.isClosed,
                ),
                PageRequest.of(command.page, command.size),
            )
        val ids = page.content.map { it.id }
        val teachers =
            if (ids.isEmpty()) {
                emptyMap()
            } else {
                teacherProfileRepository.findSchoolCounts(ids).associate {
                    it.schoolId to
                        it.teacherCount
                }
            }
        val students =
            if (ids.isEmpty()) {
                emptyMap()
            } else {
                studentProfileRepository.findSchoolCounts(ids).associate {
                    it.schoolId to
                        it.studentCount
                }
            }
        return page.map {
            AdminSchoolDto(
                id = it.id,
                officeCode = it.officeCode,
                officeName = it.officeName,
                schoolCode = it.schoolCode,
                name = it.name,
                kind = it.kind,
                region = it.region,
                address = it.address,
                isClosed = it.isClosed,
                syncedAt = it.syncedAt,
                teacherCount = teachers[it.id] ?: 0,
                studentCount = students[it.id] ?: 0,
            )
        }
    }

    fun findRegions(): List<String> = schoolRepository.queryRegions()
}
