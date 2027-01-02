package com.romafrihet.server.lesson

import com.romafrihet.server.TeacherFlowFixture
import com.romafrihet.server.classroom.command.ClassroomCommand
import com.romafrihet.server.classroom.command.ClassroomMembershipCommand
import com.romafrihet.server.common.exception.ErrorCode
import com.romafrihet.server.lesson.command.AttemptCommand
import com.romafrihet.server.lesson.command.LessonOpeningCommand
import com.romafrihet.server.lesson.command.QuestionCommand
import com.romafrihet.server.report.StudentReportService
import com.romafrihet.server.report.command.ReportCommand
import com.romafrihet.server.school.NeisSchool
import com.romafrihet.server.school.School
import com.romafrihet.server.school.SchoolKind
import com.romafrihet.server.student.StudentProfileRepository
import com.romafrihet.server.student.StudentProfileService
import com.romafrihet.server.student.command.StudentProfileCommand
import com.romafrihet.server.student.rqrs.StudentProfileResponse
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

class StudentFlowTest : TeacherFlowFixture() {
    @Autowired
    private lateinit var studentProfileService: StudentProfileService

    @Autowired
    private lateinit var studentProfileRepository: StudentProfileRepository

    @Autowired
    private lateinit var studentService: LessonStudentService

    @Autowired
    private lateinit var attemptService: AttemptService

    @Autowired
    private lateinit var studentReportService: StudentReportService

    private fun saveProfile(userId: UUID = studentId, name: String = "홍길동") =
        studentProfileService.create(createCommand(userId, seatNumbers.incrementAndGet(), name))

    private fun createCommand(userId: UUID, seatNumber: Int, name: String, loginId: String? = null) =
        if (loginId == null) {
            studentCommand(userId, schoolId, 3, 1, seatNumber, name)
        } else {
            studentCommand(userId, schoolId, 3, 1, seatNumber, name, loginId)
        }

    private fun createShortAnswer(lessonNumber: Int): Long = questionService.create(
        QuestionCommand.Create(
            userId = teacherId,
            courseId = courseId,
            lessonNumber = lessonNumber,
            type = QuestionType.SHORT_ANSWER,
            content = "필요한 기체는?",
            imageId = null,
            timeLimitSec = 30,
            explanation = "광합성의 재료다",
            options = listOf(choice("이산화탄소", correct = true), choice("CO2", correct = true)),
        ),
    )

    private fun saveHighSchool(): Long {
        val neis = NeisSchool(
            officeCode = "B10",
            officeName = "서울특별시교육청",
            schoolCode = Random.nextInt(1_000_000, 9_999_999).toString(),
            name = "새고등학교",
            kind = SchoolKind.HIGH,
            region = "서울특별시",
            address = null,
        )
        return requireNotNull(schoolRepository.save(School.create(neis, LocalDateTime.now())).id)
    }

    private fun enrolledClassroom(classNo: Int = 1): Long {
        saveProfile()
        val classroomId = classroomService.create(ClassroomCommand.Create(teacherId, courseId, classNo)).id
        val code = classroomService.issueJoinCode(ClassroomCommand.IssueJoinCode(teacherId, classroomId)).joinCode
        membershipService.join(ClassroomMembershipCommand.Join(studentId, requireNotNull(code)))
        return classroomId
    }

    @Test
    fun `반 학생 목록에는 가입 때 입력한 이름과 학번이 보인다`() {
        val profile = saveProfile()
        val classroomId = classroomService.create(ClassroomCommand.Create(teacherId, courseId, 1)).id
        val code = classroomService.issueJoinCode(ClassroomCommand.IssueJoinCode(teacherId, classroomId)).joinCode
        membershipService.join(ClassroomMembershipCommand.Join(studentId, requireNotNull(code)))

        val joined = membershipService
            .findAllForTeacher(ClassroomMembershipCommand.Query(teacherId, classroomId))
            .single()

        assertThat(joined.studentName).isEqualTo(profile.name)
        assertThat(joined.studentNumber).isEqualTo(profile.studentNumber)
        assertThat(joined.subjectName).isEqualTo("과학")
    }

    @Test
    fun `내 정보는 저장 전에는 profile이 null이고 저장 후에는 저장한 값이다`() {
        assertThat(StudentProfileResponse.Mine.of(studentProfileService.find(studentId)).profile).isNull()

        val saved = saveProfile()

        assertThat(StudentProfileResponse.Mine.of(studentProfileService.find(studentId)).profile?.studentNumber)
            .isEqualTo(saved.studentNumber)
    }

    @Test
    fun `고유 코드는 내 정보에 나오고 학년을 고쳐도 그대로다`() {
        val saved = studentProfileService.create(
            studentCommand(studentId, saveHighSchool(), 2, 1, seatNumbers.incrementAndGet(), "홍길동"),
        )

        assertThat(saved.studentCode).matches("[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6}")
        assertThat(StudentProfileResponse.Mine.of(studentProfileService.find(studentId)).profile?.studentCode)
            .isEqualTo(saved.studentCode)

        studentProfileService.update(
            StudentProfileCommand.Update(studentId, 3, 2, seatNumbers.incrementAndGet()),
        )

        assertThat(requireNotNull(studentProfileRepository.findByUserId(studentId)).studentCode)
            .isEqualTo(saved.studentCode)
        assertThat(StudentProfileResponse.Mine.of(studentProfileService.find(studentId)).profile?.studentCode)
            .isEqualTo(saved.studentCode)
    }

    @ParameterizedTest
    @ValueSource(ints = [1, 2])
    fun `중학교 1·2학년이 스스로 가입하면 SP006이고 행이 생기지 않는다`(grade: Int) {
        val command = studentCommand(studentId, schoolId, grade, 1, seatNumbers.incrementAndGet(), "홍길동")

        assertErrorCode(ErrorCode.STUDENT_SELF_SIGNUP_NOT_ALLOWED) { studentProfileService.create(command) }
        assertThat(studentProfileRepository.findByUserId(studentId)).isNull()
    }

    @Test
    fun `중학교 3학년은 확인 시각을 남기고 가입된다`() {
        val before = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS)

        saveProfile()

        val profile = requireNotNull(studentProfileRepository.findByUserId(studentId))
        assertThat(profile.ageConfirmedAt).isBetween(before, LocalDateTime.now().plus(1, ChronoUnit.MICROS))
        assertThat(profile.createdByUserId).isNull()
        assertThat(profile.consentConfirmedAt).isNull()
        assertThat(profile.consentFormVersion).isNull()
    }

    @Test
    fun `토큰 이메일의 아이디를 소문자로 저장한다`() {
        val email = "Kim_01@${studentLoginEmailPolicy.emailOf("KIM_01").substringAfter("@").uppercase()}"
        val command = StudentProfileCommand.Create(
            studentId,
            schoolId,
            3,
            1,
            seatNumbers.incrementAndGet(),
            "홍길동",
            email,
        )

        val saved = studentProfileService.create(command)

        assertThat(saved.loginId).isEqualTo("kim_01")
        assertThat(requireNotNull(studentProfileRepository.findByUserId(studentId)).loginId).isEqualTo("kim_01")
        assertThat(StudentProfileResponse.Mine.of(studentProfileService.find(studentId)).profile?.loginId)
            .isEqualTo("kim_01")
        assertThat(StudentProfileResponse.Result.of(saved).loginId).isEqualTo("kim_01")
    }

    @ParameterizedTest
    @MethodSource("invalidLoginEmails")
    fun `이메일이 없거나 학생 도메인이 아니거나 형식이 틀리면 SP004`(local: String?) {
        val before = studentProfileRepository.count()
        val email = local?.let { if (it.contains("@")) it else studentLoginEmailPolicy.emailOf(it) }
        val command = StudentProfileCommand.Create(
            studentId,
            schoolId,
            3,
            1,
            seatNumbers.incrementAndGet(),
            "홍길동",
            email,
        )

        assertErrorCode(ErrorCode.STUDENT_LOGIN_EMAIL_MISMATCH) { studentProfileService.create(command) }
        assertThat(studentProfileRepository.count()).isEqualTo(before)
    }

    @Test
    fun `이미 쓰는 아이디면 SP005이고 같은 사용자의 재가입은 SP001이다`() {
        val loginId = "dup_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        studentProfileService.create(createCommand(studentId, seatNumbers.incrementAndGet(), "홍길동", loginId))

        assertErrorCode(ErrorCode.STUDENT_LOGIN_ID_DUPLICATED) {
            studentProfileService.create(
                createCommand(UUID.randomUUID(), seatNumbers.incrementAndGet(), "김철수", loginId.uppercase()),
            )
        }
        assertErrorCode(ErrorCode.STUDENT_PROFILE_ALREADY_EXISTS) {
            studentProfileService.create(createCommand(studentId, seatNumbers.incrementAndGet(), "홍길동", loginId))
        }
    }

    @Test
    fun `같은 학교 학년 반 번호의 두 학생이 아이디만 다르면 둘 다 가입된다`() {
        val seat = seatNumbers.incrementAndGet()
        val other = UUID.randomUUID()

        val first = studentProfileService.create(createCommand(studentId, seat, "홍길동"))
        val second = studentProfileService.create(createCommand(other, seat, "김철수"))

        assertThat(first.studentNumber).isEqualTo(second.studentNumber)
        assertThat(studentProfileService.find(studentId)?.studentNumber).isEqualTo(first.studentNumber)
        assertThat(studentProfileService.find(other)?.studentNumber).isEqualTo(first.studentNumber)
    }

    /** 문제별 제한 시간이 뜻을 가지려면 시작 전에는 본문이 보이면 안 된다. */
    @Test
    fun `시작하지 않은 문제는 개수와 제한 시간만 알려 준다`() {
        val classroomId = enrolledClassroom()
        createQuestion(lessonNumber = 1)
        createQuestion(lessonNumber = 1)
        openingService.open(LessonOpeningCommand.Change(teacherId, classroomId, 1))

        val attempt = attemptService.findAttempt(AttemptCommand.Query(studentId, classroomId, 1))

        assertThat(attempt.total).isEqualTo(2)
        assertThat(attempt.nextTimeLimitSec).isEqualTo(30)
        assertThat(attempt.current).isNull()
        assertThat(attempt.last).isNull()
    }

    @Test
    fun `열지 않은 차시와 연결되지 않은 학생은 응시할 수 없다`() {
        val classroomId = enrolledClassroom()
        createQuestion(lessonNumber = 1)

        assertErrorCode(ErrorCode.NOT_FOUND) {
            attemptService.findAttempt(AttemptCommand.Query(studentId, classroomId, 1))
        }
        openingService.open(LessonOpeningCommand.Change(teacherId, classroomId, 1))
        assertErrorCode(ErrorCode.FORBIDDEN) {
            attemptService.findAttempt(AttemptCommand.Query(UUID.randomUUID(), classroomId, 1))
        }
    }

    @Test
    fun `닫은 차시는 학생에게 숨기고 마감한 차시는 목록에 보인다`() {
        val classroomId = enrolledClassroom()
        createQuestion(lessonNumber = 1)
        openingService.open(LessonOpeningCommand.Change(teacherId, classroomId, 1))

        openingService.close(LessonOpeningCommand.Change(teacherId, classroomId, 1))
        assertErrorCode(ErrorCode.LESSON_NOT_OPEN) {
            attemptService.start(AttemptCommand.Start(studentId, classroomId, 1, 0))
        }
        assertThat(studentService.findOpenedLessons(studentId, classroomId)).isEmpty()

        openingService.finish(LessonOpeningCommand.Change(teacherId, classroomId, 1))
        assertThat(studentService.findOpenedLessons(studentId, classroomId).single().status)
            .isEqualTo(LessonStatus.FINISHED)
    }

    @Test
    fun `마감한 차시에서 내 답과 정답과 해설을 본다`() {
        val classroomId = enrolledClassroom()
        val multipleChoice = createQuestion(lessonNumber = 1)
        val shortAnswer = createShortAnswer(lessonNumber = 1)
        openingService.open(LessonOpeningCommand.Change(teacherId, classroomId, 1))
        val query = AttemptCommand.Query(studentId, classroomId, 1)

        assertErrorCode(ErrorCode.NOT_FOUND) { attemptService.findResult(query) }

        solveCorrectly(classroomId, index = 0)
        solveCorrectly(classroomId, index = 1)
        openingService.finish(LessonOpeningCommand.Change(teacherId, classroomId, 1))

        val found = attemptService.findResult(query)
        assertThat(found.correctCount).isEqualTo(2)
        assertThat(found.questionCount).isEqualTo(2)
        assertThat(found.questions.map { it.result })
            .containsExactly(QuestionResult.RIGHT, QuestionResult.RIGHT)
        assertThat(found.questions.map { it.question.id }).containsExactly(multipleChoice, shortAnswer)
        assertThat(found.questions.first().correctOptionId).isNotNull()
    }

    /** 마감해도 이미 시작한 문제는 제 시간까지 제출을 받는다. 그동안 다른 탭에서 정답을 볼 수 있으면 안 된다. */
    @Test
    fun `마감 뒤에도 풀고 있는 주관식의 정답과 해설은 제출한 뒤에만 보인다`() {
        val classroomId = enrolledClassroom()
        createQuestion(lessonNumber = 1)
        createShortAnswer(lessonNumber = 1)
        openingService.open(LessonOpeningCommand.Change(teacherId, classroomId, 1))
        solveCorrectly(classroomId, index = 0)
        attemptService.start(AttemptCommand.Start(studentId, classroomId, 1, 1))
        openingService.finish(LessonOpeningCommand.Change(teacherId, classroomId, 1))
        val query = AttemptCommand.Query(studentId, classroomId, 1)
        val report = ReportCommand.StudentReport(studentId, classroomId)

        val (solved, solving) = attemptService.findResult(query).questions
        assertThat(solved.correctOptionId).isNotNull()
        assertThat(solving.correctOptionId).isNull()
        assertThat(solving.correctAnswer).isNull()
        assertThat(solving.question.explanation).isNull()
        assertThat(solving.question.options).isEmpty()
        assertThat(studentReportService.findWrongQuestions(report)).isEmpty()
        assertThat(studentReportService.findReport(report).recentWrongQuestions).isEmpty()

        attemptService.submit(AttemptCommand.Answer(studentId, classroomId, 1, 1, null, "산소"))

        val submitted = attemptService.findResult(query).questions.last()
        assertThat(submitted.result).isEqualTo(QuestionResult.WRONG)
        assertThat(submitted.correctAnswer).isEqualTo("이산화탄소")
        assertThat(submitted.question.explanation).isEqualTo("광합성의 재료다")
        assertThat(studentReportService.findWrongQuestions(report).single().correctAnswer).isEqualTo("이산화탄소")
    }

    @Test
    fun `마감 뒤에도 풀고 있는 객관식은 보기만 보이고 정답은 표시되지 않는다`() {
        val classroomId = enrolledClassroom()
        createQuestion(lessonNumber = 1)
        openingService.open(LessonOpeningCommand.Change(teacherId, classroomId, 1))
        attemptService.start(AttemptCommand.Start(studentId, classroomId, 1, 0))
        openingService.finish(LessonOpeningCommand.Change(teacherId, classroomId, 1))

        val solving = attemptService.findResult(AttemptCommand.Query(studentId, classroomId, 1)).questions.single()

        assertThat(solving.correctOptionId).isNull()
        assertThat(solving.correctAnswer).isNull()
        assertThat(solving.question.options).hasSize(2).noneMatch { it.isCorrect }
    }

    @Test
    fun `응시하지 않은 학생은 마감 차시에서 점수가 비어 있다`() {
        val classroomId = enrolledClassroom()
        createQuestion(lessonNumber = 1)
        openingService.open(LessonOpeningCommand.Change(teacherId, classroomId, 1))
        openingService.finish(LessonOpeningCommand.Change(teacherId, classroomId, 1))

        val found = attemptService.findResult(AttemptCommand.Query(studentId, classroomId, 1))

        assertThat(found.correctCount).isNull()
        assertThat(found.questions.single().result).isEqualTo(QuestionResult.NONE)
    }

    @Test
    fun `이 차시 문제의 보기가 아니면 거절하고 연결되지 않은 학생은 풀 수 없다`() {
        val classroomId = enrolledClassroom()
        createQuestion(lessonNumber = 1)
        val other = createQuestion(lessonNumber = 2)
        openingService.open(LessonOpeningCommand.Change(teacherId, classroomId, 1))
        attemptService.start(AttemptCommand.Start(studentId, classroomId, 1, 0))
        val otherOptionId =
            questionService.find(QuestionCommand.Get(teacherId, other)).options.first().id

        assertErrorCode(ErrorCode.SUBMISSION_ANSWER_INVALID) {
            attemptService.submit(AttemptCommand.Answer(studentId, classroomId, 1, 0, otherOptionId, null))
        }
        assertErrorCode(ErrorCode.FORBIDDEN) {
            attemptService.findAttempt(AttemptCommand.Query(UUID.randomUUID(), classroomId, 1))
        }
    }

    private fun solveCorrectly(classroomId: Long, index: Int) {
        val started = attemptService.start(AttemptCommand.Start(studentId, classroomId, 1, index))
        val question = requireNotNull(started.current).question
        val optionId =
            if (question.type == QuestionType.MULTIPLE_CHOICE) question.options.first().id else null
        val text = if (question.type == QuestionType.SHORT_ANSWER) " co 2 " else null
        attemptService.submit(AttemptCommand.Answer(studentId, classroomId, 1, index, optionId, text))
    }

    private companion object {
        val seatNumbers = AtomicInteger()

        @JvmStatic
        fun invalidLoginEmails() = listOf(
            Arguments.of(null as String?),
            Arguments.of("a@gmail.com"),
            Arguments.of("abc"),
            Arguments.of("s7-20101"),
        )
    }
}
