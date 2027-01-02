package com.romafrihet.server.common.exception

import org.springframework.http.HttpStatus

/**
 * 도메인별 접두어로 묶어서 추가한다. 한 번 배포된 code 값은 바꾸지 않는다.
 *
 * | 접두어 | 도메인 |
 * |---|---|
 * | AD | 관리자 |
 * | C  | 공통 |
 * | AU | 인증/인가 |
 * | CL | 반/학생 합류 |
 * | CO | 수업 |
 * | SC | 학교 |
 * | LS | 차시/문제 |
 * | SA | 교사의 학생 계정 |
 * | SP | 학생 가입 정보 (SP002는 학번이 겹쳐도 가입할 수 있게 되어 더 이상 발생하지 않음) |
 * | ST | 파일 저장소 |
 * | TA | 교사 가입 신청 |
 */
enum class ErrorCode(val httpStatus: HttpStatus, val code: String, val message: String) {
    // Common
    INVALID_VALUE(HttpStatus.BAD_REQUEST, "C001", "입력한 값을 다시 확인해 주세요."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "C002", "해당 데이터를 찾을 수 없습니다."),
    INVALID_REQUEST_BODY(HttpStatus.BAD_REQUEST, "C003", "요청을 읽을 수 없습니다. 입력을 다시 확인해 주세요."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "C004", "처리할 수 없는 요청입니다."),
    FILE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "C005", "파일은 5MB까지 올릴 수 있습니다."),
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "C999", "일시적인 오류가 발생했습니다."),

    // Auth
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "AU001", "인증이 필요합니다."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "AU002", "권한이 없습니다."),
    AUTH_PROVIDER_UNAVAILABLE(HttpStatus.BAD_GATEWAY, "AU003", "인증 서비스를 사용할 수 없습니다."),
    PASSWORD_SAME_AS_CURRENT(HttpStatus.BAD_REQUEST, "AU004", "지금 쓰는 비밀번호와 다르게 정해야 합니다."),

    // Classroom
    CLASSROOM_DUPLICATED(HttpStatus.CONFLICT, "CL001", "같은 번호의 반이 이미 있습니다."),
    JOIN_CODE_INVALID(HttpStatus.BAD_REQUEST, "CL002", "없는 수업 코드입니다. 선생님께 다시 받아 주세요."),
    ALREADY_ENROLLED(HttpStatus.CONFLICT, "CL003", "이미 연결된 수업입니다."),
    JOIN_CODE_EXPIRED(HttpStatus.BAD_REQUEST, "CL005", "시간이 지난 수업 코드입니다. 선생님께 다시 받아 주세요."),

    // Course
    COURSE_DUPLICATED(HttpStatus.CONFLICT, "CO001", "같은 학년도에 같은 학년과 과목의 수업이 이미 있습니다."),

    // Lesson
    LESSON_ALREADY_OPEN(HttpStatus.CONFLICT, "LS001", "이 반에 이미 열린 차시가 있습니다."),
    LESSON_NOT_OPEN(HttpStatus.CONFLICT, "LS002", "열려 있는 차시가 아닙니다."),
    LESSON_HAS_NO_QUESTIONS(HttpStatus.CONFLICT, "LS003", "문제가 없는 차시는 열 수 없습니다."),
    LESSON_LOCKED_BY_OPENING(HttpStatus.CONFLICT, "LS004", "이미 연 차시에는 문제를 더할 수 없습니다. 다음 차시에 넣어 주세요."),
    QUESTION_CONTENT_REQUIRED(HttpStatus.BAD_REQUEST, "LS005", "문제 글이나 이미지가 필요합니다."),
    QUESTION_OPTIONS_INVALID(HttpStatus.BAD_REQUEST, "LS006", "보기 또는 정답 구성이 올바르지 않습니다."),
    QUESTION_IMAGE_NOT_USABLE(HttpStatus.BAD_REQUEST, "LS007", "사용할 수 없는 이미지입니다."),
    QUESTION_IMAGE_INVALID(HttpStatus.BAD_REQUEST, "LS008", "PNG, JPEG, WebP 이미지만 올릴 수 있습니다."),
    LESSON_FINISHED(HttpStatus.CONFLICT, "LS009", "마감한 차시입니다."),
    SUBMISSION_ANSWER_INVALID(HttpStatus.BAD_REQUEST, "LS011", "이 차시의 문제나 보기가 아닌 답입니다."),
    QUESTION_LOCKED_BY_SUBMISSION(HttpStatus.CONFLICT, "LS012", "푼 학생이 있는 문제는 글과 해설만 고칠 수 있습니다."),
    ATTEMPT_OUT_OF_ORDER(HttpStatus.CONFLICT, "LS013", "앞 문제부터 순서대로 풀어야 합니다."),
    ATTEMPT_NOT_IN_QUESTION(HttpStatus.CONFLICT, "LS014", "시작하지 않은 문제입니다."),
    ATTEMPT_TIME_OVER(HttpStatus.CONFLICT, "LS015", "제한 시간이 지난 문제입니다."),
    ATTEMPT_ALREADY_DONE(HttpStatus.CONFLICT, "LS016", "이미 다 푼 차시입니다."),
    ATTEMPT_NOT_DONE(HttpStatus.CONFLICT, "LS017", "아직 다 풀지 않은 차시입니다."),
    ANSWER_REQUIRED(HttpStatus.BAD_REQUEST, "LS018", "답을 고르거나 입력해야 합니다."),
    ANSWER_NOT_FINALIZED(HttpStatus.CONFLICT, "LS019", "아직 확정되지 않은 문제는 결과를 바꿀 수 없습니다."),
    QUESTION_NOT_SHORT_ANSWER(HttpStatus.BAD_REQUEST, "LS021", "주관식 문제만 같은 답을 한 번에 인정할 수 있습니다."),
    LESSON_SCHEDULE_INVALID(HttpStatus.BAD_REQUEST, "LS022", "예약 시각이 올바르지 않습니다. 지금 이후로, 마감은 열기보다 뒤로 정해 주세요."),
    QUESTION_COPY_EMPTY(HttpStatus.BAD_REQUEST, "LS023", "복사할 문제가 없습니다."),

    // 이어서 풀 학생이 있으면 문제를 지우지 못한다. 문제가 사라지면 그 학생의 next_index와 문제 수가
    // 어긋나 남은 문제를 건너뛰게 된다. 닫은 차시는 다시 열 수 있으므로 마감한 뒤에만 지울 수 있다.
    LESSON_OPEN_NOW(HttpStatus.CONFLICT, "LS024", "지금 열려 있는 차시입니다. 마감한 뒤에 지워 주세요."),
    LESSON_NOT_FINISHED(HttpStatus.CONFLICT, "LS025", "푼 학생이 있는 차시입니다. 마감한 뒤에 지워 주세요."),

    // Student profile
    STUDENT_PROFILE_ALREADY_EXISTS(HttpStatus.CONFLICT, "SP001", "이미 가입 정보를 저장했습니다."),

    // 더 이상 발생하지 않는다. 배포된 code라 남겨 둔다.
    STUDENT_NUMBER_DUPLICATED(HttpStatus.CONFLICT, "SP002", "이미 가입한 학번입니다."),
    STUDENT_PROFILE_REQUIRED(HttpStatus.CONFLICT, "SP003", "학생 가입 정보를 먼저 저장해 주세요."),
    STUDENT_LOGIN_EMAIL_MISMATCH(HttpStatus.BAD_REQUEST, "SP004", "학생 아이디 계정으로 가입해야 합니다."),
    STUDENT_LOGIN_ID_DUPLICATED(HttpStatus.CONFLICT, "SP005", "이미 사용 중인 아이디입니다."),
    STUDENT_SELF_SIGNUP_NOT_ALLOWED(
        HttpStatus.FORBIDDEN,
        "SP006",
        "초등학생과 중학교 1·2학년은 선생님이 만들어 준 계정을 써야 합니다.",
    ),
    STUDENT_PASSWORD_CHANGE_REQUIRED(HttpStatus.FORBIDDEN, "SP007", "비밀번호를 먼저 바꿔 주세요."),

    // Student account
    STUDENT_ACCOUNT_LOGIN_ID_UNAVAILABLE(HttpStatus.CONFLICT, "SA001", "아이디를 만들지 못했습니다. 다시 시도해 주세요."),
    STUDENT_ACCOUNT_CONSENT_FORM_OUTDATED(
        HttpStatus.BAD_REQUEST,
        "SA002",
        "동의서가 새로 바뀌었습니다. 화면을 새로 고쳐 새 동의서로 동의를 받아 주세요.",
    ),
    STUDENT_ACCOUNT_NOT_CREATED_BY_TEACHER(
        HttpStatus.CONFLICT,
        "SA003",
        "직접 만든 학생 계정만 삭제할 수 있습니다. 반에서 빼려면 내보내기를 써 주세요.",
    ),
    STUDENT_ACCOUNT_IN_OTHER_CLASSROOM(
        HttpStatus.CONFLICT,
        "SA004",
        "다른 선생님의 반에도 있는 학생이라 계정을 삭제할 수 없습니다.",
    ),

    // School
    SCHOOL_PROVIDER_UNAVAILABLE(HttpStatus.BAD_GATEWAY, "SC001", "학교 정보를 불러오지 못했습니다. 잠시 뒤 다시 시도해 주세요."),
    SCHOOL_GRADE_OUT_OF_RANGE(HttpStatus.BAD_REQUEST, "SC002", "이 학교에 없는 학년입니다."),
    SCHOOL_SYNC_KEY_REQUIRED(HttpStatus.SERVICE_UNAVAILABLE, "SC003", "NEIS 인증키가 없어 학교 목록을 받을 수 없습니다."),
    SCHOOL_SYNC_IN_PROGRESS(HttpStatus.CONFLICT, "SC004", "학교 목록을 이미 받고 있습니다. 잠시 뒤 다시 시도해 주세요."),

    // Storage
    STORAGE_UNAVAILABLE(HttpStatus.BAD_GATEWAY, "ST001", "파일 저장소를 사용할 수 없습니다."),

    // Teacher application
    TEACHER_APPLICATION_CLOSED(HttpStatus.CONFLICT, "TA001", "이미 처리된 계정입니다. 관리자에게 문의해 주세요."),
    TEACHER_APPLICATION_NOT_PENDING(HttpStatus.CONFLICT, "TA002", "이 상태의 신청은 처리할 수 없습니다."),
    TEACHER_APPLICATION_EMAIL_NOT_CONFIRMED(HttpStatus.CONFLICT, "TA003", "이메일 인증을 마치지 않은 신청입니다."),
    TEACHER_APPLICATION_STUDENT_ACCOUNT(HttpStatus.BAD_REQUEST, "TA004", "학생 계정으로는 교사 가입을 신청할 수 없습니다."),
    TEACHER_APPLICATION_EMAIL_REQUIRED(HttpStatus.BAD_REQUEST, "TA005", "이메일로 가입한 계정만 신청할 수 있습니다."),
    TEACHER_APPLICATION_ADMIN_ACCOUNT(HttpStatus.CONFLICT, "TA006", "관리자 계정은 교사로 승인할 수 없습니다."),

    // Admin
    ADMIN_SELF_ACTION(HttpStatus.BAD_REQUEST, "AD001", "자기 계정에는 할 수 없는 작업입니다."),
}
