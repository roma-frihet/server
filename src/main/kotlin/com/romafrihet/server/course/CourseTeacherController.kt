package com.romafrihet.server.course

import com.romafrihet.server.common.web.ApiPaths
import com.romafrihet.server.common.web.BaseController
import com.romafrihet.server.course.rqrs.CourseRequest
import com.romafrihet.server.course.rqrs.CourseResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@Tag(name = "교사 - 수업")
@RestController
@RequestMapping("${ApiPaths.TEACHER_V1}/courses")
class CourseTeacherController(private val courseService: CourseService) : BaseController {
    @Operation(
        operationId = "createCourse",
        summary = "수업 생성",
        description = "같은 과목이라도 학년도나 학년이 다르면 다른 수업입니다. " +
            "schoolYear를 비우면 서울 기준 오늘의 학년도(3월 시작)입니다.",
    )
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun create(@Valid @RequestBody request: CourseRequest.Create): CourseResponse.Result =
        CourseResponse.Result.of(courseService.create(request.toCommand(getUserId())))

    @Operation(
        operationId = "updateCourse",
        summary = "수업 학년도 수정",
        description = "같은 학년도에 같은 학년과 과목의 수업이 이미 있으면 CO001입니다.",
    )
    @PatchMapping("/{courseId}")
    fun update(
        @PathVariable courseId: Long,
        @Valid @RequestBody request: CourseRequest.Update,
    ): CourseResponse.Result = CourseResponse.Result.of(courseService.update(request.toCommand(getUserId(), courseId)))

    @Operation(
        operationId = "findCourses",
        summary = "내 수업 목록",
    )
    @GetMapping
    fun findAll(): List<CourseResponse.Result> = courseService.findAll(getUserId()).map(CourseResponse.Result::of)
}
