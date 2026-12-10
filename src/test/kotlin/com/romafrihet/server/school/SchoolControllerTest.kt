package com.romafrihet.server.school

import com.ninjasquad.springmockk.MockkBean
import com.romafrihet.server.school.command.SchoolCommand
import com.romafrihet.server.school.dto.SchoolDto
import com.romafrihet.server.school.dto.SchoolSearchDto
import com.romafrihet.server.security.SecurityConfig
import com.romafrihet.server.security.SecurityErrorHandlers
import com.romafrihet.server.security.SupabaseJwtAuthenticationConverter
import io.mockk.every
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.test.web.servlet.assertj.MockMvcTester

@WebMvcTest(
    controllers = [SchoolController::class],
    properties = ["app.security.supabase-url=http://localhost:54321"],
)
@Import(SecurityConfig::class, SecurityErrorHandlers::class, SupabaseJwtAuthenticationConverter::class)
class SchoolControllerTest(@Autowired private val mvc: MockMvcTester) {
    @MockkBean
    private lateinit var schoolService: SchoolService

    @MockkBean
    private lateinit var jwtDecoder: JwtDecoder

    @Test
    fun `가입 전이라 토큰 없이 학교를 찾는다`() {
        every { schoolService.search("다원", false) } returns
            listOf(SchoolSearchDto(null, "J10", "7679399", "다원중학교", "경기도교육청", SchoolKind.MIDDLE, "경기도", null, false))

        assertThat(mvc.get().uri("/api/v1/schools").param("keyword", " 다원 "))
            .hasStatusOk()
            .bodyText()
            .contains("다원중학교", "\"kind\":\"MIDDLE\"", "\"region\":\"경기도\"")
    }

    @Test
    fun `로그인 화면은 폐교한 학교도 찾는다`() {
        every { schoolService.search("다원", true) } returns
            listOf(SchoolSearchDto(1L, "J10", "7679399", "다원중학교", "경기도교육청", SchoolKind.MIDDLE, "경기도", null, true))

        assertThat(mvc.get().uri("/api/v1/schools").param("keyword", "다원").param("includeClosed", "true"))
            .hasStatusOk()
            .bodyText()
            .contains("\"isClosed\":true")
    }

    @Test
    fun `동기화 경로만 토큰 없이 열고 다른 internal 경로는 막는다`() {
        assertThat(mvc.post().uri("/api/v1/internal/anything")).hasStatus(401)
    }

    @Test
    fun `학교 고르기도 토큰 없이 부르고 우리 학교 id를 받는다`() {
        every { schoolService.register(SchoolCommand.Register("J10", "7679399")) } returns
            SchoolDto(7L, "J10", "7679399", "다원중학교", "경기도교육청", SchoolKind.MIDDLE, "경기도", null)

        assertThat(register("""{"officeCode":"J10","schoolCode":"7679399"}"""))
            .hasStatusOk()
            .bodyText()
            .contains("\"id\":7")
    }

    @Test
    fun `학교 코드 모양이 아니면 400이다`() {
        assertThat(register("""{"officeCode":"j10;","schoolCode":"abc"}""")).hasStatus(400)
        assertThat(register("{}")).hasStatus(400)
    }

    private fun register(body: String) =
        mvc.post().uri("/api/v1/schools").contentType(MediaType.APPLICATION_JSON).content(body)
}
