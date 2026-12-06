package com.romafrihet.server.school

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "app.school-sync")
data class SchoolSyncProperties(
    /**
     * Cloud Scheduler가 X-Sync-Token 헤더에 실어 보내는 값이다. 비어 있으면 스케줄러 경로를 막는다.
     * .env와 Secret Manager로만 관리한다.
     */
    val token: String = "",
)
