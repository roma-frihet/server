package com.romafrihet.server.lesson

import com.romafrihet.server.classroom.OpenLessonReader
import org.springframework.stereotype.Component

/** 예약 반영이 쓰기이므로 호출 측 트랜잭션은 readOnly가 아니어야 한다. */
@Component
class ScheduledOpenLessonReader(
    private val lessonScheduleApplier: LessonScheduleApplier,
    private val lessonOpeningRepository: LessonOpeningRepository,
) : OpenLessonReader {
    override fun findOpenLessonNumbers(classroomIds: Collection<Long>): Map<Long, Int> {
        if (classroomIds.isEmpty()) return emptyMap()
        lessonScheduleApplier.applyDue(classroomIds)
        return lessonOpeningRepository
            .findAllByClassroomIdInAndClosedAtIsNull(classroomIds)
            .associate { requireNotNull(it.classroom.id) to it.lessonNumber }
    }
}
