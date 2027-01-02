package com.romafrihet.server.teacher

import com.ninjasquad.springmockk.MockkBean
import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.common.exception.GlobalExceptionHandler
import com.romafrihet.server.security.SupabaseAuthClient
import com.romafrihet.server.student.TemporaryPasswordGenerator
import com.romafrihet.server.teacher.command.StudentAccountCommand
import io.mockk.every
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.catchThrowableOfType
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID

/** 비밀번호는 생성 응답에만 있어야 한다. 알아볼 수 있는 고정 값으로 새는 곳을 찾는다. */
@ExtendWith(OutputCaptureExtension::class)
class StudentAccountPasswordLeakTest : TeacherFlowFixture() {
    @Autowired
    private lateinit var accountService: StudentAccountService

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @MockkBean
    private lateinit var temporaryPasswordGenerator: TemporaryPasswordGenerator

    @MockkBean(relaxUnitFun = true)
    private lateinit var supabaseAuthClient: SupabaseAuthClient

    private val userIds = mutableListOf<UUID>()

    @BeforeEach
    fun useKnownPassword() {
        every { temporaryPasswordGenerator.generate() } returns PASSWORD
        every { supabaseAuthClient.createUser(any(), any(), any()) } answers { firstArg<UUID>().also(userIds::add) }
    }

    @Test
    fun `정상으로 만들면 비밀번호는 결과에만 있고 DB와 로그와 문자열 표현에 없다`(output: CapturedOutput) {
        val result = accountService.create(command(createClassroom()))

        assertThat(result.created.map { it.password }).containsExactly(PASSWORD, PASSWORD)
        assertThat(result.toString()).doesNotContain(PASSWORD)
        val rows = jdbcTemplate.queryForList(
            "SELECT p::text FROM student_profiles p WHERE created_by_user_id = ?",
            String::class.java,
            teacherId,
        )
        assertThat(rows).hasSize(2).allSatisfy { assertThat(it).contains(STUDENT_NAME).doesNotContain(PASSWORD) }
        assertThat(output.all).doesNotContain(PASSWORD)
    }

    @Test
    fun `일부만 만들어도 로그에 비밀번호와 학생 정보가 없다`(output: CapturedOutput) {
        every { supabaseAuthClient.createUser(any(), any(), any()) } answers {
            userIds += firstArg<UUID>()
            if (userIds.size == 2) throw BusinessException(ErrorCode.AUTH_PROVIDER_UNAVAILABLE)
            firstArg()
        }
        failDelete()

        val result = accountService.create(command(createClassroom()))

        assertThat(result.failed).hasSize(1)
        assertOnlyUserIdLogged(output, userIds[1])
    }

    @Test
    fun `저장이 실패해 계정을 지울 때도 로그에 비밀번호와 학생 정보가 없다`(output: CapturedOutput) {
        val classroomId = createClassroom()
        every { supabaseAuthClient.createUser(any(), any(), any()) } answers {
            userIds += firstArg<UUID>()
            if (userIds.size == 2) classroomRepository.deleteById(classroomId)
            firstArg()
        }
        failDelete()

        assertErrorCode(ErrorCode.NOT_FOUND) { accountService.create(command(classroomId)) }

        userIds.forEach { assertOnlyUserIdLogged(output, it) }
    }

    /** PostgreSQL은 거부한 행이나 키의 값을 오류의 Detail에 담고, 드라이버는 그것을 예외 메시지에 붙인다. */
    @Test
    fun `DB가 저장을 거부해도 로그와 예외에 학생 이름과 아이디가 없다`(output: CapturedOutput) {
        val classroomId = createClassroom()
        val emails = mutableListOf<String>()
        every { supabaseAuthClient.createUser(any(), any(), any()) } answers {
            emails += secondArg<String>()
            firstArg()
        }
        every { supabaseAuthClient.deleteUser(any()) } returns true

        val thrown = catchThrowableOfType(DataIntegrityViolationException::class.java) {
            // 다른 테스트가 남긴 행은 보지 않는다.
            jdbcTemplate.execute(
                "ALTER TABLE student_profiles " +
                    "ADD CONSTRAINT ck_test_reject CHECK (name <> '$STUDENT_NAME') NOT VALID",
            )
            try {
                accountService.create(command(classroomId))
            } finally {
                jdbcTemplate.execute("ALTER TABLE student_profiles DROP CONSTRAINT ck_test_reject")
            }
        }
        GlobalExceptionHandler().handleUnexpected(thrown)

        // 로컬 프로필만 찍는 바인딩 값 로그는 뺀다. 오류 로그는 Hibernate 것도 본다.
        val logs = output.all.lines().filterNot { it.contains("org.hibernate.orm.jdbc.bind") }.joinToString("\n")
        assertThat(logs).contains("ck_test_reject")
        assertThat(emails).hasSize(2)
        (emails.map { it.substringBefore("@") } + STUDENT_NAME).forEach {
            assertThat(logs).doesNotContain(it)
            assertThat(thrown.stackTraceToString()).doesNotContain(it)
        }
    }

    private fun failDelete() {
        every { supabaseAuthClient.deleteUser(any()) } throws BusinessException(ErrorCode.AUTH_PROVIDER_UNAVAILABLE)
    }

    private fun assertOnlyUserIdLogged(output: CapturedOutput, userId: UUID) {
        assertThat(output.all).doesNotContain(PASSWORD)
        // 로컬 프로필은 SQL 바인딩 값을 찍으므로 이름은 그 로그를 빼고 본다.
        val appLines = output.all.lines().filterNot { it.contains("org.hibernate.") }
        assertThat(appLines).anyMatch { it.contains(userId.toString()) }.noneMatch { it.contains(STUDENT_NAME) }
    }

    private fun command(classroomId: Long) = StudentAccountCommand.Create(
        userId = teacherId,
        classroomId = classroomId,
        consentFormVersion = "1.0",
        students = List(2) { StudentAccountCommand.Student(2, 1, it + 1, STUDENT_NAME) },
    )

    private companion object {
        const val PASSWORD = "leakme99"
        const val STUDENT_NAME = "로그에없을이름"
    }
}
