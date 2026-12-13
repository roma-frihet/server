package com.romafrihet.server.report

import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.lesson.AnswerReveal
import com.romafrihet.server.lesson.AttemptPhase
import com.romafrihet.server.lesson.QuestionResult
import com.romafrihet.server.lesson.command.LessonOpeningCommand
import com.romafrihet.server.report.command.ReportCommand
import com.romafrihet.server.report.rqrs.StudentReportResponse
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.util.UUID

class StudentReportFlowTest : TeacherFlowFixture() {
    @Autowired
    private lateinit var studentReportService: StudentReportService

    @Autowired
    private lateinit var reportService: ReportService

    @Test
    fun `리포트는 차시별 내 점수와 반 평균을 함께 내린다`() {
        val classroomId = joinedClassroom()
        val first = createQuestion(lessonNumber = 1)
        openLesson(classroomId, 1)
        submit(classroomId, studentId, first, correct = true)
        changeDisclosure(classroomId, 1, isClassAverageVisible = true, answerReveal = AnswerReveal.IMMEDIATELY)

        val report = studentReportService.findReport(command(classroomId))

        assertThat(report.classNo).isEqualTo(1)
        assertThat(report.subjectName).isEqualTo("과학")
        assertThat(report.scores.single().correctCount).isEqualTo(1)
        assertThat(report.scores.single().classAverageCorrect).isEqualTo(1.0)
        assertThat(report.scores.single().isClassAverageVisible).isTrue()
        assertThat(report.latestScore?.lessonNumber).isEqualTo(1)
        assertThat(report.totalCorrectCount).isEqualTo(1)
    }

    @Test
    fun `정답 공개 전인 차시는 내 점수를 숨기고 합계에서 뺀다`() {
        val classroomId = joinedClassroom()
        val question = createQuestion(lessonNumber = 1)
        openLesson(classroomId, 1)
        submit(classroomId, studentId, question, correct = true)

        val report = studentReportService.findReport(command(classroomId))

        assertThat(report.scores.single().correctCount).isNull()
        assertThat(report.scores.single().isScoreVisible).isFalse()
        assertThat(report.latestScore?.correctCount).isNull()
        assertThat(report.latestScore?.isScoreVisible).isFalse()
        assertThat(report.totalCorrectCount).isZero()
        assertThat(report.totalQuestionCount).isZero()
    }

    @Test
    fun `마감하면 내 점수가 보인다`() {
        val classroomId = joinedClassroom()
        val question = createQuestion(lessonNumber = 1)
        openLesson(classroomId, 1)
        submit(classroomId, studentId, question, correct = true)
        finishLesson(classroomId, 1)

        val report = studentReportService.findReport(command(classroomId))

        assertThat(report.scores.single().correctCount).isEqualTo(1)
        assertThat(report.scores.single().isScoreVisible).isTrue()
        assertThat(report.totalCorrectCount).isEqualTo(1)
        assertThat(report.totalQuestionCount).isEqualTo(1)
    }

    @Test
    fun `NEVER여도 마감 뒤 내 점수는 보인다`() {
        val classroomId = joinedClassroom()
        val question = createQuestion(lessonNumber = 1)
        openLesson(classroomId, 1)
        changeDisclosure(classroomId, 1, answerReveal = AnswerReveal.NEVER)
        submit(classroomId, studentId, question, correct = true)
        finishLesson(classroomId, 1)

        val score = studentReportService.findReport(command(classroomId)).scores.single()

        assertThat(score.correctCount).isEqualTo(1)
        assertThat(score.isScoreVisible).isTrue()
    }

    @Test
    fun `IMMEDIATELY면 열린 차시의 내 점수가 바로 보인다`() {
        val classroomId = joinedClassroom()
        val question = createQuestion(lessonNumber = 1)
        openLesson(classroomId, 1)
        changeDisclosure(classroomId, 1, answerReveal = AnswerReveal.IMMEDIATELY)
        submit(classroomId, studentId, question, correct = true)

        val score = studentReportService.findReport(command(classroomId)).scores.single()

        assertThat(score.correctCount).isEqualTo(1)
        assertThat(score.isScoreVisible).isTrue()
    }

    @Test
    fun `점수가 보이는 차시에 응시하지 않으면 correctCount만 null이다`() {
        val classroomId = joinedClassroom()
        createQuestion(lessonNumber = 1)
        openLesson(classroomId, 1)
        changeDisclosure(classroomId, 1, answerReveal = AnswerReveal.IMMEDIATELY)

        val score = studentReportService.findReport(command(classroomId)).scores.single()

        assertThat(score.correctCount).isNull()
        assertThat(score.isScoreVisible).isTrue()
    }

    @Test
    fun `숨긴 차시와 보이는 차시가 섞이면 보이는 차시만 합계에 들어간다`() {
        val classroomId = joinedClassroom()
        val first = createQuestion(lessonNumber = 1)
        val second = createQuestion(lessonNumber = 2)
        openLesson(classroomId, 1)
        submit(classroomId, studentId, first, correct = true)
        finishLesson(classroomId, 1)
        openLesson(classroomId, 2)
        submit(classroomId, studentId, second, correct = true)

        val report = studentReportService.findReport(command(classroomId))

        assertThat(report.scores.map { it.isScoreVisible }).containsExactly(true, false)
        assertThat(report.totalCorrectCount).isEqualTo(1)
        assertThat(report.totalQuestionCount).isEqualTo(1)
    }

    @Test
    fun `지금 열린 차시와 내 응시 상태를 알려 준다`() {
        val classroomId = joinedClassroom()
        createQuestion(lessonNumber = 1)
        openLesson(classroomId, 1)

        val open = requireNotNull(studentReportService.findReport(command(classroomId)).openLesson)

        assertThat(open.lessonNumber).isEqualTo(1)
        assertThat(open.questionCount).isEqualTo(1)
        assertThat(open.totalTimeLimitSec).isEqualTo(30)
        assertThat(open.phase).isEqualTo(AttemptPhase.READY)
        assertThat(open.nextIndex).isZero()
    }

    @Test
    fun `마감한 차시에서 맞히지 못한 문제를 최근 차시부터 모아 준다`() {
        val classroomId = joinedClassroom()
        val wrong = createQuestion(lessonNumber = 1)
        openLesson(classroomId, 1)
        submit(classroomId, studentId, wrong, correct = false)
        openingService.finish(change(classroomId, 1))

        val questions = studentReportService.findWrongQuestions(command(classroomId))

        val only = questions.single()
        assertThat(only.lessonNumber).isEqualTo(1)
        assertThat(only.result).isEqualTo(QuestionResult.WRONG)
        assertThat(only.correctAnswer).isEqualTo("엽록체")
        assertThat(only.questionId).isEqualTo(wrong)
    }

    @Test
    fun `NEVER 차시의 틀린 문제는 정답과 해설 없이 남는다`() {
        val classroomId = joinedClassroom()
        val wrong = createQuestion(lessonNumber = 1)
        openLesson(classroomId, 1)
        submit(classroomId, studentId, wrong, correct = false)
        changeDisclosure(classroomId, 1, answerReveal = AnswerReveal.NEVER)
        finishLesson(classroomId, 1)

        val only = studentReportService.findWrongQuestions(command(classroomId)).single()
        val recent = studentReportService.findReport(command(classroomId)).recentWrongQuestions.single()

        listOf(only, recent).forEach {
            assertThat(it.questionId).isEqualTo(wrong)
            assertThat(it.result).isEqualTo(QuestionResult.WRONG)
            assertThat(it.correctAnswer).isNull()
            assertThat(it.explanation).isNull()
        }
    }

    /** 마감 전에는 정답을 공개하지 않으므로 틀린 문제도 내리지 않는다. */
    @Test
    fun `마감하지 않은 차시의 틀린 문제는 내리지 않는다`() {
        val classroomId = joinedClassroom()
        val wrong = createQuestion(lessonNumber = 1)
        openLesson(classroomId, 1)
        submit(classroomId, studentId, wrong, correct = false)

        assertThat(studentReportService.findWrongQuestions(command(classroomId))).isEmpty()
    }

    /** 반 평균은 주되 다른 학생이 누군지, 몇 점인지는 알려주지 않는다. */
    @Test
    fun `리포트에 다른 학생의 이름과 점수가 담기지 않는다`() {
        val classroomId = joinedClassroom()
        val other = UUID.randomUUID()
        request(classroomId, other, "김영희", "20102")
        val question = createQuestion(lessonNumber = 1)
        openLesson(classroomId, 1)
        submit(classroomId, studentId, question, correct = false)
        submit(classroomId, other, question, correct = true)
        changeDisclosure(classroomId, 1, isClassAverageVisible = true, answerReveal = AnswerReveal.IMMEDIATELY)

        val report = studentReportService.findReport(command(classroomId))
        val body = StudentReportResponse.Result.of(report).toString()

        assertThat(report.scores.single().correctCount).isZero()
        assertThat(report.scores.single().classAverageCorrect).isEqualTo(0.5)
        assertThat(report.scores.single().isClassAverageVisible).isTrue()
        assertThat(body).doesNotContain("김영희", "20102")
        assertThat(body).doesNotContain(other.toString())
    }

    @Test
    fun `공개하지 않은 차시는 반 평균을 내리지 않는다`() {
        val classroomId = joinedClassroom()
        val question = createQuestion(lessonNumber = 1)
        openLesson(classroomId, 1)
        submit(classroomId, studentId, question, correct = true)

        val report = studentReportService.findReport(command(classroomId))

        assertThat(report.scores.single().classAverageCorrect).isNull()
        assertThat(report.scores.single().isClassAverageVisible).isFalse()
        assertThat(report.latestScore?.classAverageCorrect).isNull()
        assertThat(report.latestScore?.isClassAverageVisible).isFalse()
    }

    @Test
    fun `공개를 끄면 반 평균이 다시 숨겨진다`() {
        val classroomId = joinedClassroom()
        val question = createQuestion(lessonNumber = 1)
        openLesson(classroomId, 1)
        submit(classroomId, studentId, question, correct = true)

        changeDisclosure(classroomId, 1, isClassAverageVisible = true)
        assertThat(studentReportService.findReport(command(classroomId)).latestScore?.classAverageCorrect)
            .isEqualTo(1.0)

        changeDisclosure(classroomId, 1, isClassAverageVisible = false)
        assertThat(studentReportService.findReport(command(classroomId)).latestScore?.classAverageCorrect).isNull()
    }

    @Test
    fun `공개했지만 응답한 학생이 없으면 평균은 null이고 공개 여부는 true다`() {
        val classroomId = joinedClassroom()
        createQuestion(lessonNumber = 1)
        openLesson(classroomId, 1)
        changeDisclosure(classroomId, 1, isClassAverageVisible = true)

        val score = studentReportService.findReport(command(classroomId)).scores.single()

        assertThat(score.classAverageCorrect).isNull()
        assertThat(score.isClassAverageVisible).isTrue()
    }

    @Test
    fun `마감한 차시도 공개하면 반 평균을 내린다`() {
        val classroomId = joinedClassroom()
        val question = createQuestion(lessonNumber = 1)
        openLesson(classroomId, 1)
        submit(classroomId, studentId, question, correct = true)
        finishLesson(classroomId, 1)
        changeDisclosure(classroomId, 1, isClassAverageVisible = true)

        val score = studentReportService.findReport(command(classroomId)).scores.single()

        assertThat(score.classAverageCorrect).isEqualTo(1.0)
        assertThat(score.isClassAverageVisible).isTrue()
    }

    @Test
    fun `비공개여도 교사 화면의 반 평균은 그대로다`() {
        val classroomId = joinedClassroom()
        val question = createQuestion(lessonNumber = 1)
        openLesson(classroomId, 1)
        submit(classroomId, studentId, question, correct = true)
        val membershipId =
            requireNotNull(membershipRepository.findAllByClassroomIdOrderByIdAsc(classroomId).single().id)

        val students = reportService.findStudents(ReportCommand.Students(teacherId, classroomId, ""))
        val detail = reportService.findStudentDetail(ReportCommand.StudentDetail(teacherId, classroomId, membershipId))

        assertThat(students.latestAverageCorrect).isEqualTo(1.0)
        assertThat(detail.scores.single().classAverageCorrect).isEqualTo(1.0)
    }

    @Test
    fun `연결되지 않은 반의 리포트는 볼 수 없다`() {
        val classroomId = joinedClassroom()

        assertErrorCode(ErrorCode.FORBIDDEN) {
            studentReportService.findReport(ReportCommand.StudentReport(UUID.randomUUID(), classroomId))
        }
    }

    private fun command(classroomId: Long) = ReportCommand.StudentReport(studentId, classroomId)

    private fun change(classroomId: Long, lessonNumber: Int) =
        LessonOpeningCommand.Change(teacherId, classroomId, lessonNumber)
}
