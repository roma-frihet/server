package com.romafrihet.server.student.rqrs

import com.romafrihet.server.student.StudentLoginEmailPolicy
import com.romafrihet.server.student.command.StudentLoginIdCommand
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import java.util.UUID

class StudentLoginIdRequest private constructor() {
    @Schema(name = "StudentLoginIdRequestChange")
    data class Change(
        @field:Schema(description = "영문 소문자로 시작하는 4~20자의 영문 소문자, 숫자, 밑줄")
        @field:NotNull
        @field:Pattern(
            regexp = StudentLoginEmailPolicy.LOGIN_ID_PATTERN,
            message = "영문 소문자로 시작하는 4~20자의 영문 소문자, 숫자, 밑줄이어야 합니다.",
        )
        val loginId: String?,
    ) {
        fun toCommand(userId: UUID) = StudentLoginIdCommand.Change(userId = userId, loginId = requireNotNull(loginId))
    }
}
