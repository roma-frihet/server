package com.romafrihet.server.classroom

import com.ninjasquad.springmockk.MockkBean
import com.romafrihet.server.classroom.dto.ClassroomMembershipDto
import com.romafrihet.server.security.SecurityConfig
import com.romafrihet.server.security.SecurityErrorHandlers
import com.romafrihet.server.security.SupabaseJwtAuthenticationConverter
import io.mockk.every
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.test.web.servlet.assertj.MockMvcTester
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

@WebMvcTest(
    controllers = [ClassroomMembershipController::class],
    properties = ["app.security.supabase-url=http://localhost:54321"],
)
@Import(SecurityConfig::class, SecurityErrorHandlers::class, SupabaseJwtAuthenticationConverter::class)
class ClassroomMembershipControllerTest(@Autowired private val mvc: MockMvcTester) {
    @MockkBean
    private lateinit var classroomMembershipService: ClassroomMembershipService

    @MockkBean
    private lateinit var jwtDecoder: JwtDecoder

    @Test
    fun `내 반 목록에 학년도와 열린 차시를 싣고 없으면 null로 보낸다`() {
        every { jwtDecoder.decode(TOKEN) } returns studentJwt()
        every { classroomMembershipService.findAllForStudent(any()) } returns
            listOf(dto(1L, openLessonNumber = 3), dto(2L, openLessonNumber = null))

        val body =
            assertThat(
                mvc.get().uri("/api/v1/classroom-memberships").header(HttpHeaders.AUTHORIZATION, "Bearer $TOKEN"),
            )
                .hasStatusOk()
                .bodyText()

        body.contains("\"schoolYear\":2026")
        body.contains("\"openLessonNumber\":3")
        body.contains("\"openLessonNumber\":null")
    }

    private fun dto(id: Long, openLessonNumber: Int?) = ClassroomMembershipDto(
        id = id,
        classroomId = id,
        classNo = 1,
        schoolYear = 2026,
        grade = 2,
        subjectName = "과학",
        studentName = "홍길동",
        studentNumber = "20101",
        joinedAt = LocalDateTime.of(2026, 3, 2, 9, 0),
        openLessonNumber = openLessonNumber,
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
