package com.romafrihet.server.school.rqrs

import com.romafrihet.server.school.command.SchoolCommand
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

class SchoolRequest private constructor() {
    @Schema(name = "SchoolRequestQuery")
    data class Query(
        @field:Size(max = 100)
        @field:Schema(description = "학교 이름 일부. 두 글자보다 짧으면 빈 목록입니다")
        val keyword: String? = null,
    ) {
        fun normalizedKeyword(): String = keyword?.trim().orEmpty()
    }

    @Schema(name = "SchoolRequestRegister")
    data class Register(
        @field:NotBlank
        @field:Pattern(regexp = "^[A-Z0-9]{1,10}$")
        @field:Schema(description = "검색 결과의 officeCode (시도교육청 코드)", example = "J10")
        val officeCode: String?,
        @field:NotBlank
        @field:Pattern(regexp = "^[0-9]{1,10}$")
        @field:Schema(description = "검색 결과의 schoolCode (표준 학교코드)", example = "7679399")
        val schoolCode: String?,
    ) {
        fun toCommand() = SchoolCommand.Register(
            officeCode = requireNotNull(officeCode),
            schoolCode = requireNotNull(schoolCode),
        )
    }
}
