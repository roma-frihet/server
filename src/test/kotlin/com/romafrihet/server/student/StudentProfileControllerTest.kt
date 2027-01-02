package com.romafrihet.server.student

import com.ninjasquad.springmockk.MockkBean
import com.romafrihet.server.security.SecurityConfig
import com.romafrihet.server.security.SecurityErrorHandlers
import com.romafrihet.server.security.SupabaseJwtAuthenticationConverter
import com.romafrihet.server.student.command.StudentLoginIdCommand
import com.romafrihet.server.student.command.StudentProfileCommand
import com.romafrihet.server.student.dto.StudentProfileDto
import io.mockk.every
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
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
    controllers = [StudentProfileController::class],
    properties = ["app.security.supabase-url=http://localhost:54321"],
)
@Import(SecurityConfig::class, SecurityErrorHandlers::class, SupabaseJwtAuthenticationConverter::class)
class StudentProfileControllerTest(@Autowired private val mvc: MockMvcTester) {
    @MockkBean
    private lateinit var studentProfileService: StudentProfileService

    @MockkBean
    private lateinit var studentPasswordService: StudentPasswordService

    @MockkBean
    private lateinit var studentLoginIdService: StudentLoginIdService

    @MockkBean
    private lateinit var jwtDecoder: JwtDecoder

    private fun patch(body: String) = mvc.patch().uri("/api/v1/student-profiles/me")
        .header(HttpHeaders.AUTHORIZATION, "Bearer $TOKEN")
        .contentType(MediaType.APPLICATION_JSON)
        .content(body)

    @Test
    fun `학년 반 번호를 고치면 200과 고친 값을 돌려준다`() {
        every { jwtDecoder.decode(TOKEN) } returns studentJwt()
        every { studentProfileService.update(any()) } returns dto()

        val result = patch("""{"grade":3,"classNumber":2,"seatNumber":5}""")

        assertThat(result).hasStatusOk().bodyJson().extractingPath("$.studentNumber").isEqualTo("30205")
    }

    @Test
    fun `내 정보에 고유 코드가 있다`() {
        every { jwtDecoder.decode(TOKEN) } returns studentJwt()
        every { studentProfileService.find(any()) } returns dto()

        val result = mvc.get().uri("/api/v1/student-profiles/me")
            .header(HttpHeaders.AUTHORIZATION, "Bearer $TOKEN")

        assertThat(result).hasStatusOk().bodyJson().extractingPath("$.profile.studentCode").isEqualTo("AB23CD")
    }

    @Test
    fun `내 정보의 선생님 확인은 isTeacherConfirmed라는 이름이다`() {
        every { jwtDecoder.decode(TOKEN) } returns studentJwt()
        every { studentProfileService.find(any()) } returns dto().copy(isTeacherConfirmed = true)

        val result = mvc.get().uri("/api/v1/student-profiles/me")
            .header(HttpHeaders.AUTHORIZATION, "Bearer $TOKEN")

        assertThat(result).hasStatusOk().bodyJson().extractingPath("$.profile.isTeacherConfirmed").isEqualTo(true)
        assertThat(result).bodyJson().doesNotHavePath("$.profile.teacherConfirmed")
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            """{"classNumber":2,"seatNumber":5}""",
            """{"grade":3,"seatNumber":5}""",
            """{"grade":3,"classNumber":2}""",
            """{"grade":0,"classNumber":2,"seatNumber":5}""",
            """{"grade":3,"classNumber":0,"seatNumber":5}""",
            """{"grade":3,"classNumber":2,"seatNumber":0}""",
        ],
    )
    fun `필드 하나라도 없거나 0이면 400이고 Service를 부르지 않는다`(body: String) {
        every { jwtDecoder.decode(TOKEN) } returns studentJwt()

        assertThat(patch(body)).hasStatus(400)

        verify(exactly = 0) { studentProfileService.update(any()) }
    }

    private fun post(ageConfirmed: String, name: String = "홍길동") = mvc.post().uri("/api/v1/student-profiles")
        .header(HttpHeaders.AUTHORIZATION, "Bearer $TOKEN")
        .contentType(MediaType.APPLICATION_JSON)
        .content("""{"schoolId":1,"grade":3,"classNumber":2,"seatNumber":5,"name":"$name"$ageConfirmed}""")

    @Test
    fun `만 14세 이상이라고 확인하면 201이다`() {
        every { jwtDecoder.decode(TOKEN) } returns studentJwt()
        every { studentProfileService.create(any()) } returns dto()

        assertThat(post(""","ageConfirmed":true""")).hasStatus(201)
    }

    @ParameterizedTest
    @ValueSource(strings = ["", ""","ageConfirmed":null""", ""","ageConfirmed":false"""])
    fun `만 14세 확인이 없거나 null이거나 false면 400이고 Service를 부르지 않는다`(ageConfirmed: String) {
        every { jwtDecoder.decode(TOKEN) } returns studentJwt()

        assertThat(post(ageConfirmed)).hasStatus(400)

        verify(exactly = 0) { studentProfileService.create(any()) }
    }

    @Test
    fun `이름 앞뒤의 공백은 종류와 상관없이 지운다`() {
        every { jwtDecoder.decode(TOKEN) } returns studentJwt()
        val command = slot<StudentProfileCommand.Create>()
        every { studentProfileService.create(capture(command)) } returns dto()

        assertThat(post(""","ageConfirmed":true""", name = " \\u00a0홍 길동\\u2007 ")).hasStatus(201)

        assertThat(command.captured.name).isEqualTo("홍 길동")
    }

    /** JSON 이스케이프로 보낸다. NBSP와 U+2007은 자바의 공백 판정에서 빠지지만 이름을 다듬을 때는 지워진다. */
    @ParameterizedTest
    @ValueSource(strings = ["", "  ", "\\u00a0", "\\u2007", "\\u3000", "홍길동\\u0000", "홍\\t길동", "홍\\u0085길동"])
    fun `이름이 공백뿐이거나 제어 문자가 있으면 400이고 Service를 부르지 않는다`(name: String) {
        every { jwtDecoder.decode(TOKEN) } returns studentJwt()

        assertThat(post(""","ageConfirmed":true""", name = name)).hasStatus(400)
            .bodyJson().extractingPath("$.code").isEqualTo("C001")

        verify(exactly = 0) { studentProfileService.create(any()) }
    }

    private fun patchLoginId(body: String) = mvc.patch().uri("/api/v1/student-profiles/me/login-id")
        .header(HttpHeaders.AUTHORIZATION, "Bearer $TOKEN")
        .contentType(MediaType.APPLICATION_JSON)
        .content(body)

    @Test
    fun `아이디를 바꾸면 200과 바뀐 아이디를 돌려준다`() {
        val jwt = studentJwt()
        every { jwtDecoder.decode(TOKEN) } returns jwt
        every {
            studentLoginIdService.change(StudentLoginIdCommand.Change(UUID.fromString(jwt.subject), "kim_01"))
        } returns dto().copy(loginId = "kim_01")

        assertThat(patchLoginId("""{"loginId":"kim_01"}""")).hasStatusOk()
            .bodyJson().extractingPath("$.loginId").isEqualTo("kim_01")
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            """{"loginId":"abc"}""",
            """{"loginId":"a12345678901234567890"}""",
            """{"loginId":"1abc"}""",
            """{"loginId":"ab-cd"}""",
            """{"loginId":"Kim_01"}""",
            """{"loginId":"kim_01\n"}""",
            """{"loginId":""}""",
            """{"loginId":null}""",
            """{}""",
        ],
    )
    fun `아이디 규칙에 맞지 않으면 400이고 Service를 부르지 않는다`(body: String) {
        every { jwtDecoder.decode(TOKEN) } returns studentJwt()

        assertThat(patchLoginId(body)).hasStatus(400).bodyJson().extractingPath("$.code").isEqualTo("C001")

        verify(exactly = 0) { studentLoginIdService.change(any()) }
    }

    @Test
    fun `토큰이 없으면 아이디를 바꿀 수 없다`() {
        val result = mvc.patch().uri("/api/v1/student-profiles/me/login-id")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""{"loginId":"kim_01"}""")

        assertThat(result).hasStatus(401)
    }

    @Test
    fun `토큰이 없으면 401이다`() {
        val result = mvc.patch().uri("/api/v1/student-profiles/me")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""{"grade":3,"classNumber":2,"seatNumber":5}""")

        assertThat(result).hasStatus(401)
    }

    private fun dto() = StudentProfileDto(
        schoolId = 1L,
        schoolName = "다원중학교",
        grade = 3,
        classNumber = 2,
        seatNumber = 5,
        studentNumber = "30205",
        name = "홍길동",
        loginId = "stu01",
        mustChangePassword = false,
        studentCode = "AB23CD",
        isTeacherConfirmed = false,
    )

    private fun studentJwt(): Jwt = Jwt
        .withTokenValue(TOKEN)
        .header("alg", "HS256")
        .subject(UUID.randomUUID().toString())
        .issuedAt(Instant.now())
        .expiresAt(Instant.now().plusSeconds(60))
        .claims { it["app_metadata"] = emptyMap<String, Any>() }
        .build()

    private companion object {
        const val TOKEN = "token"
    }
}
