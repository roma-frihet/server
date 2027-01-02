package com.romafrihet.server.school

import com.romafrihet.server.subject.SchoolLevel

/** 초등학교는 6학년, 중·고등학교는 3학년까지다. */
private const val ELEMENTARY_GRADES = 6
private const val SECONDARY_GRADES = 3
private const val MIDDLE_SELF_SIGNUP_GRADE = 3

/** NEIS 학교종류명(SCHUL_KND_SC_NM)을 줄인 값이다. */
/** maxGrade는 받을 수 있는 가장 높은 학년이다. 특수·각종학교는 초등 과정까지 있을 수 있어 6으로 둔다. */
enum class SchoolKind(val schoolLevel: SchoolLevel?, val maxGrade: Int) {
    ELEMENTARY(SchoolLevel.ELEMENTARY, ELEMENTARY_GRADES),
    MIDDLE(SchoolLevel.MIDDLE, SECONDARY_GRADES),
    HIGH(SchoolLevel.HIGH, SECONDARY_GRADES),

    /** 특수학교는 유치부부터 전공과까지 과정이 섞여 있어 학교급을 하나로 정할 수 없다. */
    SPECIAL(null, ELEMENTARY_GRADES),

    /** 각종학교, 외국인학교 등 교육과정을 따로 운영하는 학교다. */
    OTHER(null, ELEMENTARY_GRADES),
    ;

    /** 만 14세 미만은 보호자 동의 없이 가입할 수 없다. 중2는 생일 전이면 만 13세라 중3부터 받는다. */
    fun isSelfSignupAllowed(grade: Int): Boolean = when (this) {
        ELEMENTARY -> false
        MIDDLE -> grade >= MIDDLE_SELF_SIGNUP_GRADE
        HIGH, SPECIAL, OTHER -> true
    }

    companion object {
        /** 방송통신중·고, 고등기술학교도 그 학교급 과목을 쓴다. 모르는 이름은 OTHER로 둔다. */
        fun fromNeis(name: String?): SchoolKind = when (name?.trim()) {
            "초등학교" -> ELEMENTARY
            "중학교", "방송통신중학교" -> MIDDLE
            "고등학교", "방송통신고등학교", "고등기술학교" -> HIGH
            "특수학교" -> SPECIAL
            else -> OTHER
        }
    }
}
