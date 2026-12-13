package com.romafrihet.server.lesson

/** 학생에게 정답과 채점 결과를 보여 주는 시점이다. */
enum class AnswerReveal {
    /** 푼 직후 */
    IMMEDIATELY,

    /** 마감 후 */
    AFTER_FINISH,

    /** 공개 안 함 */
    NEVER,
    ;

    /** 채점 결과(맞음, 틀림, 맞힌 개수)를 보여 줄 수 있는지 본다. */
    fun revealsScore(status: LessonStatus): Boolean = when (this) {
        IMMEDIATELY -> true
        AFTER_FINISH, NEVER -> status == LessonStatus.FINISHED
    }

    /** 정답과 해설을 보여 줄 수 있는지 본다. */
    fun revealsAnswer(status: LessonStatus): Boolean = when (this) {
        IMMEDIATELY -> true
        AFTER_FINISH -> status == LessonStatus.FINISHED
        NEVER -> false
    }
}
