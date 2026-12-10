package com.romafrihet.server.school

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
import org.slf4j.LoggerFactory
import org.springframework.web.client.RestClient
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.time.Clock
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 응답 모양은 2026-11 open.neis.go.kr/hub/schoolInfo에서 실제로 받은 값을 줄였다.
 * 클라이언트가 시간 제한을 걸려고 요청 팩토리를 직접 정하므로 목 서버 대신 로컬 HTTP 서버를 띄운다.
 */
class NeisSchoolClientTest {
    private val requests = CopyOnWriteArrayList<Map<String, String>>()
    private var status = 200
    private var body = ""

    /** 페이지마다 다른 응답이 필요할 때 쓴다. 비어 있으면 body를 준다. */
    private var bodyFor: ((Map<String, String>) -> String)? = null
    private var delay = Duration.ZERO
    private val server =
        HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/hub/schoolInfo") { exchange ->
                val query =
                    exchange.requestURI.rawQuery.split("&").associate {
                        val (k, v) = it.split("=", limit = 2)
                        k to URLDecoder.decode(v, Charsets.UTF_8)
                    }
                requests += query
                Thread.sleep(delay.toMillis())
                val bytes = (bodyFor?.invoke(query) ?: body).toByteArray()
                exchange.responseHeaders.add("Content-Type", "application/json;charset=UTF-8")
                exchange.sendResponseHeaders(status, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            start()
        }
    private val client =
        NeisSchoolClient(
            NeisProperties(
                baseUrl = "http://127.0.0.1:${server.address.port}/hub",
                apiKey = "key",
                timeout = Duration.ofMillis(500),
            ),
            RestClient.builder(),
            Clock.systemDefaultZone(),
        )

    @AfterEach
    fun stop() = server.stop(0)

    @Test
    fun `행을 학교로 바꾸고 학교종류를 학교급으로 줄인다`() {
        body =
            """
            {"schoolInfo":[{"head":[{"list_total_count":2},{"RESULT":{"CODE":"INFO-000","MESSAGE":"정상"}}]},
            {"row":[
              {"ATPT_OFCDC_SC_CODE":"J10","ATPT_OFCDC_SC_NM":"경기도교육청","SD_SCHUL_CODE":"7679399",
               "SCHUL_NM":"다원중학교","SCHUL_KND_SC_NM":"중학교","LCTN_SC_NM":"경기도","ORG_RDNMA":"경기도 화성시 동탄순환대로 754-12"},
              {"ATPT_OFCDC_SC_CODE":"B10","ATPT_OFCDC_SC_NM":"서울특별시교육청","SD_SCHUL_CODE":"7010000",
               "SCHUL_NM":"한빛맹학교","SCHUL_KND_SC_NM":"특수학교","LCTN_SC_NM":"서울특별시","ORG_RDNMA":" "},
              {"ATPT_OFCDC_SC_CODE":"B10","SD_SCHUL_CODE":"","SCHUL_NM":"코드 없는 행"}
            ]}]}
            """

        val schools = client.search("다원")

        assertThat(schools).hasSize(2)
        assertThat(schools[0]).isEqualTo(
            NeisSchool("J10", "경기도교육청", "7679399", "다원중학교", SchoolKind.MIDDLE, "경기도", "경기도 화성시 동탄순환대로 754-12"),
        )
        assertThat(schools[1].kind).isEqualTo(SchoolKind.SPECIAL)
        assertThat(schools[1].address).isNull()
        assertThat(requests.single()).containsEntry("SCHUL_NM", "다원").containsEntry("KEY", "key")
    }

    @Test
    fun `결과가 없으면 빈 목록이고 같은 검색어는 다시 부르지 않는다`() {
        body = """{"RESULT":{"CODE":"INFO-200","MESSAGE":"해당하는 데이터가 없습니다."}}"""

        assertThat(client.search("없는학교")).isEmpty()
        assertThat(client.search("없는학교")).isEmpty()
        assertThat(requests).hasSize(1)
    }

    @Test
    fun `인증키 오류, 서버 오류, 시간 초과는 SC001이다`() {
        body = """{"RESULT":{"CODE":"ERROR-290","MESSAGE":"인증키가 유효하지 않습니다."}}"""
        assertUnavailable { client.search("다원") }

        status = 500
        body = ""
        assertUnavailable { client.find("J10", "7679399") }

        status = 200
        body = """{"RESULT":{"CODE":"INFO-200"}}"""
        delay = Duration.ofSeconds(1)
        assertUnavailable { client.find("J10", "7679399") }
    }

    @Test
    fun `전체 받기는 1000건씩 페이지를 넘기다 덜 찬 페이지에서 멈춘다`() {
        bodyFor = { query -> page(if (query["pIndex"] == "3") 3 else 1000, query.getValue("pIndex").toInt()) }

        assertThat(client.fetchAll()).hasSize(2003)
        assertThat(requests.map { it["pIndex"] }).containsExactly("1", "2", "3")
        assertThat(requests.first()).containsEntry("pSize", "1000")
    }

    @Test
    fun `받은 행이 NEIS가 알려 준 전체 수보다 적으면 실패다`() {
        bodyFor = { query -> page(if (query["pIndex"] == "3") 1 else 1000, query.getValue("pIndex").toInt()) }

        assertUnavailable { client.fetchAll() }
    }

    @Test
    fun `학교코드가 없는 개교 예정 학교는 버리고 같은 학교는 한 번만 넣는다`() {
        body =
            """
            {"schoolInfo":[{"head":[{"list_total_count":3},{"RESULT":{"CODE":"INFO-000"}}]},{"row":[
              {"ATPT_OFCDC_SC_CODE":"B10","SD_SCHUL_CODE":"7000001","SCHUL_NM":"학교1","LCTN_SC_NM":"서울특별시"},
              {"ATPT_OFCDC_SC_CODE":"B10","SD_SCHUL_CODE":"7000001","SCHUL_NM":"학교1","LCTN_SC_NM":"서울특별시"},
              {"ATPT_OFCDC_SC_CODE":"B10","SD_SCHUL_CODE":"        ","SCHUL_NM":"(가칭)새초등학교"}
            ]}]}
            """

        assertThat(client.fetchAll().map { it.schoolCode }).containsExactly("7000001")
    }

    @Test
    fun `키가 없으면 전체 받기를 거절한다`() {
        val keyless =
            NeisSchoolClient(
                NeisProperties(baseUrl = "http://127.0.0.1:${server.address.port}/hub", apiKey = ""),
                RestClient.builder(),
                Clock.systemDefaultZone(),
            )

        assertThatThrownBy { keyless.fetchAll() }.isInstanceOfSatisfying(BusinessException::class.java) {
            assertThat(it.errorCode).isEqualTo(ErrorCode.SCHOOL_SYNC_KEY_REQUIRED)
        }
        assertThat(requests).isEmpty()
    }

    @Test
    fun `코드로 찾을 때 교육청과 학교코드를 넘긴다`() {
        body = """{"RESULT":{"CODE":"INFO-200"}}"""

        assertThat(client.find("J10", "7679399")).isNull()
        assertThat(
            requests.single(),
        ).containsEntry("ATPT_OFCDC_SC_CODE", "J10").containsEntry("SD_SCHUL_CODE", "7679399")
    }

    /** 페이지마다 학교코드가 겹치지 않게 만든다. 전체 수는 2003으로 알려 준다. */
    private fun page(size: Int, index: Int): String {
        val rows =
            (1..size).joinToString(",") {
                val code = 7_000_000 + index * 10_000 + it
                """{"ATPT_OFCDC_SC_CODE":"B10","ATPT_OFCDC_SC_NM":"서울특별시교육청","SD_SCHUL_CODE":"$code",""" +
                    """"SCHUL_NM":"학교$it","SCHUL_KND_SC_NM":"중학교","LCTN_SC_NM":"서울특별시"}"""
            }
        val head = """{"head":[{"list_total_count":2003},{"RESULT":{"CODE":"INFO-000"}}]}"""
        return """{"schoolInfo":[$head,{"row":[$rows]}]}"""
    }

    @Test
    fun `시간 초과로 실패해도 로그에 API 키를 남기지 않는다`() {
        val key = "neis-secret-key-123"
        val keyed =
            NeisSchoolClient(
                NeisProperties(
                    baseUrl = "http://127.0.0.1:${server.address.port}/hub",
                    apiKey = key,
                    timeout = Duration.ofMillis(300),
                ),
                RestClient.builder(),
                Clock.systemDefaultZone(),
            )
        body = """{"RESULT":{"CODE":"INFO-200"}}"""
        delay = Duration.ofSeconds(1)
        val logs = ListAppender<ILoggingEvent>().apply { start() }
        val logger = LoggerFactory.getLogger(NeisSchoolClient::class.java) as Logger
        logger.addAppender(logs)

        try {
            assertUnavailable { keyed.find("J10", "7679399") }
        } finally {
            logger.detachAppender(logs)
        }

        assertThat(logs.list).isNotEmpty()
        assertThat(logs.list).allSatisfy { event ->
            assertThat(event.formattedMessage).doesNotContain(key)
            assertThat(event.throwableProxy).isNull()
        }
    }

    private fun assertUnavailable(block: () -> Unit) {
        assertThatThrownBy(block).isInstanceOfSatisfying(BusinessException::class.java) {
            assertThat(it.errorCode).isEqualTo(ErrorCode.SCHOOL_PROVIDER_UNAVAILABLE)
        }
    }
}
