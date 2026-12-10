package com.romafrihet.server.school

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import org.slf4j.LoggerFactory
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.util.UriBuilder
import java.time.Clock
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

/**
 * NEIS 교육정보 개방포털의 학교기본정보(schoolInfo) 클라이언트다. 트랜잭션 밖에서만 부른다.
 * 응답하지 않거나 오류 코드를 주면 SCHOOL_PROVIDER_UNAVAILABLE을 던진다. 결과가 없으면 빈 목록이다.
 */
@Component
class NeisSchoolClient(private val properties: NeisProperties, builder: RestClient.Builder, private val clock: Clock) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val client =
        builder
            .baseUrl(properties.baseUrl.trimEnd('/'))
            .requestFactory(
                SimpleClientHttpRequestFactory().apply {
                    setConnectTimeout(properties.timeout)
                    setReadTimeout(properties.timeout)
                },
            ).build()
    private val cache = ConcurrentHashMap<String, Cached>()

    fun search(keyword: String): List<NeisSchool> {
        val now = Instant.now(clock)
        cache[keyword]?.takeIf { it.expiresAt.isAfter(now) }?.let { return it.schools }
        val schools = fetch { it.queryParam("SCHUL_NM", keyword).queryParam("pSize", SEARCH_SIZE) }
        if (cache.size >= MAX_CACHE_SIZE) cache.clear()
        cache[keyword] = Cached(schools, now.plus(properties.cacheTtl))
        return schools
    }

    /**
     * 전국 학교를 모두 받는다. 키가 있어야 한 번에 1000건씩 받을 수 있어(키 없이는 5건) 키가 없으면 거절한다.
     * 한 페이지라도 실패하거나 받은 행 수가 NEIS가 알려 준 전체 수보다 적으면 전체를 실패로 본다.
     * 일부만 받은 채로 폐교 표시를 하면 멀쩡한 학교가 숨겨진다.
     * 학교코드가 아직 없는 개교 예정 학교("(가칭)…")는 고를 수 없으므로 버린다.
     */
    fun fetchAll(): List<NeisSchool> {
        if (properties.apiKey.isBlank()) throw BusinessException(ErrorCode.SCHOOL_SYNC_KEY_REQUIRED)
        val rows = mutableListOf<Row>()
        var total = 0
        var page = 1
        do {
            val response = request { it.queryParam("pIndex", page).queryParam("pSize", FULL_PAGE_SIZE) }
            val pageRows = response.rows()
            total = maxOf(total, response.totalCount())
            rows += pageRows
            page++
        } while (pageRows.size == FULL_PAGE_SIZE && page <= MAX_PAGES)
        if (rows.size < total) {
            logger.warn("NEIS 학교 전체 받기가 덜 끝났습니다 received={} total={}", rows.size, total)
            throw BusinessException(ErrorCode.SCHOOL_PROVIDER_UNAVAILABLE)
        }
        return rows.mapNotNull(Row::toSchool).distinctBy { it.officeCode to it.schoolCode }
    }

    /** 고른 학교를 저장하기 전에 정말 있는 학교인지 다시 본다. 화면이 보낸 이름은 믿지 않는다. */
    fun find(officeCode: String, schoolCode: String): NeisSchool? =
        fetch { it.queryParam("ATPT_OFCDC_SC_CODE", officeCode).queryParam("SD_SCHUL_CODE", schoolCode) }
            .firstOrNull()

    private fun fetch(query: (UriBuilder) -> UriBuilder): List<NeisSchool> =
        request { query(it.queryParam("pIndex", 1)) }.rows().mapNotNull(Row::toSchool)

    /** 결과가 없으면(INFO-200) 빈 응답이고, 그 밖의 오류 코드나 통신 실패는 SC001이다. */
    private fun request(query: (UriBuilder) -> UriBuilder): NeisResponse {
        val response =
            try {
                client
                    .get()
                    .uri {
                        query(it.path("/schoolInfo").queryParam("Type", "json"))
                            .apply { if (properties.apiKey.isNotBlank()) queryParam("KEY", properties.apiKey) }
                            .build()
                    }.retrieve()
                    .body(NeisResponse::class.java)
            } catch (e: RestClientException) {
                // 예외 메시지에는 KEY가 든 요청 주소가 통째로 들어간다. 예외를 그대로 남기면 키가 로그에 남는다.
                logger.warn("NEIS 학교 조회 실패 {}: {}", e.javaClass.simpleName, maskKey(e.message))
                throw BusinessException(ErrorCode.SCHOOL_PROVIDER_UNAVAILABLE)
            }
        val code = response?.resultCode()
        if (code == NO_DATA) return NeisResponse()
        if (code != OK) {
            logger.warn("NEIS 학교 조회 오류 code={}", code)
            throw BusinessException(ErrorCode.SCHOOL_PROVIDER_UNAVAILABLE)
        }
        return response
    }

    private fun maskKey(message: String?): String = message.orEmpty().replace(KEY_PARAM, "KEY=***")

    private class Cached(val schools: List<NeisSchool>, val expiresAt: Instant)

    /** 결과가 있으면 schoolInfo에, 없거나 오류면 RESULT에 코드가 담긴다. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    private data class NeisResponse(
        val schoolInfo: List<Section>? = null,
        @JsonProperty("RESULT") val result: Result? = null,
    ) {
        fun resultCode(): String? =
            result?.code ?: schoolInfo?.firstNotNullOfOrNull { s -> s.head?.firstNotNullOfOrNull { it.result?.code } }

        fun rows(): List<Row> = schoolInfo?.flatMap { it.row.orEmpty() }.orEmpty()

        fun totalCount(): Int =
            schoolInfo?.firstNotNullOfOrNull { s -> s.head?.firstNotNullOfOrNull { it.totalCount } } ?: 0
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private data class Section(val head: List<Head>? = null, val row: List<Row>? = null)

    @JsonIgnoreProperties(ignoreUnknown = true)
    private data class Head(
        @JsonProperty("RESULT") val result: Result? = null,
        @JsonProperty("list_total_count") val totalCount: Int? = null,
    )

    @JsonIgnoreProperties(ignoreUnknown = true)
    private data class Result(@JsonProperty("CODE") val code: String? = null)

    @JsonIgnoreProperties(ignoreUnknown = true)
    private data class Row(
        @JsonProperty("ATPT_OFCDC_SC_CODE") val officeCode: String? = null,
        @JsonProperty("ATPT_OFCDC_SC_NM") val officeName: String? = null,
        @JsonProperty("SD_SCHUL_CODE") val schoolCode: String? = null,
        @JsonProperty("SCHUL_NM") val name: String? = null,
        @JsonProperty("SCHUL_KND_SC_NM") val kind: String? = null,
        @JsonProperty("LCTN_SC_NM") val region: String? = null,
        @JsonProperty("ORG_RDNMA") val address: String? = null,
    ) {
        /** 코드나 이름이 비어 있는 행은 고를 수 없으므로 버린다. */
        fun toSchool(): NeisSchool? {
            if (officeCode.isNullOrBlank() || schoolCode.isNullOrBlank() || name.isNullOrBlank()) return null
            return NeisSchool(
                officeCode = officeCode,
                officeName = officeName.orEmpty(),
                schoolCode = schoolCode,
                name = name.trim(),
                kind = SchoolKind.fromNeis(kind),
                region = region.orEmpty(),
                address = address?.trim()?.takeIf { it.isNotEmpty() },
            )
        }
    }

    private companion object {
        val KEY_PARAM = Regex("KEY=[^&\"\\s]*")

        const val OK = "INFO-000"
        const val NO_DATA = "INFO-200"

        /** 키가 있으면 한 페이지 최대 1000건이지만 가입 화면에서는 위의 몇 개만 본다. */
        const val SEARCH_SIZE = 20
        const val MAX_CACHE_SIZE = 500

        /** NEIS가 한 번에 주는 최대 건수다. */
        const val FULL_PAGE_SIZE = 1000

        /** 전국 학교가 1만 3천 곳쯤이라 넉넉히 잡은 상한이다. 응답이 이상해도 끝없이 돌지 않게 한다. */
        const val MAX_PAGES = 50
    }
}
