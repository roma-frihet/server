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

    /** 고른 학교를 저장하기 전에 정말 있는 학교인지 다시 본다. 화면이 보낸 이름은 믿지 않는다. */
    fun find(officeCode: String, schoolCode: String): NeisSchool? =
        fetch { it.queryParam("ATPT_OFCDC_SC_CODE", officeCode).queryParam("SD_SCHUL_CODE", schoolCode) }
            .firstOrNull()

    private fun fetch(query: (UriBuilder) -> UriBuilder): List<NeisSchool> {
        val response =
            try {
                client
                    .get()
                    .uri {
                        query(it.path("/schoolInfo").queryParam("Type", "json").queryParam("pIndex", 1))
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
        if (code == NO_DATA) return emptyList()
        if (code != OK) {
            logger.warn("NEIS 학교 조회 오류 code={}", code)
            throw BusinessException(ErrorCode.SCHOOL_PROVIDER_UNAVAILABLE)
        }
        return response.rows().mapNotNull(Row::toSchool)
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
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private data class Section(val head: List<Head>? = null, val row: List<Row>? = null)

    @JsonIgnoreProperties(ignoreUnknown = true)
    private data class Head(@JsonProperty("RESULT") val result: Result? = null)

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
    }
}
