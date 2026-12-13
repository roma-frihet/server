package com.romafrihet.server.lesson

/** 학생에게 정답과 채점 결과를 보여 주는 시점이다. */
enum class AnswerReveal {
    /** 푼 직후 */
    IMMEDIATELY,

    /** 마감 후 */
    AFTER_FINISH,

    /** 공개 안 함 */
    NEVER,
}
