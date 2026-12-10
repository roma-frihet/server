package com.romafrihet.server.school

import com.ninjasquad.springmockk.MockkBean
import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.course.command.CourseCommand
import com.romafrihet.server.school.command.SchoolCommand
import com.romafrihet.server.student.StudentLoginEmailPolicy
import com.romafrihet.server.student.StudentProfileService
import com.romafrihet.server.student.command.StudentProfileCommand
import com.romafrihet.server.subject.SchoolLevel
import io.mockk.every
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.random.Random

class SchoolFlowTest : TeacherFlowFixture() {
    @Autowired
    private lateinit var schoolService: SchoolService

    @MockkBean
    private lateinit var neisSchoolClient: NeisSchoolClient

    @Autowired
    private lateinit var schoolSyncRunRepository: SchoolSyncRunRepository

    /** 전체 동기화를 한 번이라도 마치면 검색이 DB로 바뀐다. 이 테스트들은 동기화 전 동작을 본다. */
    @BeforeEach
    fun clearSyncRuns() = schoolSyncRunRepository.deleteAll()

    @Autowired
    private lateinit var studentProfileService: StudentProfileService

    @Autowired
    private lateinit var loginEmailPolicy: StudentLoginEmailPolicy

    @Test
    fun `마이그레이션이 다원중학교에 NEIS 코드를 붙이고 초등 과목을 더한다`() {
        val dawon = requireNotNull(schoolRepository.findByOfficeCodeAndSchoolCode("J10", "7679399"))

        assertThat(dawon.name).isEqualTo("다원중학교")
        assertThat(dawon.kind).isEqualTo(SchoolKind.MIDDLE)
        assertThat(subjectService.findAll(SchoolLevel.ELEMENTARY).map { it.name })
            .contains("국어", "바른 생활", "실과")
    }

    @Test
    fun `검색은 NEIS 결과에 이미 저장한 학교의 id를 붙인다`() {
        val other = neis(name = "다원초등학교", kind = SchoolKind.ELEMENTARY)
        every { neisSchoolClient.search("다원") } returns listOf(dawonNeis, other)

        val results = schoolService.search("다원", false)

        assertThat(results.map { it.id }).containsExactly(schoolId, null)
        assertThat(results[1].kind).isEqualTo(SchoolKind.ELEMENTARY)
        assertThat(schoolService.search("다", false)).isEmpty()
    }

    @Test
    fun `NEIS가 멈추면 저장한 학교에서 찾는다`() {
        every { neisSchoolClient.search("다원") } throws BusinessException(ErrorCode.SCHOOL_PROVIDER_UNAVAILABLE)

        assertThat(schoolService.search("다원", false).map { it.id }).contains(schoolId)
    }

    @Test
    fun `처음 고른 학교는 NEIS로 확인해 저장하고 다시 고르면 NEIS를 부르지 않고 같은 id를 준다`() {
        val picked = neis(name = "새학교")
        every { neisSchoolClient.find(picked.officeCode, picked.schoolCode) } returns picked

        val first = schoolService.register(SchoolCommand.Register(picked.officeCode, picked.schoolCode))
        val again = schoolService.register(SchoolCommand.Register(picked.officeCode, picked.schoolCode))

        assertThat(again.id).isEqualTo(first.id)
        verify(exactly = 1) { neisSchoolClient.find(picked.officeCode, picked.schoolCode) }
    }

    @Test
    fun `같은 이름의 학교도 코드가 다르면 따로 저장한다`() {
        val seoul = neis(name = "중앙중학교")
        val busan = neis(name = "중앙중학교")
        every { neisSchoolClient.find(seoul.officeCode, seoul.schoolCode) } returns seoul
        every { neisSchoolClient.find(busan.officeCode, busan.schoolCode) } returns busan

        val a = schoolService.register(SchoolCommand.Register(seoul.officeCode, seoul.schoolCode))
        val b = schoolService.register(SchoolCommand.Register(busan.officeCode, busan.schoolCode))

        assertThat(a.id).isNotEqualTo(b.id)
    }

    @Test
    fun `NEIS에 없는 코드는 404고 이미 저장한 학교는 NEIS 없이 돌려준다`() {
        every { neisSchoolClient.find("B10", "0000000") } returns null
        every { neisSchoolClient.find("B10", "1111111") } throws
            BusinessException(ErrorCode.SCHOOL_PROVIDER_UNAVAILABLE)

        assertErrorCode(ErrorCode.NOT_FOUND) { schoolService.register(SchoolCommand.Register("B10", "0000000")) }
        assertThat(schoolService.register(SchoolCommand.Register("J10", "7679399")).id).isEqualTo(schoolId)
        assertErrorCode(ErrorCode.SCHOOL_PROVIDER_UNAVAILABLE) {
            schoolService.register(SchoolCommand.Register("B10", "1111111"))
        }
    }

    @Test
    fun `같은 학교를 동시에 처음 골라도 한 행만 생긴다`() {
        val picked = neis(name = "동시학교")
        every { neisSchoolClient.find(picked.officeCode, picked.schoolCode) } returns picked
        val pool = Executors.newFixedThreadPool(4)

        val ids =
            pool
                .invokeAll(
                    List(4) {
                        Callable {
                            schoolService.register(SchoolCommand.Register(picked.officeCode, picked.schoolCode)).id
                        }
                    },
                ).map { it.get() }
        pool.shutdown()

        assertThat(ids.toSet()).hasSize(1)
    }

    @Test
    fun `학년 상한은 학교종류를 따른다`() {
        val elementary = schoolRepository.save(
            School.create(neis(name = "새초등학교", kind = SchoolKind.ELEMENTARY), LocalDateTime.now()),
        )
        val elementaryId = requireNotNull(elementary.id)

        assertThat(courseService.create(CourseCommand.Create(teacherId, elementaryId, 6, subjectId("과학"))).id)
            .isNotNull()
        assertErrorCode(ErrorCode.SCHOOL_GRADE_OUT_OF_RANGE) {
            courseService.create(CourseCommand.Create(teacherId, schoolId, 4, subjectId("과학")))
        }
        assertErrorCode(ErrorCode.SCHOOL_GRADE_OUT_OF_RANGE) {
            val command = StudentProfileCommand.Create(UUID.randomUUID(), schoolId, 4, 1, 1, "학생", null)
            studentProfileService.create(command.copy(loginEmail = loginEmailPolicy.of(command)))
        }
        val command = StudentProfileCommand.Create(UUID.randomUUID(), elementaryId, 6, 1, 1, "초등학생", null)
        assertThat(studentProfileService.create(command.copy(loginEmail = loginEmailPolicy.of(command))).grade)
            .isEqualTo(6)
    }

    private val dawonNeis =
        NeisSchool("J10", "경기도교육청", "7679399", "다원중학교", SchoolKind.MIDDLE, "경기도", "경기도 화성시 동탄순환대로 754-12")

    /** 테스트끼리 DB를 함께 쓰므로 학교코드를 매번 새로 만든다. */
    private fun neis(name: String, kind: SchoolKind = SchoolKind.MIDDLE) = NeisSchool(
        officeCode = "B10",
        officeName = "서울특별시교육청",
        schoolCode = Random.nextInt(1_000_000, 9_999_999).toString(),
        name = name,
        kind = kind,
        region = "서울특별시",
        address = null,
    )
}
