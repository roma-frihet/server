package com.romafrihet.server.lesson.rqrs

import com.fasterxml.jackson.annotation.JsonProperty
import com.romafrihet.server.lesson.AnswerReveal
import com.romafrihet.server.lesson.command.LessonOpeningCommand
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotNull
import java.time.OffsetDateTime
import java.util.UUID

class LessonOpeningRequest private constructor() {
    @Schema(name = "LessonOpeningRequestSchedule")
    data class Schedule(
        @field:Schema(
            description = "열 시각. 시간대를 포함한다(예: 2026-11-23T09:10:00+09:00). 이미 열린 차시는 비운다",
        )
        val openAt: OffsetDateTime?,
        @field:Schema(description = "자동 마감 시각. 시간대를 포함한다. 열 시각보다 뒤여야 한다")
        val finishAt: OffsetDateTime?,
    ) {
        fun toCommand(userId: UUID, classroomId: Long, lessonNumber: Int) = LessonOpeningCommand.Schedule(
            userId = userId,
            classroomId = classroomId,
            lessonNumber = lessonNumber,
            openAt = openAt,
            finishAt = finishAt,
        )
    }

    @Schema(name = "LessonOpeningRequestDisclosure")
    data class Disclosure(
        @field:NotNull
        @get:JsonProperty("isClassAverageVisible")
        @field:Schema(description = "true면 학생 리포트에 반 평균을 보여 준다")
        val isClassAverageVisible: Boolean?,
        @field:NotNull
        @field:Schema(description = "IMMEDIATELY 푼 직후, AFTER_FINISH 마감 후, NEVER 공개 안 함")
        val answerReveal: AnswerReveal?,
    ) {
        fun toCommand(userId: UUID, classroomId: Long, lessonNumber: Int) = LessonOpeningCommand.ChangeDisclosure(
            userId = userId,
            classroomId = classroomId,
            lessonNumber = lessonNumber,
            isClassAverageVisible = requireNotNull(isClassAverageVisible),
            answerReveal = requireNotNull(answerReveal),
        )
    }
}
