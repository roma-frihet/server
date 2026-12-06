package com.romafrihet.server.school

enum class SchoolSyncStatus {
    SUCCEEDED,

    /** NEIS에서 다 받지 못했다. 이때는 아무것도 저장하지 않고 폐교 표시도 하지 않는다. */
    FAILED,
}
