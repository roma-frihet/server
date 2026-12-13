package com.romafrihet.server.lesson

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class AnswerRevealTest {
    private val beforeFinish = listOf(LessonStatus.OPEN, LessonStatus.CLOSED)

    @Test
    fun `IMMEDIATELY는 어느 상태에서든 채점과 정답을 보여 준다`() {
        (beforeFinish + LessonStatus.FINISHED).forEach { status ->
            assertThat(AnswerReveal.IMMEDIATELY.revealsScore(status)).isTrue()
            assertThat(AnswerReveal.IMMEDIATELY.revealsAnswer(status)).isTrue()
        }
    }

    @Test
    fun `AFTER_FINISH는 마감 전에는 숨기고 마감하면 채점과 정답을 보여 준다`() {
        beforeFinish.forEach { status ->
            assertThat(AnswerReveal.AFTER_FINISH.revealsScore(status)).isFalse()
            assertThat(AnswerReveal.AFTER_FINISH.revealsAnswer(status)).isFalse()
        }
        assertThat(AnswerReveal.AFTER_FINISH.revealsScore(LessonStatus.FINISHED)).isTrue()
        assertThat(AnswerReveal.AFTER_FINISH.revealsAnswer(LessonStatus.FINISHED)).isTrue()
    }

    @Test
    fun `NEVER는 마감하면 채점만 보여 주고 정답은 언제나 숨긴다`() {
        beforeFinish.forEach { status ->
            assertThat(AnswerReveal.NEVER.revealsScore(status)).isFalse()
            assertThat(AnswerReveal.NEVER.revealsAnswer(status)).isFalse()
        }
        assertThat(AnswerReveal.NEVER.revealsScore(LessonStatus.FINISHED)).isTrue()
        assertThat(AnswerReveal.NEVER.revealsAnswer(LessonStatus.FINISHED)).isFalse()
    }
}
