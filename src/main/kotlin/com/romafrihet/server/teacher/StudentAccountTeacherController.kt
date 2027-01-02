package com.romafrihet.server.teacher

import com.romafrihet.server.common.web.ApiPaths
import com.romafrihet.server.common.web.BaseController
import com.romafrihet.server.teacher.command.StudentAccountCommand
import com.romafrihet.server.teacher.rqrs.StudentAccountRequest
import com.romafrihet.server.teacher.rqrs.StudentAccountResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "교사 - 학생 계정")
@RestController
@RequestMapping("${ApiPaths.TEACHER_V1}/classrooms/{classroomId}/student-accounts")
class StudentAccountTeacherController(
    private val studentAccountService: StudentAccountService,
    private val studentAccountDeletionService: StudentAccountDeletionService,
) : BaseController {
    /** 일부 행만 성공할 수 있는 처리 결과라 201이 아니라 200이다. */
    @Operation(
        operationId = "createStudentAccounts",
        summary = "학생 계정 일괄 생성",
        description = "동의를 확인한 학생의 계정을 한 번에 20명까지 만들어 이 반에 넣습니다. " +
            "비밀번호는 이 응답에만 담기고 다시 조회할 수 없습니다. " +
            "만들지 못한 학생은 failed에 담기므로 원인을 고친 뒤 그 학생만 다시 보냅니다. " +
            "생성이 30초를 넘으면 남은 학생은 AU003입니다. 오류 응답이면 만들어진 학생이 없지만, " +
            "저장 직후 DB 연결이 끊긴 드문 경우에는 저장돼 있을 수 있습니다. " +
            "5xx 오류이거나 응답을 받지 못했으면 다시 보내기 전에 반 학생 목록을 확인합니다.",
    )
    @PostMapping
    fun create(
        @PathVariable classroomId: Long,
        @Valid @RequestBody request: StudentAccountRequest.Create,
    ): StudentAccountResponse.Creation = StudentAccountResponse.Creation.of(
        studentAccountService.create(request.toCommand(getUserId(), classroomId)),
    )

    @Operation(
        operationId = "deleteStudentAccount",
        summary = "학생 계정 삭제",
        description = "직접 만든 학생 계정을 지웁니다. 로그인 계정과 가입 정보, 모든 반의 연결과 푼 기록이 함께 사라지고 " +
            "되돌릴 수 없습니다. 다른 교사의 반에도 있는 학생은 지울 수 없습니다. 실패하면 다시 요청하면 됩니다.",
    )
    @DeleteMapping("/{membershipId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun delete(@PathVariable classroomId: Long, @PathVariable membershipId: Long) =
        studentAccountDeletionService.delete(StudentAccountCommand.Delete(getUserId(), classroomId, membershipId))
}
