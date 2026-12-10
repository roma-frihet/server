package com.romafrihet.server.admin

import com.romafrihet.server.admin.rqrs.AdminRequest
import com.romafrihet.server.admin.rqrs.AdminResponse
import com.romafrihet.server.common.web.ApiPaths
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springdoc.core.annotations.ParameterObject
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "관리자 - 학교 목록")
@RestController
@RequestMapping("${ApiPaths.ADMIN_V1}/schools")
class SchoolAdminController(private val schoolAdminService: SchoolAdminService) {
    @Operation(
        operationId = "findAdminSchools",
        summary = "학교 목록",
        description = "동기화한 전국 학교를 이름, 지역 순으로 내립니다. 학교마다 교사와 학생 수가 붙습니다.",
    )
    @GetMapping
    fun findAll(@Valid @ParameterObject query: AdminRequest.SchoolQuery): AdminResponse.SchoolResultPage =
        AdminResponse.SchoolResultPage.of(schoolAdminService.findAll(query.toCommand()))

    @Operation(
        operationId = "findAdminSchoolRegions",
        summary = "학교 지역 목록",
        description = "학교 목록의 region 거르기에 쓰는 시도 목록입니다.",
    )
    @GetMapping("/regions")
    fun findRegions(): List<String> = schoolAdminService.findRegions()
}
