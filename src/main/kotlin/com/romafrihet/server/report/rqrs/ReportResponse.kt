package com.romafrihet.server.report.rqrs

import com.fasterxml.jackson.annotation.JsonProperty
import com.romafrihet.server.common.web.PageInfo
import com.romafrihet.server.lesson.LessonStatus
import com.romafrihet.server.lesson.QuestionResult
import com.romafrihet.server.report.StudentProgressStatus
import com.romafrihet.server.report.dto.ClassroomOpenLessonDto
import com.romafrihet.server.report.dto.ClassroomProgressDto
import com.romafrihet.server.report.dto.ClassroomSummaryDto
import com.romafrihet.server.report.dto.DashboardClassroomDto
import com.romafrihet.server.report.dto.DashboardDto
import com.romafrihet.server.report.dto.DashboardLessonDto
import com.romafrihet.server.report.dto.DashboardLessonStatusDto
import com.romafrihet.server.report.dto.DashboardSetupDto
import com.romafrihet.server.report.dto.LessonScoreDto
import com.romafrihet.server.report.dto.LiveLessonDto
import com.romafrihet.server.report.dto.StudentAnswerDto
import com.romafrihet.server.report.dto.StudentDetailDto
import com.romafrihet.server.report.dto.StudentLessonScoreDto
import com.romafrihet.server.report.dto.StudentProgressDto
import com.romafrihet.server.report.dto.WatchStudentDto
import io.swagger.v3.oas.annotations.media.Schema
import org.springframework.data.domain.Page

class ReportResponse private constructor() {
    @Schema(name = "ReportResponseScore")
    data class Score(
        val lessonNumber: Int,
        val correctCount: Int?,
        val questionCount: Int,
        val classAverageCorrect: Double?,
    ) {
        companion object {
            fun of(dto: LessonScoreDto) = Score(
                lessonNumber = dto.lessonNumber,
                correctCount = dto.correctCount,
                questionCount = dto.questionCount,
                classAverageCorrect = dto.classAverageCorrect,
            )
        }
    }

    @Schema(name = "ReportResponseStudent")
    data class Student(
        val membershipId: Long,
        val studentName: String,
        val studentNumber: String,
        val recentScores: List<Score>,
        val latestCorrectCount: Int?,
        val previousCorrectCount: Int?,
        val totalCorrectCount: Int,
        val totalQuestionCount: Int,
        val status: StudentProgressStatus,
        @field:Schema(description = "공개용 고유 코드. 가입 정보가 없으면 null", nullable = true)
        val studentCode: String?,
        @field:Schema(description = "내가 만든 계정의 아이디. 그 밖에는 null", nullable = true)
        val loginId: String?,
        @field:Schema(description = "선생님이 동의를 확인하고 만든 계정이면 true")
        @get:JsonProperty("isTeacherConfirmed")
        val isTeacherConfirmed: Boolean,
    ) {
        companion object {
            fun of(dto: StudentProgressDto) = Student(
                membershipId = dto.membershipId,
                studentName = dto.studentName,
                studentNumber = dto.studentNumber,
                recentScores = dto.recentScores.map(Score::of),
                latestCorrectCount = dto.latestCorrectCount,
                previousCorrectCount = dto.previousCorrectCount,
                totalCorrectCount = dto.totalCorrectCount,
                totalQuestionCount = dto.totalQuestionCount,
                status = dto.status,
                studentCode = dto.studentCode,
                loginId = dto.loginId,
                isTeacherConfirmed = dto.isTeacherConfirmed,
            )
        }
    }

    @Schema(name = "ReportResponseClassroom")
    data class Classroom(
        val classroomId: Long,
        val classNo: Int,
        val studentCount: Int,
        val latestLessonNumber: Int?,
        val latestQuestionCount: Int,
        val latestAverageCorrect: Double?,
        val latestResponseCount: Int,
        val watchStudentCount: Int,
        val students: List<Student>,
    ) {
        companion object {
            fun of(dto: ClassroomProgressDto) = Classroom(
                classroomId = dto.classroomId,
                classNo = dto.classNo,
                studentCount = dto.studentCount,
                latestLessonNumber = dto.latestLessonNumber,
                latestQuestionCount = dto.latestQuestionCount,
                latestAverageCorrect = dto.latestAverageCorrect,
                latestResponseCount = dto.latestResponseCount,
                watchStudentCount = dto.watchStudentCount,
                students = dto.students.map(Student::of),
            )
        }
    }

    @Schema(name = "ReportResponseClassroomOpenLesson")
    data class ClassroomOpenLesson(
        val lessonNumber: Int,
        val title: String,
        val questionCount: Int,
        val responseCount: Int,
    ) {
        companion object {
            fun of(dto: ClassroomOpenLessonDto) = ClassroomOpenLesson(
                lessonNumber = dto.lessonNumber,
                title = dto.title,
                questionCount = dto.questionCount,
                responseCount = dto.responseCount,
            )
        }
    }

    @Schema(name = "ReportResponseClassroomSummary")
    data class ClassroomSummary(
        val classroomId: Long,
        val courseId: Long,
        val schoolYear: Int,
        val grade: Int,
        val subjectName: String,
        val classNo: Int,
        val studentCount: Int,
        @field:Schema(description = "지금 열린 차시. 없으면 null")
        val openLesson: ClassroomOpenLesson?,
        val lastFinishedLessonNumber: Int?,
        val latestLessonNumber: Int?,
        val latestQuestionCount: Int,
        val latestAverageCorrect: Double?,
        val watchStudentCount: Int,
    ) {
        companion object {
            fun of(dto: ClassroomSummaryDto) = ClassroomSummary(
                classroomId = dto.classroomId,
                courseId = dto.courseId,
                schoolYear = dto.schoolYear,
                grade = dto.grade,
                subjectName = dto.subjectName,
                classNo = dto.classNo,
                studentCount = dto.studentCount,
                openLesson = dto.openLesson?.let(ClassroomOpenLesson::of),
                lastFinishedLessonNumber = dto.lastFinishedLessonNumber,
                latestLessonNumber = dto.latestLessonNumber,
                latestQuestionCount = dto.latestQuestionCount,
                latestAverageCorrect = dto.latestAverageCorrect,
                watchStudentCount = dto.watchStudentCount,
            )
        }
    }

    @Schema(name = "ReportResponseStudentScore")
    data class StudentScore(
        val classroomId: Long,
        val classNo: Int,
        val membershipId: Long,
        val studentName: String,
        val studentNumber: String,
        val lessonNumber: Int,
        val correctCount: Int?,
        val questionCount: Int?,
    ) {
        companion object {
            fun of(dto: StudentLessonScoreDto) = StudentScore(
                classroomId = dto.classroomId,
                classNo = dto.classNo,
                membershipId = dto.membershipId,
                studentName = dto.studentName,
                studentNumber = dto.studentNumber,
                lessonNumber = dto.lessonNumber,
                correctCount = dto.correctCount,
                questionCount = dto.questionCount,
            )
        }
    }

    @Schema(name = "ReportResponseScoreResultPage")
    data class ScoreResultPage(val content: List<StudentScore>, val pageInfo: PageInfo) {
        companion object {
            fun of(page: Page<StudentLessonScoreDto>) =
                ScoreResultPage(content = page.content.map(StudentScore::of), pageInfo = PageInfo.of(page))
        }
    }

    @Schema(name = "ReportResponseSetup")
    data class Setup(
        val hasClassroom: Boolean,
        val hasLesson: Boolean,
        val hasQuestion: Boolean,
        val hasOpenedLesson: Boolean,
    ) {
        companion object {
            fun of(dto: DashboardSetupDto) = Setup(
                hasClassroom = dto.hasClassroom,
                hasLesson = dto.hasLesson,
                hasQuestion = dto.hasQuestion,
                hasOpenedLesson = dto.hasOpenedLesson,
            )
        }
    }

    @Schema(name = "ReportResponseLiveLesson")
    data class LiveLesson(
        val classroomId: Long,
        val classNo: Int,
        val lessonNumber: Int,
        val lessonTitle: String,
        val responseCount: Int,
        val studentCount: Int,
        val averageCorrect: Double?,
        val questionCount: Int,
    ) {
        companion object {
            fun of(dto: LiveLessonDto) = LiveLesson(
                classroomId = dto.classroomId,
                classNo = dto.classNo,
                lessonNumber = dto.lessonNumber,
                lessonTitle = dto.lessonTitle,
                responseCount = dto.responseCount,
                studentCount = dto.studentCount,
                averageCorrect = dto.averageCorrect,
                questionCount = dto.questionCount,
            )
        }
    }

    @Schema(name = "ReportResponseLesson")
    data class Lesson(val lessonNumber: Int, val title: String) {
        companion object {
            fun of(dto: DashboardLessonDto) = Lesson(lessonNumber = dto.lessonNumber, title = dto.title)
        }
    }

    @Schema(name = "ReportResponseLessonStatus")
    data class ClassroomLessonStatus(val lessonNumber: Int, val status: LessonStatus) {
        companion object {
            fun of(dto: DashboardLessonStatusDto) =
                ClassroomLessonStatus(lessonNumber = dto.lessonNumber, status = dto.status)
        }
    }

    @Schema(name = "ReportResponseDashboardClassroom")
    data class DashboardClassroom(
        val classroomId: Long,
        val classNo: Int,
        val latestAverageCorrect: Double?,
        val latestQuestionCount: Int,
        val lessonStatuses: List<ClassroomLessonStatus>,
    ) {
        companion object {
            fun of(dto: DashboardClassroomDto) = DashboardClassroom(
                classroomId = dto.classroomId,
                classNo = dto.classNo,
                latestAverageCorrect = dto.latestAverageCorrect,
                latestQuestionCount = dto.latestQuestionCount,
                lessonStatuses = dto.lessonStatuses.map(ClassroomLessonStatus::of),
            )
        }
    }

    @Schema(name = "ReportResponseWatchStudent")
    data class WatchStudent(
        val classroomId: Long,
        val classNo: Int,
        val membershipId: Long,
        val studentName: String,
        val studentNumber: String,
        val previousCorrectCount: Int?,
        val latestCorrectCount: Int?,
    ) {
        companion object {
            fun of(dto: WatchStudentDto) = WatchStudent(
                classroomId = dto.classroomId,
                classNo = dto.classNo,
                membershipId = dto.membershipId,
                studentName = dto.studentName,
                studentNumber = dto.studentNumber,
                previousCorrectCount = dto.previousCorrectCount,
                latestCorrectCount = dto.latestCorrectCount,
            )
        }
    }

    @Schema(name = "ReportResponseDashboard")
    data class Dashboard(
        val classroomCount: Int,
        val openLessonCount: Int,
        val averageCorrect: Double?,
        val averageQuestionCount: Double?,
        val setup: Setup,
        val liveLessons: List<LiveLesson>,
        val lessons: List<Lesson>,
        val classrooms: List<DashboardClassroom>,
        val droppedStudents: List<WatchStudent>,
        val notRespondedStudents: List<WatchStudent>,
    ) {
        companion object {
            fun of(dto: DashboardDto) = Dashboard(
                classroomCount = dto.classroomCount,
                openLessonCount = dto.openLessonCount,
                averageCorrect = dto.averageCorrect,
                averageQuestionCount = dto.averageQuestionCount,
                setup = Setup.of(dto.setup),
                liveLessons = dto.liveLessons.map(LiveLesson::of),
                lessons = dto.lessons.map(Lesson::of),
                classrooms = dto.classrooms.map(DashboardClassroom::of),
                droppedStudents = dto.droppedStudents.map(WatchStudent::of),
                notRespondedStudents = dto.notRespondedStudents.map(WatchStudent::of),
            )
        }
    }

    /** 교사가 결과를 고칠 때 attemptAnswerId를 쓴다. */
    @Schema(name = "ReportResponseStudentAnswer")
    data class StudentAnswer(
        val attemptAnswerId: Long,
        val questionIndex: Int,
        val questionId: Long,
        val content: String?,
        val result: QuestionResult,
        @get:JsonProperty("isOverridden")
        val isOverridden: Boolean,
        val byTimeout: Boolean,
    ) {
        companion object {
            fun of(dto: StudentAnswerDto) = StudentAnswer(
                attemptAnswerId = dto.attemptAnswerId,
                questionIndex = dto.questionIndex,
                questionId = dto.questionId,
                content = dto.content,
                result = dto.result,
                isOverridden = dto.isOverridden,
                byTimeout = dto.byTimeout,
            )
        }
    }

    @Schema(name = "ReportResponseStudentDetail")
    data class StudentDetail(
        val membershipId: Long,
        val classroomId: Long,
        val classNo: Int,
        val studentName: String,
        val studentNumber: String,
        val scores: List<Score>,
        val totalCorrectCount: Int,
        val totalQuestionCount: Int,
        @Schema(nullable = true) val latestLessonNumber: Int?,
        val latestAnswers: List<StudentAnswer>,
    ) {
        companion object {
            fun of(dto: StudentDetailDto) = StudentDetail(
                membershipId = dto.membershipId,
                classroomId = dto.classroomId,
                classNo = dto.classNo,
                studentName = dto.studentName,
                studentNumber = dto.studentNumber,
                scores = dto.scores.map(Score::of),
                totalCorrectCount = dto.totalCorrectCount,
                totalQuestionCount = dto.totalQuestionCount,
                latestLessonNumber = dto.latestLessonNumber,
                latestAnswers = dto.latestAnswers.map(StudentAnswer::of),
            )
        }
    }
}
