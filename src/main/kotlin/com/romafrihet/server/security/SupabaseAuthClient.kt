package com.romafrihet.server.security

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestClient
import org.springframework.web.client.RestClientException
import org.springframework.web.client.RestClientResponseException
import java.net.http.HttpClient
import java.util.UUID

/**
 * Supabase Auth 관리자 API 클라이언트다. 비밀번호는 Supabase가 갖고 있어 서버가 직접 바꾸지 않는다.
 * 트랜잭션 밖에서만 호출한다.
 */
@Component
class SupabaseAuthClient(properties: SupabaseAuthProperties, builder: RestClient.Builder) {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val client =
        builder
            .baseUrl("${properties.supabaseUrl.trimEnd('/')}/auth/v1")
            .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer ${properties.serviceRoleKey}")
            .defaultHeader("apikey", properties.serviceRoleKey)
            .requestFactory(requestFactory(properties))
            .build()

    /**
     * 계정을 주어진 id로 만들고 이메일을 확인된 상태로 둔다. id를 호출 측이 정하므로 응답을 못 받아도 지울 수 있다.
     * 역할(app_metadata)은 보내지 않는다.
     */
    fun createUser(userId: UUID, email: String, password: String): UUID = try {
        client
            .post()
            .uri("/admin/users")
            .contentType(MediaType.APPLICATION_JSON)
            .body(mapOf("id" to userId, "email" to email, "password" to password, "email_confirm" to true))
            .retrieve()
            .body(CreatedSupabaseUser::class.java)
            ?.id
            ?: throw BusinessException(ErrorCode.AUTH_PROVIDER_UNAVAILABLE)
    } catch (e: RestClientException) {
        throw failure(e, userId, "계정 생성")
    }

    /** 이미 없는 계정이면 지워진 것으로 본다. */
    fun deleteUser(userId: UUID) {
        try {
            client
                .delete()
                .uri("/admin/users/{id}", userId)
                .retrieve()
                .toBodilessEntity()
        } catch (_: HttpClientErrorException.NotFound) {
            return
        } catch (e: RestClientException) {
            throw failure(e, userId, "계정 삭제")
        }
    }

    fun updateEmail(userId: UUID, email: String) {
        try {
            client
                .put()
                .uri("/admin/users/{id}", userId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(mapOf("email" to email, "email_confirm" to true))
                .retrieve()
                .toBodilessEntity()
        } catch (_: HttpClientErrorException.NotFound) {
            throw BusinessException(ErrorCode.NOT_FOUND)
        } catch (e: RestClientException) {
            throw failure(e, userId, "이메일 변경")
        }
    }

    /** 비밀번호를 바꾸면 Supabase가 그 사용자의 refresh 토큰도 무효화한다. */
    fun updatePassword(userId: UUID, password: String) = update(userId, mapOf("password" to password), "비밀번호 변경")

    /**
     * app_metadata.role을 바꾼다. null이면 키를 지운다(GoTrue는 app_metadata를 키 단위로 합치고 null 값은 지운다).
     * 이미 받은 토큰에는 예전 역할이 남으므로, 사용자가 세션을 갱신해야 바뀐 역할이 보인다.
     */
    fun updateRole(userId: UUID, role: String?) =
        update(userId, mapOf("app_metadata" to mapOf(ROLE_KEY to role)), "역할 변경")

    /** 정지하면 로그인과 토큰 갱신이 막힌다. 이미 받은 access 토큰은 만료될 때까지 쓸 수 있다. */
    fun updateBan(userId: UUID, banned: Boolean) =
        update(userId, mapOf("ban_duration" to if (banned) BAN_FOREVER else BAN_NONE), "정지 변경")

    fun findUser(userId: UUID): SupabaseUser = try {
        client
            .get()
            .uri("/admin/users/{id}", userId)
            .retrieve()
            .body(SupabaseUser::class.java)
            ?: throw BusinessException(ErrorCode.AUTH_PROVIDER_UNAVAILABLE)
    } catch (_: HttpClientErrorException.NotFound) {
        throw BusinessException(ErrorCode.NOT_FOUND)
    } catch (e: RestClientException) {
        logger.error("Supabase 사용자 조회 실패 user={}", userId, e)
        throw BusinessException(ErrorCode.AUTH_PROVIDER_UNAVAILABLE)
    }

    private fun update(userId: UUID, body: Map<String, Any?>, action: String) {
        try {
            client
                .put()
                .uri("/admin/users/{id}", userId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity()
        } catch (_: HttpClientErrorException.NotFound) {
            throw BusinessException(ErrorCode.NOT_FOUND)
        } catch (e: RestClientException) {
            logger.error("Supabase {} 실패 user={}", action, userId, e)
            throw BusinessException(ErrorCode.AUTH_PROVIDER_UNAVAILABLE)
        }
    }

    /** 오류 본문과 예외에는 이메일이 섞일 수 있어 로그에는 동작, userId, 상태 코드만 남긴다. */
    private fun failure(e: RestClientException, userId: UUID, action: String): BusinessException {
        val response = e as? RestClientResponseException
        logger.error("Supabase {} 실패 user={} status={}", action, userId, response?.statusCode?.value())
        val error = runCatching { response?.getResponseBodyAs(SupabaseError::class.java) }.getOrNull()
        return BusinessException(
            if (error?.isDuplicateEmail == true) {
                ErrorCode.STUDENT_LOGIN_ID_DUPLICATED
            } else {
                ErrorCode.AUTH_PROVIDER_UNAVAILABLE
            },
        )
    }

    /**
     * SimpleClientHttpRequestFactory는 연결이 끊긴 POST를 조용히 한 번 더 보낼 수 있어 계정 생성에 쓰지 않는다.
     */
    private fun requestFactory(properties: SupabaseAuthProperties): JdkClientHttpRequestFactory {
        val httpClient =
            HttpClient
                .newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.connectTimeout)
                .build()
        return JdkClientHttpRequestFactory(httpClient).apply { setReadTimeout(properties.readTimeout) }
    }

    private companion object {
        const val ROLE_KEY = "role"

        /** GoTrue는 영구 정지 값을 따로 두지 않아 100년으로 준다. */
        const val BAN_FOREVER = "876000h"
        const val BAN_NONE = "none"
    }
}

@JsonIgnoreProperties(ignoreUnknown = true)
data class SupabaseUser(
    val email: String? = null,
    @JsonProperty("app_metadata") val appMetadata: Map<String, Any?>? = null,
) {
    /** 권한은 사용자가 바꿀 수 없는 app_metadata.role로만 본다. */
    val role: String? get() = appMetadata?.get("role") as? String
}

@JsonIgnoreProperties(ignoreUnknown = true)
private data class CreatedSupabaseUser(val id: UUID? = null)

/** code는 HTTP 상태(숫자)일 때도, PostgreSQL 오류 코드(문자열)일 때도 있다. */
@JsonIgnoreProperties(ignoreUnknown = true)
private data class SupabaseError(@JsonProperty("error_code") val errorCode: String? = null, val code: Any? = null) {
    val isDuplicateEmail: Boolean get() = listOfNotNull(errorCode, code).any { it in DUPLICATE_EMAIL_CODES }
}

/** GoTrue는 이메일 중복을 422 error_code로, 유일 제약에 걸리면 500 code "23505"로 알린다. */
private val DUPLICATE_EMAIL_CODES = setOf<Any>("email_exists", "user_already_exists", "23505")
