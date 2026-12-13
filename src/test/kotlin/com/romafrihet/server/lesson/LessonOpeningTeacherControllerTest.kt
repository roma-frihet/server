package com.romafrihet.server.lesson

import com.ninjasquad.springmockk.MockkBean
import com.romafrihet.server.lesson.command.LessonOpeningCommand
import com.romafrihet.server.security.SecurityConfig
import com.romafrihet.server.security.SecurityErrorHandlers
import com.romafrihet.server.security.SupabaseJwtAuthenticationConverter
import io.mockk.every
import io.mockk.just
import io.mockk.runs
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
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
    controllers = [LessonOpeningTeacherController::class],
    properties = ["app.security.supabase-url=http://localhost:54321"],
)
@Import(SecurityConfig::class, SecurityErrorHandlers::class, SupabaseJwtAuthenticationConverter::class)
class LessonOpeningTeacherControllerTest(@Autowired private val mvc: MockMvcTester) {
    @MockkBean
    private lateinit var lessonOpeningService: LessonOpeningService

    @MockkBean
    private lateinit var jwtDecoder: JwtDecoder

    @BeforeEach
    fun setUp() {
        every { jwtDecoder.decode(TOKEN) } returns teacherJwt()
        every { lessonOpeningService.changeDisclosure(any()) } just runs
    }

    @Test
    fun `공개 설정을 받으면 204를 돌려준다`() {
        assertThat(put("""{"isClassAverageVisible":true,"answerReveal":"NEVER"}""")).hasStatus(204)

        verify {
            lessonOpeningService.changeDisclosure(
                LessonOpeningCommand.ChangeDisclosure(TEACHER_ID, 1, 2, true, AnswerReveal.NEVER),
            )
        }
    }

    @Test
    fun `필드가 빠지면 400을 돌려준다`() {
        assertThat(put("""{"answerReveal":"NEVER"}""")).hasStatus(400)
        assertThat(put("""{"isClassAverageVisible":true}""")).hasStatus(400)

        verify(exactly = 0) { lessonOpeningService.changeDisclosure(any()) }
    }

    @Test
    fun `알 수 없는 answerReveal이면 400을 돌려준다`() {
        assertThat(put("""{"isClassAverageVisible":true,"answerReveal":"SOMETIMES"}""")).hasStatus(400)

        verify(exactly = 0) { lessonOpeningService.changeDisclosure(any()) }
    }

    private fun put(body: String) = mvc
        .put()
        .uri("/api/v1/teacher/classrooms/1/lessons/2/disclosure")
        .header(HttpHeaders.AUTHORIZATION, "Bearer $TOKEN")
        .contentType(MediaType.APPLICATION_JSON)
        .content(body)

    private fun teacherJwt(): Jwt = Jwt
        .withTokenValue(TOKEN)
        .header("alg", "HS256")
        .subject(TEACHER_ID.toString())
        .issuedAt(Instant.now())
        .expiresAt(Instant.now().plusSeconds(60))
        .claims { it["app_metadata"] = mapOf("role" to "teacher") }
        .build()

    private companion object {
        const val TOKEN = "token"
        val TEACHER_ID: UUID = UUID.randomUUID()
    }
}
