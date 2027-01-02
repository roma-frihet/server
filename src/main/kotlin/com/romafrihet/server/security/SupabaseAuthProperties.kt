package com.romafrihet.server.security

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties(prefix = "app.supabase-auth")
data class SupabaseAuthProperties(
    val supabaseUrl: String,
    /** 서버 전용 service_role 키. .env로만 관리한다. */
    val serviceRoleKey: String = "",
    val connectTimeout: Duration = DEFAULT_CONNECT_TIMEOUT,
    val readTimeout: Duration = DEFAULT_READ_TIMEOUT,
)

private val DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(3)
private val DEFAULT_READ_TIMEOUT = Duration.ofSeconds(10)
