package com.romafrihet.server.school

import com.ninjasquad.springmockk.MockkBean
import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.school.command.SchoolCommand
import io.mockk.every
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.time.LocalDateTime
import java.util.UUID
import kotlin.random.Random

/** SchoolFlowTest와 같은 컨텍스트(같은 DB)를 쓴다. 동기화 기록은 테스트마다 지운다. */
class SchoolSyncFlowTest : TeacherFlowFixture() {
    @Autowired
    private lateinit var schoolSyncService: SchoolSyncService

    @Autowired
    private lateinit var schoolService: SchoolService

    @Autowired
    private lateinit var schoolSyncRunRepository: SchoolSyncRunRepository

    @MockkBean
    private lateinit var neisSchoolClient: NeisSchoolClient

    private val adminId = UUID.randomUUID()

    @BeforeEach
    @AfterEach
    fun clearSyncRuns() = schoolSyncRunRepository.deleteAll()

    @Test
    fun `동기화하면 새 학교를 저장하고 기존 학교는 id를 그대로 두고 값만 고친다`() {
        val fresh = neis("동기화초등학교", SchoolKind.ELEMENTARY)
        every { neisSchoolClient.fetchAll() } returns listOf(dawon.copy(address = "새 주소"), fresh)

        val result = sync()

        assertThat(result.status).isEqualTo(SchoolSyncStatus.SUCCEEDED)
        assertThat(result.fetchedCount).isEqualTo(2)
        assertThat(result.createdCount).isEqualTo(1)
        val saved = requireNotNull(schoolRepository.findByOfficeCodeAndSchoolCode("J10", "7679399"))
        assertThat(saved.id).isEqualTo(schoolId)
        assertThat(saved.address).isEqualTo("새 주소")
        val created = requireNotNull(schoolRepository.findByOfficeCodeAndSchoolCode(fresh.officeCode, fresh.schoolCode))
        assertThat(created.kind).isEqualTo(SchoolKind.ELEMENTARY)
        assertThat(created.isClosed).isFalse()
    }

    @Test
    fun `빠진 학교는 폐교로 표시해 검색에서 숨기고 다시 나오면 되살린다`() {
        val gone = schoolRepository.save(School.create(neis("사라질중학교"), LocalDateTime.now().minusDays(1)))
        // 다른 테스트가 남긴 학교는 그대로 받아, 이번에 빠지는 학교가 하나뿐이게 한다.
        val others = schoolRepository.findAll().filter { !it.isClosed && it.id != gone.id }.map(::neisOf)
        every { neisSchoolClient.fetchAll() } returns others

        val result = sync()

        assertThat(result.closedCount).isEqualTo(1)
        assertThat(schoolRepository.findById(requireNotNull(gone.id)).orElseThrow().isClosed).isTrue()
        assertThat(schoolService.search("사라질중", false)).isEmpty()

        every { neisSchoolClient.fetchAll() } returns others + neisOf(gone)
        sync()

        assertThat(schoolService.search("사라질중", false).map { it.id }).containsExactly(gone.id)
    }

    @Test
    fun `한 번에 너무 많이 빠지면 폐교 표시를 건너뛴다`() {
        val many = (1..60).map { neis("많은중학교$it") }
        every { neisSchoolClient.fetchAll() } returns listOf(dawon) + many
        sync()
        every { neisSchoolClient.fetchAll() } returns listOf(dawon)

        val result = sync()

        assertThat(result.closedCount).isZero()
        assertThat(schoolService.search("많은중학교", false)).isNotEmpty()
    }

    @Test
    fun `검색은 이름이 같은 학교, 이름으로 시작하는 학교, 이름이 들어간 학교 순이다`() {
        val exact = neis("정렬중학교")
        val prefix = neis("정렬중학교분교")
        val contains = neis("가나정렬중학교")
        every { neisSchoolClient.fetchAll() } returns listOf(dawon, contains, prefix, exact)
        sync()

        assertThat(schoolService.search("정렬중학교", false).map { it.name })
            .containsExactly("정렬중학교", "정렬중학교분교", "가나정렬중학교")
    }

    @Test
    fun `동기화를 마친 뒤 검색은 NEIS를 부르지 않고 DB에서 찾는다`() {
        every { neisSchoolClient.fetchAll() } returns listOf(dawon)
        sync()

        val results = schoolService.search("다원", false)

        assertThat(results.map { it.id }).contains(schoolId)
        verify(exactly = 0) { neisSchoolClient.search(any()) }
    }

    @Test
    fun `NEIS에서 다 받지 못하면 실패로 남기고 아무것도 바꾸지 않는다`() {
        val kept = schoolRepository.save(School.create(neis("남을중학교"), LocalDateTime.now().minusDays(1)))
        every { neisSchoolClient.fetchAll() } throws BusinessException(ErrorCode.SCHOOL_PROVIDER_UNAVAILABLE)

        assertErrorCode(ErrorCode.SCHOOL_PROVIDER_UNAVAILABLE) { sync() }

        val latest = requireNotNull(schoolSyncService.findLatest())
        assertThat(latest.status).isEqualTo(SchoolSyncStatus.FAILED)
        assertThat(latest.errorMessage).isNotBlank()
        assertThat(schoolRepository.findById(requireNotNull(kept.id)).orElseThrow().isClosed).isFalse()
    }

    @Test
    fun `동기화를 마친 뒤 고르기에 DB에 없는 코드가 오면 NEIS를 부르지 않고 404다`() {
        every { neisSchoolClient.fetchAll() } returns listOf(dawon)
        sync()

        assertErrorCode(ErrorCode.NOT_FOUND) { schoolService.register(SchoolCommand.Register("B10", "1234567")) }
        assertThat(schoolService.register(SchoolCommand.Register("J10", "7679399")).id).isEqualTo(schoolId)
        verify(exactly = 0) { neisSchoolClient.find(any(), any()) }
    }

    @Test
    fun `폐교한 학교도 로그인 화면에서는 찾는다`() {
        val gone = schoolRepository.save(School.create(neis("폐교로그인중학교"), LocalDateTime.now().minusDays(1)))
        val others = schoolRepository.findAll().filter { !it.isClosed && it.id != gone.id }.map(::neisOf)
        every { neisSchoolClient.fetchAll() } returns others
        sync()

        assertThat(schoolService.search("폐교로그인중", false)).isEmpty()
        val found = schoolService.search("폐교로그인중", true).single()
        assertThat(found.id).isEqualTo(gone.id)
        assertThat(found.isClosed).isTrue()
    }

    @Test
    fun `돌고 있는 동기화가 있으면 NEIS를 받기 전에 막고, 오래된 것은 실패로 정리한다`() {
        schoolSyncRunRepository.save(
            SchoolSyncRun.start(SchoolCommand.Sync(SchoolSyncTrigger.ADMIN, adminId), LocalDateTime.now()),
        )

        assertErrorCode(ErrorCode.SCHOOL_SYNC_IN_PROGRESS) { sync() }
        verify(exactly = 0) { neisSchoolClient.fetchAll() }
        assertThat(requireNotNull(schoolSyncService.findLatest()).status).isEqualTo(SchoolSyncStatus.RUNNING)

        schoolSyncRunRepository.deleteAll()
        val stale =
            schoolSyncRunRepository.save(
                SchoolSyncRun.start(
                    SchoolCommand.Sync(SchoolSyncTrigger.ADMIN, adminId),
                    LocalDateTime.now().minusHours(1),
                ),
            )
        every { neisSchoolClient.fetchAll() } returns listOf(dawon)

        assertThat(sync().status).isEqualTo(SchoolSyncStatus.SUCCEEDED)
        assertThat(schoolSyncRunRepository.findById(requireNotNull(stale.id)).orElseThrow().status)
            .isEqualTo(SchoolSyncStatus.FAILED)
    }

    @Test
    fun `스케줄러 토큰을 설정하지 않았으면 스케줄러 경로는 막힌다`() {
        assertErrorCode(ErrorCode.FORBIDDEN) { schoolSyncService.syncByScheduler("anything") }
        assertErrorCode(ErrorCode.FORBIDDEN) { schoolSyncService.syncByScheduler(null) }
        verify(exactly = 0) { neisSchoolClient.fetchAll() }
    }

    private fun sync() = schoolSyncService.sync(SchoolCommand.Sync(SchoolSyncTrigger.ADMIN, adminId))

    private val dawon =
        NeisSchool("J10", "경기도교육청", "7679399", "다원중학교", SchoolKind.MIDDLE, "경기도", "경기도 화성시 동탄순환대로 754-12")

    private fun neis(name: String, kind: SchoolKind = SchoolKind.MIDDLE) = NeisSchool(
        officeCode = "C10",
        officeName = "부산광역시교육청",
        schoolCode = Random.nextInt(1_000_000, 9_999_999).toString(),
        name = name,
        kind = kind,
        region = "부산광역시",
        address = null,
    )

    private fun neisOf(school: School) = NeisSchool(
        officeCode = school.officeCode,
        officeName = school.officeName,
        schoolCode = school.schoolCode,
        name = school.name,
        kind = school.kind,
        region = school.region,
        address = school.address,
    )
}
