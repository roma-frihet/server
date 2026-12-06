package com.romafrihet.server.school

import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.school.command.SchoolCommand
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Clock

/** 토큰은 설정 값이라 DB 없이 본다. 맞으면 동기화로 넘어가고, 틀리면 NEIS를 부르기 전에 막는다. */
class SchoolSyncTokenTest {
    private val neisSchoolClient = mockk<NeisSchoolClient>()
    private val runRepository =
        mockk<SchoolSyncRunRepository> { every { save(any()) } answers { firstArg() } }
    private val service =
        SchoolSyncService(
            neisSchoolClient = neisSchoolClient,
            schoolSyncWriter = mockk(),
            schoolSyncRunRepository = runRepository,
            properties = SchoolSyncProperties(token = "secret-token"),
            clock = Clock.systemDefaultZone(),
            transactionManager = mockk(relaxed = true),
        )

    @Test
    fun `토큰이 틀리면 NEIS를 부르기 전에 막는다`() {
        assertThatThrownBy { service.syncByScheduler("secret-tokeN") }
            .isInstanceOfSatisfying(BusinessException::class.java) {
                assertThat(it.errorCode).isEqualTo(ErrorCode.FORBIDDEN)
            }
        verify(exactly = 0) { neisSchoolClient.fetchAll() }
    }

    @Test
    fun `토큰이 맞으면 스케줄러 동기화로 넘어간다`() {
        every { neisSchoolClient.fetchAll() } throws BusinessException(ErrorCode.SCHOOL_PROVIDER_UNAVAILABLE)

        assertThatThrownBy { service.syncByScheduler("secret-token") }
            .isInstanceOfSatisfying(BusinessException::class.java) {
                assertThat(it.errorCode).isEqualTo(ErrorCode.SCHOOL_PROVIDER_UNAVAILABLE)
            }
        verify(exactly = 1) { neisSchoolClient.fetchAll() }
        assertThat(SchoolCommand.Sync(SchoolSyncTrigger.SCHEDULER, null).requestedBy).isNull()
    }
}
