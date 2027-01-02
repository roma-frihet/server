package com.romafrihet.server.student

import com.ninjasquad.springmockk.MockkBean
import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.common.web.ApiPaths
import com.romafrihet.server.security.SupabaseAuthClient
import io.mockk.every
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.test.web.servlet.assertj.MockMvcTester
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping
import java.time.Instant
import java.util.UUID

@AutoConfigureMockMvc
class StudentPasswordGateFlowTest : TeacherFlowFixture() {
    @Autowired
    private lateinit var mvc: MockMvcTester

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private lateinit var handlerMapping: RequestMappingHandlerMapping

    @Autowired
    private lateinit var profileService: StudentProfileService

    @Autowired
    private lateinit var passwordService: StudentPasswordService

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @MockkBean(relaxUnitFun = true)
    private lateinit var supabaseAuthClient: SupabaseAuthClient

    @MockkBean
    private lateinit var jwtDecoder: JwtDecoder

    @BeforeEach
    fun signUp() {
        every { jwtDecoder.decode(TOKEN) } returns jwtOf(studentId)
        profileService.create(studentCommand(studentId, schoolId, 3, 1, 1, "홍길동"))
        jdbcTemplate.update("UPDATE student_profiles SET must_change_password = true WHERE user_id = ?", studentId)
    }

    /** 경로를 직접 적지 않고 등록된 핸들러를 모두 부른다. 나중에 추가한 학생 API도 여기에 저절로 들어온다. */
    @Test
    fun `비밀번호를 바꾸기 전에는 허용한 셋 말고 모든 학생 API가 막힌다`() {
        val endpoints = studentEndpoints()
        assertThat(endpoints.map { it.path })
            .anyMatch { "classroom-memberships" in it }
            .anyMatch { "attempt" in it }
            .anyMatch { "report" in it }
        assertThat(endpoints).containsAll(ALLOWED)

        val passed = endpoints.filterNot { isBlocked(it) }

        assertThat(passed).containsExactlyInAnyOrderElementsOf(ALLOWED)
    }

    @Test
    fun `비밀번호를 바꾸면 바로 쓸 수 있다`() {
        assertThat(get(MEMBERSHIPS)).hasStatus(403).bodyJson().extractingPath("$.code").isEqualTo("SP007")

        val change = mvc.put().uri("${ApiPaths.API_V1}/student-profiles/me/password")
            .header(HttpHeaders.AUTHORIZATION, "Bearer $TOKEN")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""{"password":"new-password-1"}""")

        assertThat(change).hasStatus(204)
        assertThat(get(MEMBERSHIPS)).hasStatusOk()
    }

    @Test
    fun `교사가 초기화하면 다시 막힌다`() {
        jdbcTemplate.update("UPDATE student_profiles SET must_change_password = false WHERE user_id = ?", studentId)
        assertThat(get(MEMBERSHIPS)).hasStatusOk()

        passwordService.reset(studentId)

        assertThat(get(MEMBERSHIPS)).hasStatus(403).bodyJson().extractingPath("$.code").isEqualTo("SP007")
    }

    @Test
    fun `가입 정보가 없는 사용자는 막지 않는다`() {
        every { jwtDecoder.decode(TOKEN) } returns jwtOf(UUID.randomUUID())

        val result = get("${ApiPaths.TEACHER_APPLICATIONS_V1}/me").exchange()

        assertThat(result.response.status).isNotEqualTo(403)
        assertThat(result.response.contentAsString).doesNotContain("SP007")
    }

    /** 역할은 실제 보안 필터가 붙인 것으로 확인한다. 같은 userId라도 교사·관리자 토큰이면 막지 않는다. */
    @ParameterizedTest
    @ValueSource(strings = ["teacher", "admin"])
    fun `교사와 관리자 토큰은 막지 않는다`(role: String) {
        every { jwtDecoder.decode(TOKEN) } returns jwtOf(studentId, role)

        assertThat(get(MEMBERSHIPS)).hasStatusOk()
    }

    private fun get(uri: String) = mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer $TOKEN")

    private fun isBlocked(endpoint: Endpoint): Boolean {
        val response = mvc.method(endpoint.method)
            .uri(endpoint.path.replace(PATH_VARIABLE, "1"))
            .header(HttpHeaders.AUTHORIZATION, "Bearer $TOKEN")
            .exchange()
            .response
        return response.status == 403 && "\"SP007\"" in response.contentAsString
    }

    private fun studentEndpoints(): List<Endpoint> = handlerMapping.handlerMethods.keys
        .flatMap { info ->
            // 메서드를 정하지 않은 매핑이 생기면 빠뜨리지 않고 GET으로 부른다.
            val methods = info.methodsCondition.methods.map { it.asHttpMethod() }.ifEmpty { listOf(HttpMethod.GET) }
            info.patternValues.flatMap { path -> methods.map { Endpoint(it, path) } }
        }.filter { endpoint ->
            endpoint.path.startsWith("${ApiPaths.API_V1}/") &&
                NOT_FOR_STUDENTS.none { endpoint.path == it || endpoint.path.startsWith("$it/") }
        }

    private fun jwtOf(userId: UUID, role: String? = null): Jwt = Jwt.withTokenValue(TOKEN)
        .header("alg", "ES256")
        .claim("app_metadata", listOfNotNull(role?.let { "role" to it }).toMap())
        .subject(userId.toString())
        .issuedAt(Instant.now())
        .expiresAt(Instant.now().plusSeconds(3600))
        .build()

    private data class Endpoint(val method: HttpMethod, val path: String)

    private companion object {
        const val TOKEN = "student-token"
        const val MEMBERSHIPS = "${ApiPaths.API_V1}/classroom-memberships"
        val PATH_VARIABLE = Regex("\\{[^}]+}")
        val NOT_FOR_STUDENTS =
            listOf(ApiPaths.TEACHER_V1, ApiPaths.ADMIN_V1, ApiPaths.INTERNAL_V1, ApiPaths.SCHOOLS_V1)
        val ALLOWED =
            listOf(
                Endpoint(HttpMethod.GET, "${ApiPaths.API_V1}/student-profiles/me"),
                Endpoint(HttpMethod.PUT, "${ApiPaths.API_V1}/student-profiles/me/password"),
                Endpoint(HttpMethod.PATCH, "${ApiPaths.API_V1}/student-profiles/me/login-id"),
            )
    }
}
