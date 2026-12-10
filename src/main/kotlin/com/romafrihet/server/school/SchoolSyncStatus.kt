package com.romafrihet.server.school

enum class SchoolSyncStatus {
    /** 받는 중이다. 끝나면 SUCCEEDED나 FAILED로 바뀐다. 서버가 도중에 꺼지면 남을 수 있어 오래된 것은 실패로 본다. */
    RUNNING,

    SUCCEEDED,

    /** NEIS에서 다 받지 못했다. 이때는 아무것도 저장하지 않고 폐교 표시도 하지 않는다. */
    FAILED,
}
