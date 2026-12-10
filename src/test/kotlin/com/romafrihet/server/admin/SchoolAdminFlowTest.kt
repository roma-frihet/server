package com.romafrihet.server.admin

import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.admin.command.AdminCommand
import com.romafrihet.server.school.NeisSchool
import com.romafrihet.server.school.School
import com.romafrihet.server.school.SchoolKind
import com.romafrihet.server.student.StudentLoginEmailPolicy
import com.romafrihet.server.student.StudentProfileService
import com.romafrihet.server.student.command.StudentProfileCommand
import com.romafrihet.server.teacher.TeacherService
import com.romafrihet.server.teacher.command.TeacherCommand
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.time.LocalDateTime
import java.util.UUID
import kotlin.random.Random

class SchoolAdminFlowTest : TeacherFlowFixture() {
    @Autowired
    private lateinit var schoolAdminService: SchoolAdminService

    @Autowired
    private lateinit var teacherService: TeacherService

    @Autowired
    private lateinit var studentProfileService: StudentProfileService

    @Autowired
    private lateinit var loginEmailPolicy: StudentLoginEmailPolicy

    /** 테스트끼리 DB를 함께 쓰므로 이 테스트만의 이름으로 거른다. */
    private val tag = "목록${Random.nextInt(1_000_000)}"

    @Test
    fun `학교 목록은 이름으로 거르고 학교마다 교사와 학생 수를 붙인다`() {
        val used = save("${tag}중학교", SchoolKind.MIDDLE)
        save("${tag}초등학교", SchoolKind.ELEMENTARY)
        teacherService.saveProfile(TeacherCommand.SaveProfile(teacherId, used, "선생"))
        val student = StudentProfileCommand.Create(UUID.randomUUID(), used, 1, 1, 1, "학생", null)
        studentProfileService.create(student.copy(loginEmail = loginEmailPolicy.of(student)))

        val schools = find(keyword = tag)

        assertThat(schools.map { it.name }).containsExactly("${tag}중학교", "${tag}초등학교")
        val first = schools.single { it.id == used }
        assertThat(first.teacherCount).isEqualTo(1)
        assertThat(first.studentCount).isEqualTo(1)
        assertThat(schools.single { it.id != used }.teacherCount).isZero()
    }

    @Test
    fun `학교종류, 지역, 폐교 여부로 거르고 페이지로 나눈다`() {
        repeat(3) { save("${tag}고등학교$it", SchoolKind.HIGH) }
        save("${tag}초등학교", SchoolKind.ELEMENTARY)

        assertThat(find(keyword = tag, kind = SchoolKind.HIGH)).hasSize(3)
        assertThat(find(keyword = tag, region = "제주특별자치도")).hasSize(4)
        assertThat(find(keyword = tag, region = "서울특별시")).isEmpty()
        assertThat(find(keyword = tag, isClosed = true)).isEmpty()
        val page =
            schoolAdminService.findAll(AdminCommand.SchoolQuery(tag, null, null, null, page = 1, size = 3))
        assertThat(page.totalElements).isEqualTo(4)
        assertThat(page.content).hasSize(1)
        assertThat(schoolAdminService.findRegions()).contains("제주특별자치도", "경기도")
    }

    @Test
    fun `맞는 학교가 없으면 빈 페이지다`() {
        assertThat(find(keyword = "${tag}없는학교")).isEmpty()
    }

    private fun find(keyword: String, region: String? = null, kind: SchoolKind? = null, isClosed: Boolean? = null) =
        schoolAdminService.findAll(AdminCommand.SchoolQuery(keyword, region, kind, isClosed, 0, 20)).content

    private fun save(name: String, kind: SchoolKind): Long = requireNotNull(
        schoolRepository
            .save(
                School.create(
                    NeisSchool(
                        officeCode = "T10",
                        officeName = "제주특별자치도교육청",
                        schoolCode = Random.nextInt(1_000_000, 9_999_999).toString(),
                        name = name,
                        kind = kind,
                        region = "제주특별자치도",
                        address = null,
                    ),
                    LocalDateTime.now(),
                ),
            ).id,
    )
}
