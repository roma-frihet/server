package com.romafrihet.server.student

import com.romafrihet.server.common.entity.BaseTimeEntity
import com.romafrihet.server.school.School
import com.romafrihet.server.student.command.StudentProfileCommand
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.SequenceGenerator
import jakarta.persistence.Table
import java.time.LocalDateTime
import java.util.UUID

@Entity
@Table(name = "student_profiles")
class StudentProfile private constructor(
    userId: UUID,
    school: School,
    grade: Int,
    classNumber: Int,
    seatNumber: Int,
    name: String,
    loginId: String,
    studentCode: String,
) : BaseTimeEntity() {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "student_profiles_seq")
    @SequenceGenerator(name = "student_profiles_seq", sequenceName = "student_profiles_seq", allocationSize = 50)
    val id: Long? = null

    @Column(name = "user_id", nullable = false, updatable = false)
    var userId: UUID = userId
        protected set

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "school_id", nullable = false, updatable = false)
    var school: School = school
        protected set

    @Column(nullable = false)
    var grade: Int = grade
        protected set

    @Column(name = "class_number", nullable = false)
    var classNumber: Int = classNumber
        protected set

    @Column(name = "seat_number", nullable = false)
    var seatNumber: Int = seatNumber
        protected set

    @Column(nullable = false, length = 50)
    var name: String = name
        protected set

    /** 학번이 아니라 아이디가 로그인 계정이다. 토큰의 이메일에서 읽은 소문자 로컬파트다. */
    @Column(name = "login_id", nullable = false, length = 50)
    var loginId: String = loginId
        protected set

    /** 남에게 알려도 되는 공개용 식별자다. 이 값만으로는 로그인도 조회도 할 수 없다. */
    @Column(name = "student_code", nullable = false, updatable = false, length = 6)
    var studentCode: String = studentCode
        protected set

    @Column(name = "must_change_password", nullable = false)
    var mustChangePassword: Boolean = false
        protected set

    /** 계정을 만들고 동의를 확인한 교사다. 스스로 가입했으면 아래 두 값과 함께 null이다. */
    @Column(name = "created_by_user_id", updatable = false)
    var createdByUserId: UUID? = null
        protected set

    @Column(name = "consent_confirmed_at", updatable = false)
    var consentConfirmedAt: LocalDateTime? = null
        protected set

    @Column(name = "consent_form_version", updatable = false, length = 20)
    var consentFormVersion: String? = null
        protected set

    /** 스스로 가입한 학생이 만 14세 이상이라고 확인한 시각이다. 교사가 만들었거나 이 확인이 생기기 전 가입이면 null이다. */
    @Column(name = "age_confirmed_at", updatable = false)
    var ageConfirmedAt: LocalDateTime? = null
        protected set

    /** 교사가 초기화하면 임시 비밀번호가 되고, 학생이 새로 정할 때까지 표시가 남는다. */
    fun markPasswordReset() {
        mustChangePassword = true
    }

    fun markPasswordChanged() {
        mustChangePassword = false
    }

    /** 로그인 이메일은 Supabase에 있다. 부르는 쪽이 함께 바꿔야 한다. */
    fun changeLoginId(loginId: String) {
        this.loginId = loginId
    }

    /** 이미 합류한 반 멤버십의 학번은 합류 때의 스냅샷이라 바뀌지 않는다. */
    fun update(command: StudentProfileCommand.Update) {
        grade = command.grade
        classNumber = command.classNumber
        seatNumber = command.seatNumber
    }

    /** 2학년 1반 1번은 20101이다. */
    fun studentNumber(): String = "%d%02d%02d".format(grade, classNumber, seatNumber)

    companion object {
        fun create(
            school: School,
            command: StudentProfileCommand.Create,
            loginId: String,
            studentCode: String,
            ageConfirmedAt: LocalDateTime,
        ): StudentProfile = StudentProfile(
            userId = command.userId,
            school = school,
            grade = command.grade,
            classNumber = command.classNumber,
            seatNumber = command.seatNumber,
            name = command.name,
            loginId = loginId,
            studentCode = studentCode,
        ).apply { this.ageConfirmedAt = ageConfirmedAt }

        /** 비밀번호를 교사도 알기 때문에 학생이 새로 정할 때까지 변경 표시를 둔다. */
        fun createByTeacher(school: School, command: StudentProfileCommand.CreateByTeacher): StudentProfile =
            StudentProfile(
                userId = command.userId,
                school = school,
                grade = command.grade,
                classNumber = command.classNumber,
                seatNumber = command.seatNumber,
                name = command.name,
                loginId = command.loginId,
                studentCode = command.studentCode,
            ).apply {
                mustChangePassword = true
                createdByUserId = command.createdByUserId
                consentConfirmedAt = command.consentConfirmedAt
                consentFormVersion = command.consentFormVersion
            }
    }
}
