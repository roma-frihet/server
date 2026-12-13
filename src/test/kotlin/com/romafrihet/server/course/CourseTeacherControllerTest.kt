package com.romafrihet.server.course

import com.ninjasquad.springmockk.MockkBean
import com.romafrihet.server.course.dto.CourseDto
import com.romafrihet.server.security.SecurityConfig
import com.romafrihet.server.security.SecurityErrorHandlers
import com.romafrihet.server.security.SupabaseJwtAuthenticationConverter
import io.mockk.every
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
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
    controllers = [CourseTeacherController::class],
    properties = ["app.security.supabase-url=http://localhost:54321"],
)
@Import(SecurityConfig::class, SecurityErrorHandlers::class, SupabaseJwtAuthenticationConverter::class)
class CourseTeacherControllerTest(@Autowired private val mvc: MockMvcTester) {
    @MockkBean
    private lateinit var courseService: CourseService

    @MockkBean
    private lateinit var jwtDecoder: JwtDecoder

    @Test
    fun `학년도를 비우면 서비스에 null로 넘긴다`() {
        every { jwtDecoder.decode(TOKEN) } returns teacherJwt()
        every { courseService.create(any()) } returns COURSE

        assertThat(post("""{"schoolId":1,"grade":2,"subjectId":3}"""))
            .hasStatus(201)
            .bodyText()
            .contains("\"schoolYear\":2026")
        verify { courseService.create(match { it.schoolYear == null }) }
    }

    @Test
    fun `학년도 경계값 2000과 2100은 받는다`() {
        every { jwtDecoder.decode(TOKEN) } returns teacherJwt()
        every { courseService.create(any()) } returns COURSE

        assertThat(post("""{"schoolId":1,"grade":2,"subjectId":3,"schoolYear":2000}""")).hasStatus(201)
        assertThat(post("""{"schoolId":1,"grade":2,"subjectId":3,"schoolYear":2100}""")).hasStatus(201)
        verify { courseService.create(match { it.schoolYear == 2000 }) }
        verify { courseService.create(match { it.schoolYear == 2100 }) }
    }

    @Test
    fun `학년도가 범위를 벗어나면 막는다`() {
        every { jwtDecoder.decode(TOKEN) } returns teacherJwt()

        assertThat(post("""{"schoolId":1,"grade":2,"subjectId":3,"schoolYear":1999}""")).hasStatus(400)
        assertThat(post("""{"schoolId":1,"grade":2,"subjectId":3,"schoolYear":2101}""")).hasStatus(400)
    }

    private fun post(body: String) = mvc
        .post()
        .uri("/api/v1/teacher/courses")
        .header(HttpHeaders.AUTHORIZATION, "Bearer $TOKEN")
        .contentType(MediaType.APPLICATION_JSON)
        .content(body)

    private fun teacherJwt(): Jwt = Jwt
        .withTokenValue(TOKEN)
        .header("alg", "HS256")
        .subject(UUID.randomUUID().toString())
        .issuedAt(Instant.now())
        .expiresAt(Instant.now().plusSeconds(60))
        .claims { it["app_metadata"] = mapOf("role" to "teacher") }
        .build()

    private companion object {
        const val TOKEN = "token"
        val COURSE = CourseDto(
            id = 10L,
            schoolId = 1L,
            schoolName = "다원중학교",
            schoolYear = 2026,
            grade = 2,
            subjectId = 3L,
            subjectName = "과학",
        )
    }
}
