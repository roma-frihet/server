package com.romafrihet.server.school

import org.springframework.data.jpa.repository.JpaRepository

interface SchoolSyncRunRepository : JpaRepository<SchoolSyncRun, Long> {
    fun findFirstByOrderByStartedAtDesc(): SchoolSyncRun?

    /** 한 번이라도 다 받았으면 검색을 DB에서 한다. 그 전에는 NEIS를 바로 부른다. */
    fun existsByStatus(status: SchoolSyncStatus): Boolean
}
