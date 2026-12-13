package com.romafrihet.server.lesson

import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.lesson.command.LessonOpeningCommand
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID

class DisclosureFlowTest : TeacherFlowFixture() {
    @Autowired
    private lateinit var lessonOpeningRepository: LessonOpeningRepository

    @Test
    fun `새로 연 차시는 반 평균 비공개, 정답은 마감 후 공개다`() {
        val classroomId = openedClassroom()

        assertDisclosure(classroomId, false, AnswerReveal.AFTER_FINISH)
    }

    @Test
    fun `공개 설정을 바꾸고 되돌릴 수 있다`() {
        val classroomId = openedClassroom()

        changeDisclosure(classroomId, 1, isClassAverageVisible = true, answerReveal = AnswerReveal.IMMEDIATELY)
        assertDisclosure(classroomId, true, AnswerReveal.IMMEDIATELY)

        changeDisclosure(classroomId, 1, isClassAverageVisible = false, answerReveal = AnswerReveal.NEVER)
        assertDisclosure(classroomId, false, AnswerReveal.NEVER)
    }

    @Test
    fun `닫고 다시 열거나 마감해도 공개 설정이 유지된다`() {
        val classroomId = openedClassroom()
        changeDisclosure(classroomId, 1, isClassAverageVisible = true, answerReveal = AnswerReveal.NEVER)

        closeLesson(classroomId, 1)
        assertDisclosure(classroomId, true, AnswerReveal.NEVER)
        openLesson(classroomId, 1)
        assertDisclosure(classroomId, true, AnswerReveal.NEVER)
        finishLesson(classroomId, 1)
        assertDisclosure(classroomId, true, AnswerReveal.NEVER)
    }

    @Test
    fun `닫은 차시와 마감한 차시도 설정을 바꿀 수 있다`() {
        val classroomId = openedClassroom()

        closeLesson(classroomId, 1)
        changeDisclosure(classroomId, 1, isClassAverageVisible = true, answerReveal = AnswerReveal.IMMEDIATELY)
        assertDisclosure(classroomId, true, AnswerReveal.IMMEDIATELY)

        finishLesson(classroomId, 1)
        changeDisclosure(classroomId, 1, isClassAverageVisible = false, answerReveal = AnswerReveal.NEVER)
        assertDisclosure(classroomId, false, AnswerReveal.NEVER)
    }

    @Test
    fun `연 적 없는 차시는 LS025로 거절한다`() {
        val classroomId = createClassroom()
        createQuestion(lessonNumber = 1)

        assertErrorCode(ErrorCode.LESSON_NEVER_OPENED) {
            changeDisclosure(classroomId, 1, isClassAverageVisible = true)
        }
    }

    @Test
    fun `다른 교사의 반은 설정할 수 없다`() {
        val classroomId = openedClassroom()

        assertErrorCode(ErrorCode.NOT_FOUND) {
            openingService.changeDisclosure(
                LessonOpeningCommand.ChangeDisclosure(UUID.randomUUID(), classroomId, 1, true, AnswerReveal.NEVER),
            )
        }
        assertDisclosure(classroomId, false, AnswerReveal.AFTER_FINISH)
    }

    private fun openedClassroom(): Long {
        val classroomId = createClassroom()
        createQuestion(lessonNumber = 1)
        openLesson(classroomId, 1)
        return classroomId
    }

    private fun openingOf(classroomId: Long, lessonNumber: Int) =
        requireNotNull(lessonOpeningRepository.findByClassroomIdAndLessonNumber(classroomId, lessonNumber))

    private fun assertDisclosure(classroomId: Long, isClassAverageVisible: Boolean, answerReveal: AnswerReveal) {
        val opening = openingOf(classroomId, 1)
        assertThat(opening.isClassAverageVisible).isEqualTo(isClassAverageVisible)
        assertThat(opening.answerReveal).isEqualTo(answerReveal)
    }
}
