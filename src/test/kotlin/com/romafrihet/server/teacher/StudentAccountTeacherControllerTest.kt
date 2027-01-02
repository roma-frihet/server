package com.romafrihet.server.teacher

import com.ninjasquad.springmockk.MockkBean
import com.romafrihet.server.security.SecurityConfig
import com.romafrihet.server.security.SecurityErrorHandlers
import com.romafrihet.server.security.SupabaseJwtAuthenticationConverter
import com.romafrihet.server.teacher.command.StudentAccountCommand
import com.romafrihet.server.teacher.dto.CreatedStudentAccountDto
import com.romafrihet.server.teacher.dto.FailedStudentAccountDto
import com.romafrihet.server.teacher.dto.StudentAccountCreationDto
import com.romafrihet.server.teacher.rqrs.StudentAccountResponse
import io.mockk.every
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.test.web.servlet.assertj.MockMvcTester
import java.time.Instant
import java.util.UUID

@WebMvcTest(
    controllers = [StudentAccountTeacherController::class],
    properties = ["app.security.supabase-url=http://localhost:54321"],
)
@Import(SecurityConfig::class, SecurityErrorHandlers::class, SupabaseJwtAuthenticationConverter::class)
class StudentAccountTeacherControllerTest(@Autowired private val mvc: MockMvcTester) {
    @MockkBean
    private lateinit var studentAccountService: StudentAccountService

    @MockkBean(relaxUnitFun = true)
    private lateinit var studentAccountDeletionService: StudentAccountDeletionService

    @MockkBean
    private lateinit var jwtDecoder: JwtDecoder

    private val teacherId = UUID.randomUUID()

    @Test
    fun `200과 만든 계정과 실패한 행을 돌려주고 저장하지 않게 한다`() {
        every { jwtDecoder.decode(TOKEN) } returns jwt("teacher")
        val command = slot<StudentAccountCommand.Create>()
        every { studentAccountService.create(capture(command)) } returns creation()

        val result = post(body(student(name = " \\u00a0홍 길동\\u2007 "), student(grade = "4"))).exchange()

        assertThat(result).hasStatus(200)
        assertThat(result).bodyJson().isStrictlyEqualTo(
            """
            {
              "created": [{"rowIndex": 0, "name": "홍길동", "grade": 2, "classNumber": 1, "seatNumber": 7,
                "loginId": "sky0001", "password": "$PASSWORD", "studentCode": "AB23CD", "membershipId": 11}],
              "failed": [{"rowIndex": 1, "code": "SC002", "message": "이 학교에 없는 학년입니다."}]
            }
            """,
        )
        assertThat(result.response.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store")
        assertThat(command.captured).isEqualTo(
            StudentAccountCommand.Create(
                userId = teacherId,
                classroomId = 3L,
                consentFormVersion = "1.0",
                students = listOf(
                    StudentAccountCommand.Student(2, 1, 7, "홍 길동"),
                    StudentAccountCommand.Student(4, 1, 7, "홍길동"),
                ),
            ),
        )
    }

    @Test
    fun `20명까지 받는다`() {
        every { jwtDecoder.decode(TOKEN) } returns jwt("teacher")
        every { studentAccountService.create(any()) } returns creation()

        assertThat(post(body(*Array(20) { student() }))).hasStatus(200)
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidBodies")
    fun `구문이 틀리면 400 C001이고 서비스를 부르지 않는다`(reason: String, body: String) {
        every { jwtDecoder.decode(TOKEN) } returns jwt("teacher")

        assertThat(post(body)).`as`(reason).hasStatus(400).bodyJson().extractingPath("$.code").isEqualTo("C001")

        verify(exactly = 0) { studentAccountService.create(any()) }
    }

    @Test
    fun `교사가 아니면 403이고 토큰이 없으면 401이다`() {
        every { jwtDecoder.decode(TOKEN) } returns jwt(null)

        assertThat(post(body(student()))).hasStatus(403)
        assertThat(mvc.post().uri(URI).contentType(MediaType.APPLICATION_JSON).content(body(student()))).hasStatus(401)

        verify(exactly = 0) { studentAccountService.create(any()) }
    }

    @Test
    fun `계정을 지우면 204다`() {
        every { jwtDecoder.decode(TOKEN) } returns jwt("teacher")

        assertThat(delete()).hasStatus(204)

        verify(exactly = 1) { studentAccountDeletionService.delete(StudentAccountCommand.Delete(teacherId, 3L, 11L)) }
    }

    @Test
    fun `교사가 아니면 지울 수 없다`() {
        every { jwtDecoder.decode(TOKEN) } returns jwt(null)

        assertThat(delete()).hasStatus(403)
        assertThat(mvc.delete().uri("$URI/11")).hasStatus(401)

        verify(exactly = 0) { studentAccountDeletionService.delete(any()) }
    }

    /** Spring MVC는 DEBUG에서 응답 객체의 toString을 로그에 남긴다. */
    @Test
    fun `응답의 문자열 표현에 비밀번호와 학생 정보가 없다`() {
        assertThat(StudentAccountResponse.Creation.of(creation()).toString())
            .doesNotContain(PASSWORD, "홍길동", "sky0001")
    }

    private fun post(body: String) = mvc.post().uri(URI)
        .header(HttpHeaders.AUTHORIZATION, "Bearer $TOKEN")
        .contentType(MediaType.APPLICATION_JSON)
        .content(body)

    private fun delete() = mvc.delete().uri("$URI/11").header(HttpHeaders.AUTHORIZATION, "Bearer $TOKEN")

    private fun creation() = StudentAccountCreationDto(
        created = listOf(
            CreatedStudentAccountDto(
                rowIndex = 0,
                name = "홍길동",
                grade = 2,
                classNumber = 1,
                seatNumber = 7,
                loginId = "sky0001",
                password = PASSWORD,
                studentCode = "AB23CD",
                membershipId = 11L,
            ),
        ),
        failed = listOf(FailedStudentAccountDto(rowIndex = 1, code = "SC002", message = "이 학교에 없는 학년입니다.")),
    )

    private fun jwt(role: String?): Jwt = Jwt
        .withTokenValue(TOKEN)
        .header("alg", "HS256")
        .subject(teacherId.toString())
        .issuedAt(Instant.now())
        .expiresAt(Instant.now().plusSeconds(60))
        .claims { it["app_metadata"] = role?.let { value -> mapOf("role" to value) } ?: emptyMap<String, Any>() }
        .build()

    companion object {
        private const val TOKEN = "token"
        private const val URI = "/api/v1/teacher/classrooms/3/student-accounts"
        private const val PASSWORD = "leakme99"

        private fun student(
            grade: String = "2",
            classNumber: String = "1",
            seatNumber: String = "7",
            name: String = "홍길동",
            consent: String = ""","consentConfirmed":true""",
        ) = """{"grade":$grade,"classNumber":$classNumber,"seatNumber":$seatNumber,"name":"$name"$consent}"""

        private fun body(vararg students: String, version: String = """"consentFormVersion":"1.0",""") =
            """{$version"students":[${students.joinToString(",")}]}"""

        @JvmStatic
        fun invalidBodies(): List<Array<String>> = listOf(
            arrayOf("students 없음", """{"consentFormVersion":"1.0"}"""),
            arrayOf("0명", body()),
            arrayOf("21명", body(*Array(21) { student() })),
            arrayOf("학년 0", body(student(grade = "0"))),
            arrayOf("학년 7", body(student(grade = "7"))),
            arrayOf("학년 없음", body(student(grade = "null"))),
            arrayOf("반 0", body(student(classNumber = "0"))),
            arrayOf("반 100", body(student(classNumber = "100"))),
            arrayOf("반 없음", body(student(classNumber = "null"))),
            arrayOf("번호 0", body(student(seatNumber = "0"))),
            arrayOf("번호 100", body(student(seatNumber = "100"))),
            arrayOf("번호 없음", body(student(seatNumber = "null"))),
            arrayOf("이름 공백", body(student(name = "  "))),
            arrayOf("이름이 NBSP뿐", body(student(name = "\\u00a0\\u00a0"))),
            arrayOf("이름이 U+2007뿐", body(student(name = "\\u2007"))),
            arrayOf("이름이 전각 공백뿐", body(student(name = "\\u3000 "))),
            arrayOf("이름에 NUL", body(student(name = "홍길동\\u0000"))),
            arrayOf("이름에 줄바꿈", body(student(name = "홍\\n길동"))),
            arrayOf("이름에 DEL", body(student(name = "홍\\u007f길동"))),
            arrayOf("이름 없음", body(student()).replace(""","name":"홍길동"""", "")),
            arrayOf("이름 51자", body(student(name = "가".repeat(51)))),
            arrayOf("동의서 버전 없음", body(student(), version = "")),
            arrayOf("동의서 버전 공백", body(student(), version = """"consentFormVersion":" ",""")),
            arrayOf("동의서 버전 21자", body(student(), version = """"consentFormVersion":"${"1".repeat(21)}",""")),
            arrayOf("두 번째 학생만 동의 확인 없음", body(student(), student(consent = ""))),
            arrayOf("두 번째 학생만 동의 확인 null", body(student(), student(consent = ""","consentConfirmed":null"""))),
            arrayOf("두 번째 학생만 동의 확인 false", body(student(), student(consent = ""","consentConfirmed":false"""))),
        )
    }
}
