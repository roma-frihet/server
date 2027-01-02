package com.romafrihet.server.security

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.sun.net.httpserver.HttpServer
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.slf4j.LoggerFactory
import org.springframework.web.client.RestClient
import tools.jackson.module.kotlin.jacksonObjectMapper
import tools.jackson.module.kotlin.readValue
import java.net.InetSocketAddress
import java.time.Duration
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 오류 응답 모양은 GoTrue v2.199.0의 것이다. 클라이언트가 시간 제한을 걸려고 요청 팩토리를 직접 정하므로
 * 목 서버 대신 로컬 HTTP 서버를 띄운다.
 */
class SupabaseAuthClientTest {
    private data class Request(val method: String, val path: String, val body: String)

    private val requests = CopyOnWriteArrayList<Request>()
    private var status = 200
    private var body = "{}"
    private var delay = Duration.ZERO
    private val server =
        HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/auth/v1") { exchange ->
                requests +=
                    Request(
                        exchange.requestMethod,
                        exchange.requestURI.path,
                        exchange.requestBody.readBytes().decodeToString(),
                    )
                Thread.sleep(delay.toMillis())
                val bytes = body.toByteArray()
                val type = if (body.startsWith("{")) "application/json" else "text/html"
                exchange.responseHeaders.add("Content-Type", type)
                exchange.sendResponseHeaders(status, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            start()
        }
    private val client = client(Duration.ofSeconds(5))
    private val userId = UUID.randomUUID()

    private fun client(readTimeout: Duration) = SupabaseAuthClient(
        SupabaseAuthProperties(
            supabaseUrl = "http://127.0.0.1:${server.address.port}",
            serviceRoleKey = "service-key",
            readTimeout = readTimeout,
        ),
        RestClient.builder(),
    )

    @AfterEach
    fun stop() = server.stop(0)

    @Test
    fun `계정을 만들면 정한 id와 확인된 이메일로 보내고 역할은 보내지 않는다`() {
        body = """{"id":"$userId","email":"$EMAIL","app_metadata":{"provider":"email"}}"""

        val created = client.createUser(userId, EMAIL, PASSWORD)

        assertThat(created).isEqualTo(userId)
        val request = requests.single()
        assertThat(request.method).isEqualTo("POST")
        assertThat(request.path).isEqualTo("/auth/v1/admin/users")
        assertThat(jacksonObjectMapper().readValue<Map<String, Any>>(request.body)).containsExactlyInAnyOrderEntriesOf(
            mapOf("id" to userId.toString(), "email" to EMAIL, "password" to PASSWORD, "email_confirm" to true),
        )
    }

    @Test
    fun `삭제는 200이면 true이고 이미 없으면 false다`() {
        assertThat(client.deleteUser(userId)).isTrue()

        status = 404
        body = """{"code":404,"error_code":"user_not_found","msg":"User not found"}"""
        assertThat(client.deleteUser(userId)).isFalse()

        assertThat(requests).hasSize(2).allSatisfy {
            assertThat(it.method).isEqualTo("DELETE")
            assertThat(it.path).isEqualTo("/auth/v1/admin/users/$userId")
        }
    }

    @Test
    fun `이메일을 바꾸면 확인된 이메일로 보낸다`() {
        client.updateEmail(userId, EMAIL)

        val request = requests.single()
        assertThat(request.method).isEqualTo("PUT")
        assertThat(request.path).isEqualTo("/auth/v1/admin/users/$userId")
        assertThat(jacksonObjectMapper().readValue<Map<String, Any>>(request.body)).containsExactlyInAnyOrderEntriesOf(
            mapOf("email" to EMAIL, "email_confirm" to true),
        )
    }

    @Test
    fun `없는 사용자의 이메일을 바꾸면 404다`() {
        status = 404

        assertFails(ErrorCode.NOT_FOUND) { client.updateEmail(userId, EMAIL) }
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            """create | 422 | {"code":422,"error_code":"email_exists"}""",
            """create | 422 | {"code":422,"error_code":"user_already_exists"}""",
            """create | 500 | {"code":"23505","message":"duplicate key value"}""",
            """update | 500 | {"code":"23505","message":"duplicate key value"}""",
        ],
    )
    fun `이메일 중복은 SP005다`(action: String, responseStatus: Int, responseBody: String) {
        status = responseStatus
        body = responseBody

        assertFails(ErrorCode.STUDENT_LOGIN_ID_DUPLICATED) { call(action) }
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            """create | 422 | {"code":422,"error_code":"weak_password"}""",
            """create | 429 | {"code":429,"error_code":"over_request_rate_limit"}""",
            """create | 500 | {"code":500,"error_code":"unexpected_failure"}""",
            """create | 502 | <html>Bad Gateway</html>""",
            """create | 200 | {}""",
            """update | 422 | {"code":422,"error_code":"validation_failed"}""",
            """delete | 500 | {"code":500,"error_code":"unexpected_failure"}""",
        ],
    )
    fun `그 밖의 실패는 AU003이다`(action: String, responseStatus: Int, responseBody: String) {
        status = responseStatus
        body = responseBody

        assertFails(ErrorCode.AUTH_PROVIDER_UNAVAILABLE) { call(action) }
    }

    @Test
    fun `응답이 늦으면 AU003이다`() {
        delay = Duration.ofSeconds(1)

        assertFails(ErrorCode.AUTH_PROVIDER_UNAVAILABLE) {
            client(Duration.ofMillis(200)).createUser(userId, EMAIL, PASSWORD)
        }
        assertThat(requests).hasSize(1)
    }

    @Test
    fun `실패 로그에 비밀번호와 이메일이 없다`() {
        status = 422
        body = """{"code":422,"error_code":"weak_password","msg":"$EMAIL $PASSWORD"}"""
        val logs = ListAppender<ILoggingEvent>().apply { start() }
        val logger = LoggerFactory.getLogger(SupabaseAuthClient::class.java) as Logger
        logger.addAppender(logs)

        try {
            listOf("create", "update", "delete").forEach {
                assertFails(ErrorCode.AUTH_PROVIDER_UNAVAILABLE) { call(it) }
            }
        } finally {
            logger.detachAppender(logs)
        }

        assertThat(logs.list).hasSize(3).allSatisfy {
            assertThat(it.formattedMessage).contains(userId.toString(), "422").doesNotContain(EMAIL, PASSWORD)
            assertThat(it.throwableProxy).isNull()
        }
    }

    private fun call(action: String) {
        when (action) {
            "create" -> client.createUser(userId, EMAIL, PASSWORD)
            "update" -> client.updateEmail(userId, EMAIL)
            else -> client.deleteUser(userId)
        }
    }

    private fun assertFails(errorCode: ErrorCode, block: () -> Unit) {
        assertThatThrownBy(block).isInstanceOfSatisfying(BusinessException::class.java) {
            assertThat(it.errorCode).isEqualTo(errorCode)
        }
    }

    private companion object {
        const val EMAIL = "sky0001@students.example.com"
        const val PASSWORD = "pw-abc234"
    }
}
