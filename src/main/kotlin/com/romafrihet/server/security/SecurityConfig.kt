package com.romafrihet.server.security

import com.romafrihet.server.common.web.ApiPaths
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain

@Configuration
@EnableWebSecurity
class SecurityConfig(
    private val securityErrorHandlers: SecurityErrorHandlers,
    private val jwtAuthenticationConverter: SupabaseJwtAuthenticationConverter,
) {
    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain = http
        .csrf { it.disable() }
        .httpBasic { it.disable() }
        .formLogin { it.disable() }
        .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
        .authorizeHttpRequests {
            it
                .requestMatchers(*PUBLIC_PATHS)
                .permitAll()
                .requestMatchers(HttpMethod.GET, ApiPaths.SCHOOLS_V1)
                .permitAll()
                // 학생은 학교 id로 로그인 이메일을 만든 뒤에 계정을 만들므로 고르기도 로그인 전이다.
                .requestMatchers(HttpMethod.POST, ApiPaths.SCHOOLS_V1)
                .permitAll()
                // Cloud Scheduler는 Supabase 토큰이 없어 X-Sync-Token으로 막는다. 새 internal 경로가 실수로
                // 열리지 않게 이 경로 하나만 연다.
                .requestMatchers(HttpMethod.POST, "${ApiPaths.INTERNAL_V1}/schools/sync")
                .permitAll()
                .requestMatchers("${ApiPaths.TEACHER_V1}/**")
                .hasRole("TEACHER")
                .requestMatchers("${ApiPaths.ADMIN_V1}/**")
                .hasRole("ADMIN")
                .anyRequest()
                .authenticated()
        }.oauth2ResourceServer {
            it.jwt { jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter) }
            it.authenticationEntryPoint(securityErrorHandlers)
            it.accessDeniedHandler(securityErrorHandlers)
        }.exceptionHandling {
            it.authenticationEntryPoint(securityErrorHandlers)
            it.accessDeniedHandler(securityErrorHandlers)
        }.build()

    companion object {
        private val PUBLIC_PATHS =
            arrayOf(
                "/actuator/health",
                "/swagger-ui.html",
                "/swagger-ui/**",
                "/v3/api-docs/**",
            )
    }
}
