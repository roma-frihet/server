package com.romafrihet.server.teacher

import com.romafrihet.server.classroom.ClassroomMembership
import com.romafrihet.server.classroom.ClassroomMembershipRepository
import com.romafrihet.server.classroom.ClassroomRepository
import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.security.SupabaseAuthClient
import com.romafrihet.server.student.StudentCodeGenerator
import com.romafrihet.server.student.StudentLoginIdAllocator
import com.romafrihet.server.student.StudentProfile
import com.romafrihet.server.student.StudentProfileRepository
import com.romafrihet.server.teacher.command.StudentAccountCommand
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.tuple
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

class StudentAccountServiceTest {
    private val teacherId = UUID.randomUUID()
    private val clock = MutableClock()
    private val classroomRepository = mockk<ClassroomRepository>()
    private val membershipRepository = mockk<ClassroomMembershipRepository>()
    private val profileRepository = mockk<StudentProfileRepository>()
    private val loginIdAllocator = mockk<StudentLoginIdAllocator>()
    private val studentCodeGenerator = mockk<StudentCodeGenerator>()
    private val supabaseAuthClient = mockk<SupabaseAuthClient>()
    private val service = StudentAccountService(
        classroomRepository = classroomRepository,
        classroomMembershipRepository = membershipRepository,
        studentProfileRepository = profileRepository,
        studentLoginIdAllocator = loginIdAllocator,
        studentLoginEmailPolicy = mockk { every { emailOf(any()) } answers { "${firstArg<String>()}@example.com" } },
        studentCodeGenerator = studentCodeGenerator,
        temporaryPasswordGenerator = mockk { every { generate() } returns "abcd2345" },
        supabaseAuthClient = supabaseAuthClient,
        clock = clock,
        transactionManager = mockk(relaxed = true),
    )

    @BeforeEach
    fun acceptEverything() {
        every { classroomRepository.findByIdAndCourseUserId(1L, teacherId) } returns
            mockk { every { course.school } returns mockk { every { hasGrade(2) } returns true } }
        every { loginIdAllocator.allocate(any()) } answers { List(firstArg()) { "sky000$it" } }
        every { studentCodeGenerator.allocate(any()) } answers { List(firstArg()) { "AB23C$it" } }
        every { profileRepository.saveAll(any<List<StudentProfile>>()) } answers { firstArg() }
        every { membershipRepository.saveAll(any<List<ClassroomMembership>>()) } answers {
            firstArg<List<ClassroomMembership>>().mapIndexed { index, _ -> mockk { every { id } returns index + 1L } }
        }
    }

    @Test
    fun `30초가 지나면 남은 행은 부르지 않고 AU003으로 돌려준다`() {
        createUserTakes(Duration.ofSeconds(11))

        val result = service.create(command(studentCount = 5))

        // 0, 11, 22초에 시작한 세 명까지다.
        assertThat(result.created.map { it.rowIndex }).containsExactly(0, 1, 2)
        assertThat(result.failed).extracting({ it.rowIndex }, { it.code })
            .containsExactly(tuple(3, "AU003"), tuple(4, "AU003"))
        verify(exactly = 3) { supabaseAuthClient.createUser(any(), any(), any()) }
        // 부르지 않은 행은 지울 계정도 없다.
        verify(exactly = 0) { supabaseAuthClient.deleteUser(any()) }
    }

    @Test
    fun `30초 안에 끝나면 모두 만든다`() {
        createUserTakes(Duration.ofSeconds(1))

        val result = service.create(command(studentCount = 20))

        assertThat(result.created).hasSize(20)
        assertThat(result.failed).isEmpty()
    }

    @Test
    fun `아이디가 겹쳐 다시 부를 때도 30초를 넘기지 않는다`() {
        every { supabaseAuthClient.createUser(any(), any(), any()) } answers {
            clock.advance(Duration.ofSeconds(30))
            throw BusinessException(ErrorCode.STUDENT_LOGIN_ID_DUPLICATED)
        }

        val result = service.create(command(studentCount = 2))

        assertThat(result.failed).extracting({ it.rowIndex }, { it.code })
            .containsExactly(tuple(0, "AU003"), tuple(1, "AU003"))
        verify(exactly = 1) { supabaseAuthClient.createUser(any(), any(), any()) }
    }

    @Test
    fun `줄 수 있는 아이디가 없으면 Supabase를 부르지 않고 SA001이다`() {
        every { loginIdAllocator.allocate(any()) } returns emptyList()

        val result = service.create(command(studentCount = 1))

        assertThat(result.created).isEmpty()
        assertThat(result.failed.map { it.code }).containsExactly("SA001")
        verify(exactly = 0) { supabaseAuthClient.createUser(any(), any(), any()) }
    }

    private fun createUserTakes(duration: Duration) {
        every { supabaseAuthClient.createUser(any(), any(), any()) } answers {
            clock.advance(duration)
            firstArg()
        }
    }

    private fun command(studentCount: Int) = StudentAccountCommand.Create(
        teacherId,
        1L,
        StudentConsentForm.CURRENT_VERSION,
        List(studentCount) { StudentAccountCommand.Student(2, 1, it + 1, "학생$it") },
    )

    private class MutableClock : Clock() {
        private var now = Instant.parse("2027-01-02T00:00:00Z")

        fun advance(duration: Duration) {
            now += duration
        }

        override fun instant(): Instant = now

        override fun getZone(): ZoneId = ZoneId.of("Asia/Seoul")

        override fun withZone(zone: ZoneId): Clock = this
    }
}
