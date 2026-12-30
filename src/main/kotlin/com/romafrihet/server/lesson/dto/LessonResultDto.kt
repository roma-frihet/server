package com.romafrihet.server.lesson.dto

import com.romafrihet.server.lesson.QuestionResult
import com.romafrihet.server.lesson.QuestionType

/** 마감한 차시의 결과다. 응시하지 않았으면 correctCount가 null이다. */
data class LessonResultDto(
    val lessonNumber: Int,
    val correctCount: Int?,
    val questionCount: Int,
    val questions: List<LessonResultQuestionDto>,
)

data class LessonResultQuestionDto(
    val question: QuestionDto,
    val result: QuestionResult,
    val selectedOptionId: Long?,
    val answerText: String?,
    val correctOptionId: Long?,
    val correctAnswer: String?,
) {
    /** 정답을 알 수 있는 값을 모두 뺀다. 주관식 보기는 정답 자체라 비운다. */
    fun withoutAnswer() = copy(
        question =
        question.copy(
            explanation = null,
            options =
            when (question.type) {
                QuestionType.MULTIPLE_CHOICE -> question.options.map { it.copy(isCorrect = false) }
                QuestionType.SHORT_ANSWER -> emptyList()
            },
        ),
        correctOptionId = null,
        correctAnswer = null,
    )
}
