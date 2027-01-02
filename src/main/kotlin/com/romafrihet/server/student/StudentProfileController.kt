package com.romafrihet.server.student

import com.romafrihet.server.common.web.ApiPaths
import com.romafrihet.server.common.web.BaseController
import com.romafrihet.server.student.rqrs.StudentLoginIdRequest
import com.romafrihet.server.student.rqrs.StudentPasswordRequest
import com.romafrihet.server.student.rqrs.StudentProfileRequest
import com.romafrihet.server.student.rqrs.StudentProfileResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "학생 - 가입 정보")
@RestController
@RequestMapping("${ApiPaths.API_V1}/student-profiles")
class StudentProfileController(
    private val studentProfileService: StudentProfileService,
    private val studentPasswordService: StudentPasswordService,
    private val studentLoginIdService: StudentLoginIdService,
) : BaseController {
    @Operation(
        operationId = "createStudentProfile",
        summary = "학생 가입 정보 저장",
        description = "Supabase 가입 직후 학교, 학번, 이름을 저장합니다. 가입에 쓴 계정이 학생 아이디 형식이어야 합니다. " +
            "만 14세 이상 확인이 필요하고, 초등학생과 중학교 1·2학년은 가입할 수 없습니다.",
    )
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create(@Valid @RequestBody request: StudentProfileRequest.Create): StudentProfileResponse.Result =
        StudentProfileResponse.Result.of(
            studentProfileService.create(request.toCommand(getUserId(), getEmailOrNull())),
        )

    @Operation(
        operationId = "findMyStudentProfile",
        summary = "내 가입 정보",
    )
    @AllowedBeforePasswordChange
    @GetMapping("/me")
    fun findMine(): StudentProfileResponse.Mine =
        StudentProfileResponse.Mine.of(studentProfileService.find(getUserId()))

    @Operation(
        operationId = "updateMyStudentProfile",
        summary = "내 학년 반 번호 수정",
        description = "새 학년도에 학년·반·번호가 바뀌면 고칩니다. 이미 합류한 반의 번호는 바뀌지 않습니다. " +
            "스스로 가입한 학생은 가입할 수 없는 학년으로 바꿀 수 없습니다.",
    )
    @PatchMapping("/me")
    fun update(@Valid @RequestBody request: StudentProfileRequest.Update): StudentProfileResponse.Result =
        StudentProfileResponse.Result.of(studentProfileService.update(request.toCommand(getUserId())))

    @Operation(
        operationId = "changeMyLoginId",
        summary = "내 아이디 변경",
        description = "다음 로그인부터 새 아이디를 씁니다. 비밀번호와 고유 코드, 합류한 반은 그대로입니다. " +
            "이미 쓰는 아이디면 SP005입니다.",
    )
    @AllowedBeforePasswordChange
    @PatchMapping("/me/login-id")
    fun changeLoginId(@Valid @RequestBody request: StudentLoginIdRequest.Change): StudentProfileResponse.Result =
        StudentProfileResponse.Result.of(studentLoginIdService.change(request.toCommand(getUserId())))

    @Operation(
        operationId = "changeMyPassword",
        summary = "내 비밀번호 변경",
        description = "교사가 만들었거나 초기화한 임시 비밀번호 상태를 풉니다. " +
            "바꾸면 지금 세션을 갱신할 수 없으므로 새 비밀번호로 다시 로그인합니다.",
    )
    @AllowedBeforePasswordChange
    @PutMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun changePassword(@Valid @RequestBody request: StudentPasswordRequest.Change) =
        studentPasswordService.change(request.toCommand(getUserId()))
}
