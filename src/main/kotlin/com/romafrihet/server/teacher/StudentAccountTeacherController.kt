package com.romafrihet.server.teacher

import com.romafrihet.server.common.web.ApiPaths
import com.romafrihet.server.common.web.BaseController
import com.romafrihet.server.teacher.rqrs.StudentAccountRequest
import com.romafrihet.server.teacher.rqrs.StudentAccountResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "교사 - 학생 계정")
@RestController
@RequestMapping("${ApiPaths.TEACHER_V1}/classrooms/{classroomId}/student-accounts")
class StudentAccountTeacherController(private val studentAccountService: StudentAccountService) : BaseController {
    /** 일부 행만 성공할 수 있는 처리 결과라 201이 아니라 200이다. */
    @Operation(
        operationId = "createStudentAccounts",
        summary = "학생 계정 일괄 생성",
        description = "동의를 확인한 학생의 계정을 한 번에 20명까지 만들어 이 반에 넣습니다. " +
            "비밀번호는 이 응답에만 담기고 다시 조회할 수 없습니다. " +
            "만들지 못한 학생은 failed에 담기므로 그 학생만 다시 보내면 됩니다. " +
            "오류 응답이면 만들어진 학생이 없습니다.",
    )
    @PostMapping
    fun create(
        @PathVariable classroomId: Long,
        @Valid @RequestBody request: StudentAccountRequest.Create,
    ): StudentAccountResponse.Creation = StudentAccountResponse.Creation.of(
        studentAccountService.create(request.toCommand(getUserId(), classroomId)),
    )
}
