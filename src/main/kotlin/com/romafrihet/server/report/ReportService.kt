package com.romafrihet.server.report

import com.romafrihet.server.classroom.Classroom
import com.romafrihet.server.classroom.ClassroomMembershipRepository
import com.romafrihet.server.classroom.ClassroomRepository
import com.romafrihet.server.classroom.getOwned
import com.romafrihet.server.common.exception.BusinessException
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.course.CourseRepository
import com.romafrihet.server.course.getOwned
import com.romafrihet.server.lesson.AttemptAnswerRepository
import com.romafrihet.server.lesson.AttemptRepository
import com.romafrihet.server.lesson.Lesson
import com.romafrihet.server.lesson.LessonRepository
import com.romafrihet.server.lesson.LessonStatus
import com.romafrihet.server.lesson.dto.LessonScoreQueryDto
import com.romafrihet.server.report.command.ReportCommand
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
import com.romafrihet.server.report.dto.WatchStudentDto
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
@Transactional(readOnly = true)
class ReportService(
    private val courseRepository: CourseRepository,
    private val classroomRepository: ClassroomRepository,
    private val lessonRepository: LessonRepository,
    private val attemptRepository: AttemptRepository,
    private val attemptAnswerRepository: AttemptAnswerRepository,
    private val classroomMembershipRepository: ClassroomMembershipRepository,
    private val classroomRecordsReader: ClassroomRecordsReader,
    private val classroomProgressCalculator: ClassroomProgressCalculator,
) {
    /**
     * 통계는 반 전체 기준이고, 검색어는 학생 목록에만 적용한다.
     * 읽기 전에 시간이 지난 응답을 확정하므로 readOnly가 아니다. readOnly면 확정이 저장되지 않는다.
     */
    @Transactional
    fun findStudents(command: ReportCommand.Students): ClassroomProgressDto {
        val classroom = classroomRepository.getOwned(command.classroomId, command.userId)
        val records =
            classroomRecordsReader.read(requireNotNull(classroom.course.id), listOf(command.classroomId))
        val progress =
            classroomProgressCalculator.calculate(command.classroomId, classroom.classNo, records, command.userId)
        return progress.copy(students = progress.students.filter { command.keyword in it.studentName })
    }

    /** 학생 한 명의 차시별 점수와 최근 차시의 문제별 결과다. 결과를 고치려면 attemptAnswerId가 필요하다. */
    @Transactional
    fun findStudentDetail(command: ReportCommand.StudentDetail): StudentDetailDto {
        val classroom = classroomRepository.getOwned(command.classroomId, command.userId)
        val membership =
            classroomMembershipRepository.findByIdAndClassroomId(command.membershipId, command.classroomId)
                ?: throw BusinessException(ErrorCode.NOT_FOUND)
        val records = classroomRecordsReader.read(requireNotNull(classroom.course.id), listOf(command.classroomId))
        val openedLessons = records.openings[command.classroomId].orEmpty().map { it.lessonNumber }.sorted()
        val mine = records.scores[command.classroomId].orEmpty()[membership.userId].orEmpty()
        val answered = openedLessons.filter { (mine[it]?.answeredCount ?: 0) > 0 }
        val latest = openedLessons.lastOrNull()
        return StudentDetailDto(
            membershipId = requireNotNull(membership.id),
            classroomId = command.classroomId,
            classNo = classroom.classNo,
            studentName = membership.studentName,
            studentNumber = membership.studentNumber,
            scores =
            openedLessons.map { lessonNumber ->
                LessonScoreDto(
                    lessonNumber = lessonNumber,
                    correctCount =
                    mine[lessonNumber]?.takeIf { it.answeredCount > 0 }?.correctCount?.toInt(),
                    questionCount = records.questionCounts[lessonNumber] ?: 0,
                    classAverageCorrect =
                    classroomProgressCalculator.averageCorrect(
                        records.scores[command.classroomId].orEmpty(),
                        lessonNumber,
                    ),
                )
            },
            totalCorrectCount = answered.sumOf { mine.getValue(it).correctCount.toInt() },
            totalQuestionCount = answered.sumOf { records.questionCounts[it] ?: 0 },
            latestLessonNumber = latest,
            latestAnswers = latest?.let { toAnswers(command.classroomId, it, membership.userId) }.orEmpty(),
        )
    }

    /** 시작하지 않은 문제는 행이 없어 담기지 않는다. 교사도 그 문제는 고칠 수 없다. */
    private fun toAnswers(classroomId: Long, lessonNumber: Int, userId: UUID): List<StudentAnswerDto> =
        attemptRepository
            .findByClassroomIdAndLessonNumberAndUserId(classroomId, lessonNumber, userId)
            ?.id
            ?.let(attemptAnswerRepository::findAllByAttemptIdOrderByQuestionIndexAsc)
            .orEmpty()
            .map {
                StudentAnswerDto(
                    attemptAnswerId = requireNotNull(it.id),
                    questionIndex = it.questionIndex,
                    questionId = requireNotNull(it.question.id),
                    content = it.question.content,
                    result = it.finalResult,
                    isOverridden = it.isOverridden,
                    byTimeout = it.byTimeout,
                )
            }

    /** 수업 범위에서만 조회하므로 다른 교사의 반을 지정하면 빈 페이지가 된다. */
    @Transactional
    fun findScores(command: ReportCommand.Scores): Page<StudentLessonScoreDto> {
        courseRepository.getOwned(command.courseId, command.userId)
        classroomRecordsReader.finalizeExpired(command.courseId)
        return attemptRepository
            .queryScores(
                LessonScoreQueryDto(
                    courseId = command.courseId,
                    classroomId = command.classroomId,
                    lessonNumber = command.lessonNumber,
                ),
                PageRequest.of(command.page, command.size),
            ).map {
                StudentLessonScoreDto(
                    classroomId = it.classroomId,
                    classNo = it.classNo,
                    membershipId = it.membershipId,
                    studentName = it.studentName,
                    studentNumber = it.studentNumber,
                    lessonNumber = it.lessonNumber,
                    correctCount = it.correctCount.toInt().takeIf { _ -> it.answeredCount > 0 },
                    questionCount = it.questionCount.toInt(),
                )
            }
    }

    /**
     * 학급 관리 홈의 반 카드다. 기록은 수업 단위로 한 번씩 읽어 반 수만큼 조회하지 않는다.
     * 읽기 전에 시간이 지난 응답을 확정하므로 readOnly가 아니다.
     */
    @Transactional
    fun findClassroomSummaries(command: ReportCommand.ClassroomSummaries): List<ClassroomSummaryDto> {
        val classrooms = classroomRepository.findAllByCourseUserIdOrderByCourseIdAscClassNoAsc(command.userId)
        if (classrooms.isEmpty()) return emptyList()
        val byCourse = classrooms.groupBy { requireNotNull(it.course.id) }
        val titles =
            lessonRepository
                .findAllByCourseIdIn(byCourse.keys)
                .associate { (requireNotNull(it.course.id) to it.lessonNumber) to it.title }
        return byCourse.flatMap { (courseId, courseClassrooms) ->
            val records = classroomRecordsReader.read(courseId, courseClassrooms.map { requireNotNull(it.id) })
            courseClassrooms.map { toSummary(it, records, titles, command.userId) }
        }
    }

    private fun toSummary(
        classroom: Classroom,
        records: ClassroomRecords,
        titles: Map<Pair<Long, Int>, String>,
        teacherId: UUID,
    ): ClassroomSummaryDto {
        val classroomId = requireNotNull(classroom.id)
        val courseId = requireNotNull(classroom.course.id)
        val progress = classroomProgressCalculator.calculate(classroomId, classroom.classNo, records, teacherId)
        val openings = records.openings[classroomId].orEmpty()
        val scores = records.scores[classroomId].orEmpty()
        val open = openings.firstOrNull { it.isOpen }
        return ClassroomSummaryDto(
            classroomId = classroomId,
            courseId = courseId,
            schoolYear = classroom.course.schoolYear,
            grade = classroom.course.grade,
            subjectName = classroom.course.subject.name,
            classNo = classroom.classNo,
            studentCount = progress.studentCount,
            openLesson =
            open?.let { opening ->
                ClassroomOpenLessonDto(
                    lessonNumber = opening.lessonNumber,
                    title = titles[courseId to opening.lessonNumber].orEmpty(),
                    questionCount = records.questionCounts[opening.lessonNumber] ?: 0,
                    responseCount =
                    scores.count { (_, byLesson) -> (byLesson[opening.lessonNumber]?.answeredCount ?: 0) > 0 },
                )
            },
            lastFinishedLessonNumber =
            openings.filter { it.status == LessonStatus.FINISHED }.maxOfOrNull { it.lessonNumber },
            latestLessonNumber = progress.latestLessonNumber,
            latestQuestionCount = progress.latestQuestionCount,
            latestAverageCorrect = progress.latestAverageCorrect,
            // 지금 열려 있는 차시에 아직 답하지 않은 것은 푸는 중이라 살펴볼 일이 아니다. 열자마자 반 전원이 잡히지 않게 뺀다.
            watchStudentCount =
            progress.students.count {
                it.status == StudentProgressStatus.SCORE_DROPPED ||
                    (
                        it.status == StudentProgressStatus.NOT_RESPONDED &&
                            open?.lessonNumber != progress.latestLessonNumber
                        )
            },
        )
    }

    @Transactional
    fun findDashboard(command: ReportCommand.Dashboard): DashboardDto {
        courseRepository.getOwned(command.courseId, command.userId)
        val classrooms = classroomRepository.findAllByCourseIdOrderByClassNoAsc(command.courseId)
        val lessons = lessonRepository.findAllByCourseIdOrderByLessonNumberAsc(command.courseId)
        val records = classroomRecordsReader.read(command.courseId, classrooms.map { requireNotNull(it.id) })
        val progress =
            classrooms.map {
                classroomProgressCalculator.calculate(requireNotNull(it.id), it.classNo, records, command.userId)
            }
        val live = toLiveLessons(classrooms, lessons, records)
        return DashboardDto(
            classroomCount = classrooms.size,
            openLessonCount = live.size,
            averageCorrect = live.mapNotNull(LiveLessonDto::averageCorrect).takeIf { it.isNotEmpty() }?.average(),
            averageQuestionCount = live.map { it.questionCount }.takeIf { it.isNotEmpty() }?.average(),
            setup =
            DashboardSetupDto(
                hasClassroom = classrooms.isNotEmpty(),
                hasLesson = lessons.isNotEmpty(),
                hasQuestion = records.questionCounts.isNotEmpty(),
                hasOpenedLesson = records.openings.isNotEmpty(),
            ),
            liveLessons = live,
            lessons = lessons.map { DashboardLessonDto(lessonNumber = it.lessonNumber, title = it.title) },
            classrooms = progress.map { toDashboardClassroom(it, lessons, records) },
            droppedStudents = watchStudents(progress, StudentProgressStatus.SCORE_DROPPED),
            notRespondedStudents = watchStudents(progress, StudentProgressStatus.NOT_RESPONDED),
        )
    }

    private fun toLiveLessons(
        classrooms: List<Classroom>,
        lessons: List<Lesson>,
        records: ClassroomRecords,
    ): List<LiveLessonDto> {
        val titles = lessons.associate { it.lessonNumber to it.title }
        return classrooms.flatMap { classroom ->
            val classroomId = requireNotNull(classroom.id)
            records.openings[classroomId].orEmpty().filter { it.isOpen }.map { opening ->
                val scores = records.scores[classroomId].orEmpty()
                LiveLessonDto(
                    classroomId = classroomId,
                    classNo = classroom.classNo,
                    lessonNumber = opening.lessonNumber,
                    lessonTitle = titles[opening.lessonNumber].orEmpty(),
                    responseCount =
                    scores.count { (_, byLesson) -> (byLesson[opening.lessonNumber]?.answeredCount ?: 0) > 0 },
                    studentCount = records.students[classroomId].orEmpty().size,
                    averageCorrect = classroomProgressCalculator.averageCorrect(scores, opening.lessonNumber),
                    questionCount = records.questionCounts[opening.lessonNumber] ?: 0,
                )
            }
        }
    }

    private fun toDashboardClassroom(
        progress: ClassroomProgressDto,
        lessons: List<Lesson>,
        records: ClassroomRecords,
    ): DashboardClassroomDto {
        val statuses = records.openings[progress.classroomId].orEmpty().associateBy { it.lessonNumber }
        return DashboardClassroomDto(
            classroomId = progress.classroomId,
            classNo = progress.classNo,
            latestAverageCorrect = progress.latestAverageCorrect,
            latestQuestionCount = progress.latestQuestionCount,
            lessonStatuses =
            lessons.map {
                DashboardLessonStatusDto(
                    lessonNumber = it.lessonNumber,
                    status = statuses[it.lessonNumber]?.status ?: LessonStatus.PLANNED,
                )
            },
        )
    }

    private fun watchStudents(
        progress: List<ClassroomProgressDto>,
        status: StudentProgressStatus,
    ): List<WatchStudentDto> = progress.flatMap { classroom ->
        classroom.students.filter { it.status == status }.map {
            WatchStudentDto(
                classroomId = classroom.classroomId,
                classNo = classroom.classNo,
                membershipId = it.membershipId,
                studentName = it.studentName,
                studentNumber = it.studentNumber,
                previousCorrectCount = it.previousCorrectCount,
                latestCorrectCount = it.latestCorrectCount,
            )
        }
    }
}
