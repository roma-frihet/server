package com.romafrihet.server.student

import com.romafrihet.server.common.web.ApiPaths
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

/**
 * 이 클래스가 WebMvcConfigurer를 직접 상속하거나 인터셉터가 컴포넌트이면 @WebMvcTest가 함께 올려
 * 학생과 상관없는 컨트롤러 테스트까지 학생 서비스 빈을 요구한다.
 */
@Configuration
class StudentPasswordGateConfig {
    @Bean
    fun studentPasswordGateConfigurer(studentPasswordService: StudentPasswordService): WebMvcConfigurer =
        object : WebMvcConfigurer {
            override fun addInterceptors(registry: InterceptorRegistry) {
                registry.addInterceptor(StudentPasswordGateInterceptor(studentPasswordService))
                    .addPathPatterns("${ApiPaths.API_V1}/**")
                    // 로그인 전에도 부르는 학교 검색과 고르기다.
                    .excludePathPatterns(ApiPaths.SCHOOLS_V1)
            }
        }
}
