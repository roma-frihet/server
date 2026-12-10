package com.romafrihet.server.school

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties(prefix = "app.neis")
data class NeisProperties(
    val baseUrl: String = "https://open.neis.go.kr/hub",
    /** 없어도 불리지만 한 번에 5건까지만 내려온다. .env와 Secret Manager로만 관리한다. */
    val apiKey: String = "",
    /** 가입 화면이 기다리는 시간이다. 넘으면 저장된 학교에서 찾는다. */
    val timeout: Duration = DEFAULT_TIMEOUT,
    /** 같은 검색어를 다시 부르지 않고 쓰는 시간이다. 호출 한도를 아끼려고 둔다. */
    val cacheTtl: Duration = DEFAULT_CACHE_TTL,
) {
    private companion object {
        val DEFAULT_TIMEOUT: Duration = Duration.ofSeconds(3)
        val DEFAULT_CACHE_TTL: Duration = Duration.ofMinutes(10)
    }
}
