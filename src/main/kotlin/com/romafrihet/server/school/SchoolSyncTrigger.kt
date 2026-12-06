package com.romafrihet.server.school

enum class SchoolSyncTrigger {
    /** 관리자 화면에서 눌렀다. */
    ADMIN,

    /** Cloud Scheduler가 매달 불렀다. */
    SCHEDULER,
}
