package com.romafrihet.server.lesson

import com.romafrihet.server.classroom.Classroom
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ScheduledOpenLessonReaderTest {
    private val applier = mockk<LessonScheduleApplier>(relaxed = true)
    private val repository = mockk<LessonOpeningRepository>()
    private val reader = ScheduledOpenLessonReader(applier, repository)

    @Test
    fun `예약을 먼저 반영하고 반마다 열린 차시 번호를 돌려준다`() {
        val ids = listOf(1L, 2L, 3L)
        every { repository.findAllByClassroomIdInAndClosedAtIsNull(ids) } returns
            listOf(opening(1L, 3), opening(3L, 1))

        val result = reader.findOpenLessonNumbers(ids)

        assertThat(result).isEqualTo(mapOf(1L to 3, 3L to 1))
        verifyOrder {
            applier.applyDue(ids)
            repository.findAllByClassroomIdInAndClosedAtIsNull(ids)
        }
        verify(exactly = 1) { applier.applyDue(ids) }
        verify(exactly = 1) { repository.findAllByClassroomIdInAndClosedAtIsNull(ids) }
    }

    @Test
    fun `반이 없으면 열린 차시를 찾지 않는다`() {
        val result = reader.findOpenLessonNumbers(emptyList())

        assertThat(result).isEmpty()
        verify(exactly = 0) { applier.applyDue(any()) }
        verify(exactly = 0) { repository.findAllByClassroomIdInAndClosedAtIsNull(any()) }
    }

    private fun opening(classroomId: Long, lessonNumber: Int): LessonOpening {
        val classroom = mockk<Classroom> { every { id } returns classroomId }
        return mockk {
            every { this@mockk.classroom } returns classroom
            every { this@mockk.lessonNumber } returns lessonNumber
        }
    }
}
