package com.romafrihet.server.school

import com.romafrihet.server.common.web.ApiPaths
import com.romafrihet.server.school.rqrs.SchoolRequest
import com.romafrihet.server.school.rqrs.SchoolResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springdoc.core.annotations.ParameterObject
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "학교")
@RestController
@RequestMapping(ApiPaths.SCHOOLS_V1)
class SchoolController(private val schoolService: SchoolService) {
    @Operation(
        operationId = "findSchools",
        summary = "학교 검색",
        description =
        "가입 전에 쓰므로 인증 없이 호출합니다. NEIS 학교기본정보에서 찾아 최대 20개를 내립니다. " +
            "같은 이름의 학교가 여러 개일 수 있으니 region과 address를 함께 보여 주세요. " +
            "폐교 표시된 학교는 빠집니다. 로그인 화면은 includeClosed=true로 폐교한 학교도 찾습니다.",
    )
    @GetMapping
    fun findAll(@Valid @ParameterObject query: SchoolRequest.Query): List<SchoolResponse.SearchResult> =
        schoolService.search(
            query.normalizedKeyword(),
            query.includeClosed ?: false,
        ).map(SchoolResponse.SearchResult::of)

    @Operation(
        operationId = "registerSchool",
        summary = "학교 고르기",
        description =
        "검색 결과에서 학교를 고르면 부릅니다. 인증 없이 호출합니다. 처음 고른 학교면 NEIS로 확인해 저장하고, " +
            "이미 있으면 그 학교를 돌려줍니다. 받은 id로 학생 로그인 이메일을 만들고 가입 정보를 저장합니다.",
    )
    @PostMapping
    fun register(@Valid @RequestBody request: SchoolRequest.Register): SchoolResponse.Result =
        SchoolResponse.Result.of(schoolService.register(request.toCommand()))
}
