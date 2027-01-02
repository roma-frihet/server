# 프론트엔드 전달 문서

이 문서는 **무엇을 만드는지와 어떤 순서로 흘러가는지**를 담습니다.
요청·응답 필드의 정확한 모양은 여기에 적지 않습니다 — 베껴 두면 다음 변경에서 바로 거짓말이 됩니다.
모양은 OpenAPI 스펙이 들고 있고, 사람이 볼 때는 `http://localhost:8080/swagger-ui.html`을 봅니다.
실제로 호출해 보려면 `tools/api-tester/`를 씁니다 (실행 방법은 [README.md](../../README.md)).

## 0. 스펙으로 클라이언트 만들기

프론트는 손으로 `fetch`를 쓰지 않고 **OpenAPI 스펙에서 타입과 React Query 훅을 생성**합니다.

```bash
# 백엔드에서 스펙 뽑기 (서버가 떠 있어야 한다)
curl -s http://localhost:8080/v3/api-docs | python3 -m json.tool > ../Frontend-AI/api/openapi.json

# 프론트에서 생성
cd ../Frontend-AI && npm run api:gen
```

엔드포인트마다 훅이 하나씩 나옵니다 — `useCreateCourse`, `useFindMyAttempt`, `useSubmitAttemptAnswer`처럼요.

**훅 이름은 서버가 정합니다.** 각 핸들러의 `@Operation(operationId = "...")` 값이 그대로 훅 이름이 됩니다. 이걸 비워 두면 springdoc이 Kotlin 메서드 이름을 쓰는데, 우리 컨트롤러는 `create`, `findAll`이 겹쳐서 `useCreate1`, `useCreate2` 같은 이름이 나옵니다. 그러면 엔드포인트를 하나 추가할 때마다 번호가 밀려 **같은 훅 이름이 다른 API를 가리키게 됩니다.**

> 백엔드에서 엔드포인트를 추가할 때는 `operationId`를 반드시 붙이고, 한 번 내보낸 값은 바꾸지 않습니다. 프론트 코드가 그 이름을 직접 부르고 있습니다.

`api-spec.version`은 아직 `none`입니다. 나중에 스펙 저장소를 두고 `npm run api:pull`로 버전을 받아 쓰는 구조로 갈 수 있지만, 지금은 위처럼 직접 떨구면 됩니다.

## 1. 이 서비스

수업 시간에 쓰는 **복습 퀴즈** 서비스입니다.

교사가 차시별로 문제를 만들어 두고, 수업 중에 한 차시를 "엽니다". 학생은 자기 기기에서 그 차시의 문제를 **한 문제씩** 풉니다. 문제마다 제한 시간이 있고 되돌아갈 수 없습니다. 교사는 푸는 동안 반의 진행 상황을 보고, 끝나면 차시를 마감합니다. 마감해야 학생에게 채점 결과와 정답, 해설이 공개됩니다.

## 2. 핵심 개념

이 다섯 가지가 서로 어떻게 걸려 있는지만 잡으면 나머지는 따라옵니다.

```
학교
└── 수업        교사 한 명 + 학년도 + 학년 + 과목  "2026 2학년 과학"
    ├── 차시     수업에 속한 회차            "1차시 광합성"
    │   └── 문제  차시에 속함. 제한 시간·해설 보유
    └── 반       수업에 속한 교실            "1반", "2반"
        └── 학생  합류 코드로 연결
```

**문제는 반이 아니라 수업에 속합니다.** 그래서 2학년 과학의 1차시 문제를 1반과 2반이 함께 씁니다. 교사가 같은 문제를 반마다 다시 만들 필요가 없습니다.

**반대로 "지금 몇 차시를 열었는가"는 반마다 다릅니다.** 1반은 3차시를 푸는 중이고 2반은 아직 2차시일 수 있습니다. 한 반에서 동시에 열 수 있는 차시는 하나뿐입니다.

여기에 하나 더 있습니다.

**응시** — 한 학생이 한 반에서 한 차시를 푼 기록입니다. 그 안에 문제별 응답이 쌓입니다. 점수는 어디에도 저장하지 않고 **읽을 때마다 셉니다.** 그래서 교사가 결과를 고치면 평균까지 바로 따라 움직입니다.

## 3. 화면은 교사와 학생으로 나뉩니다

**네, 크게 둘로 나누는 게 맞습니다.** 같은 서비스지만 사실상 다른 앱입니다.

| | 교사 | 학생 |
|---|---|---|
| 하는 일 | 만들고, 열고, 지켜보고, 관리한다 | 푼다, 본다 |
| 쓰는 시간 | 수업 준비 + 수업 중 | 수업 중 몇 분 |
| 화면 | 넓은 관리 화면, 표와 대시보드 | 한 번에 문제 하나 |
| 로그인 | 이메일 | 아이디 |
| 경로 | `/api/v1/teacher/**` | `/api/v1/**` |

경로부터 갈라져 있고 권한도 서버가 분리해서 막습니다. 교사 경로는 교사 토큰이 아니면 아예 들어갈 수 없습니다. 코드도 두 묶음으로 나누는 편이 자연스럽습니다.

여기에 **관리자 화면**이 따로 있습니다. 경로는 `/api/v1/admin/**`이고 `app_metadata.role`이 `admin`인 토큰만 들어갑니다. 관리자는 교사 API를 쓰지 못하고 교사도 관리자 API를 쓰지 못합니다. 9장에서 다룹니다.

다만 **공통으로 쓰는 것**이 있습니다 — 로그인 처리, 에러 표시, 학교 검색. 이건 아래 4장입니다.

## 4. 공통

### 로그인은 서버가 하지 않습니다

로그인과 토큰 발급은 전부 **Supabase Auth**가 합니다. 회원가입도 프론트가 Supabase에 직접 요청합니다. 예외는 교사가 자기 반 학생 계정을 만드는 경우 하나이고, 이때만 서버 API를 부릅니다(5-3). 프론트가 Supabase에 직접 요청해 토큰을 받고, 우리 서버에는 그 토큰을 헤더에 실어 보냅니다.

```
Authorization: Bearer <access_token>
```

서버는 토큰을 검증하고 그 안의 사용자 식별자만 꺼내 씁니다. 비밀번호는 서버에 없습니다.

**교사와 학생을 가르는 건 토큰 안의 `app_metadata.role`입니다.** 값이 `teacher`면 교사, `admin`이면 관리자, 없으면 학생이거나 아직 승인받지 않은 교사 신청자입니다. 이 값은 사용자가 바꿀 수 없는 영역에 있어야 합니다 — `user_metadata`에 넣으면 학생이 스스로 교사가 될 수 있습니다.

토큰은 1시간이면 만료됩니다. 갱신 처리가 필요합니다.

### 학생은 아이디로 로그인합니다

Supabase는 이메일로만 로그인을 받습니다. 그래서 **프론트가 학생이 정한 아이디를 이메일 모양으로 바꿔서** 보냅니다. 학생 화면에는 아이디만 보입니다. 학번(학년·반·번호)은 로그인과 상관없이 가입 정보로만 저장합니다.

```
{아이디}@{도메인}
kim_01  →  kim_01@students.roma-frihet.app
```

- 아이디 규칙은 `^[a-z][a-z0-9_]{3,19}$`입니다. 영문 소문자로 시작하고 소문자·숫자·밑줄만 써서 4~20자입니다. 화면에서 먼저 검사하세요. 대문자를 넣으면 소문자로 바꿔 보내고, 서버도 소문자로 저장합니다.
- 도메인은 서버 설정과 **반드시 같아야 합니다**. 기본값은 `students.roma-frihet.app`입니다.
- 학생이 스스로 가입할 때 서버는 Supabase 계정을 만들지 않고, 가입 정보를 저장할 때 토큰의 이메일에서 아이디를 읽습니다. 학생 도메인이 아니거나 아이디 규칙에 맞지 않으면 `SP004`, 이미 쓰는 아이디면 `SP005`(409)입니다. 요청 본문에는 아이디를 넣지 않습니다.
- **아이디 중복을 미리 확인하는 서버 API는 없습니다.** Supabase `signUp`이 "이미 가입된 이메일" 오류를 돌려주면 "이미 사용 중인 아이디입니다"로 안내하세요. `SP005`는 그 사이에 같은 아이디가 저장된 드문 경우입니다.
- 같은 학년·반·번호의 학생이 여럿 가입할 수 있습니다. 학번은 아이디가 아니므로 해마다 같은 번호가 겹쳐도 괜찮습니다.
- `POST /api/v1/student-profiles`와 `GET /api/v1/student-profiles/me` 응답에는 `loginId`(소문자 아이디), `studentCode`, `isTeacherConfirmed`가 들어 있습니다.
- 아이디는 로그인에 쓰는 값이라 남에게 알리지 않습니다. **친구나 다른 사람에게 학생을 알려 줄 때는 `studentCode`(6자 고유 코드)를 보여 줍니다.** 학년이나 아이디를 바꿔도 코드는 그대로입니다. 코드로 학생을 찾는 API는 없습니다.

### 가입은 두 단계입니다

학생이 스스로 가입할 때와 교사 신청 이야기입니다. 교사가 만든 학생 계정은 두 단계가 이미 끝나 있습니다.

Supabase 계정을 만드는 것과, 우리 서버에 이름·학교·학년·반·번호를 저장하는 것은 **별개 요청**입니다.

중간에 끊기면 계정만 있고 정보가 없는 상태가 됩니다. 이때 `GET /api/v1/student-profiles/me`의 `profile`이 `null`로 내려오므로, **로그인 직후 이 값을 확인해 비어 있으면 가입 정보 입력 화면으로 보냅니다.** 교사도 똑같이 `GET /api/v1/teacher/mypage`로 확인합니다.

### 에러는 한 가지 모양입니다

```json
{
  "status": 400,
  "title": "STUDENT_LOGIN_EMAIL_MISMATCH",
  "detail": "학생 아이디 계정으로 가입해야 합니다.",
  "code": "SP004",
  "instance": "/api/v1/student-profiles"
}
```

- `detail`은 **사용자에게 그대로 보여 줘도 되는 한국어 문장**입니다.
- `code`는 분기용입니다. 접두어로 도메인을 알 수 있습니다 — `C` 공통, `AU` 인증, `CL` 반·합류, `CO` 수업, `LS` 차시·문제·응시, `SP` 학생 가입 정보, `SA` 교사가 만드는 학생 계정, `ST` 파일, `TA` 교사 가입 신청, `AD` 관리자, `SC` 학교.
- 전체 목록은 `common/exception/ErrorCode.kt`에 있습니다.

### 학교 검색과 고르기

학교는 **NEIS 교육정보 개방포털**의 전국 학교 목록(약 1만 2천 곳)을 서버가 받아 둔 것에서 찾습니다. 초·중·고, 특수학교, 각종학교가 모두 나옵니다. 둘 다 로그인 전에 부릅니다. 목록은 관리자가 관리자 화면에서 눌러서 다시 받습니다(9-6).

| | API |
|---|---|
| 검색 | `GET /api/v1/schools?keyword=다원&includeClosed=` (두 글자 이상, 최대 20개) |
| 고르기 | `POST /api/v1/schools` `{"officeCode": "J10", "schoolCode": "7679399"}` → 우리 학교 `id` |

1. 이름이 같은 학교, 이름으로 시작하는 학교, 이름이 들어간 학교 순으로 내려옵니다. 검색 결과에는 `name`, `region`(시도), `address`, `kind`(`ELEMENTARY` 초, `MIDDLE` 중, `HIGH` 고, `SPECIAL` 특수, `OTHER` 각종학교 등)가 옵니다. **같은 이름의 학교가 지역마다 있으니** 지역과 주소를 함께 보여 주세요.
2. 사용자가 학교를 **고르는 순간** 고르기 API를 부릅니다. 받아 둔 목록에서 우리 학교 `id`를 돌려줍니다. 같은 학교를 다시 고르면 같은 `id`입니다. 목록을 한 번도 받지 않은 서버(첫 배포 직후)에서만 NEIS로 확인해 저장합니다.
3. 그 `id`를 가입 정보·교사 신청·수업 만들기에 `schoolId`로 넘깁니다. 학생 로그인 아이디에는 학교가 들어가지 않으므로, 학생은 계정을 만든 뒤 가입 정보를 저장하기 전에 고르면 됩니다.

- 목록을 받아 둔 뒤에는 검색 결과에 항상 `id`가 붙어 옵니다. 고르기 API를 불러도 같은 `id`를 바로 돌려주므로 지금처럼 부르면 됩니다. 목록을 한 번도 받지 않은 서버에서는 검색이 NEIS를 바로 찾고, 이때 `id`가 `null`인 학교는 고르기로 등록합니다.
- **학년은 학교종류를 따릅니다.** 초등학교는 1~6학년, 중·고등학교는 1~3학년, 특수·각종학교는 1~6학년입니다. 학생 가입 정보와 수업 만들기에서 벗어나면 `SC002`입니다.
- 목록을 받아 둔 뒤에는 목록에 없는 학교코드로 고르면 NEIS를 확인하지 않고 바로 `404`입니다. 검색에 나온 학교만 고를 수 있으니 보통은 생기지 않고, 생기면 "학교를 다시 검색해 주세요"로 안내하세요. 마지막 동기화 뒤 새로 생긴 학교는 관리자가 다시 동기화할 때까지 검색에 나오지 않습니다.
- 목록을 받기 전에 NEIS가 응답하지 않으면 `SC001`입니다. "잠시 뒤 다시 시도"로 안내하세요.
- **폐교로 표시된 학교는 기본 검색에서 빠집니다.** 학생 로그인은 아이디만 쓰므로 로그인 화면에는 학교 검색이 필요 없습니다. 가입 화면과 교사 신청은 `includeClosed`를 비워 폐교한 학교를 고르지 못하게 합니다. 폐교 학교를 보여 줘야 하는 화면에서 `includeClosed=true`로 찾으면 응답의 `isClosed`가 `true`일 때 "(폐교)"처럼 표시해 주세요.

## 5. 교사 여정

### 5-1. 처음 들어왔을 때

교사는 이메일로 가입하고 **관리자 승인을 받은 뒤** 교사 화면에 들어옵니다.

1. Supabase `signUp`으로 이메일 계정을 만듭니다. 이때는 역할이 없습니다.
2. 로그인해서 `PUT /api/v1/teacher-applications/me`로 이름과 학교를 보냅니다. 상태는 `PENDING`입니다.
3. 관리자가 승인하면 서버가 Supabase에 `role=teacher`를 넣고, 신청한 이름과 학교로 교사 정보도 저장합니다.
4. **이미 받은 토큰에는 역할이 없습니다.** 신청자 화면에서 `GET /api/v1/teacher-applications/me`가 `APPROVED`이면 `supabase.auth.refreshSession()`을 불러 새 토큰을 받고 교사 화면으로 보냅니다.

로그인 화면은 학생용(`/login`, 아이디)과 교사용(`/teacher/login`, 이메일)이 따로 있습니다. 관리자도 교사 로그인을 씁니다. 교사 로그인 직후 분기는 이렇게 합니다.

| 토큰의 role | 할 일 |
|---|---|
| `admin` | 관리자 화면 |
| `teacher` | 교사 화면 (`GET /api/v1/teacher/mypage`의 `profile`이 비어 있으면 정보 입력) |
| 없음 | 교사 신청 화면. `GET /api/v1/teacher-applications/me`를 보고, 신청이 있으면 상태 화면, 없으면 신청 폼 |

교사 로그인에 학생 도메인 이메일(학생 계정)을 넣으면 화면에서 먼저 막고 학생 로그인으로 안내합니다. 그래도 학생 세션으로 신청 API를 부르면 서버가 `TA004`로 막습니다. 학생 로그인은 `GET /api/v1/student-profiles/me`의 `profile`이 비어 있으면 가입 정보 입력으로 보냅니다(4장 "가입은 두 단계입니다").

신청 상태 화면에서 보여 줄 것입니다.

| status | 화면 |
|---|---|
| `PENDING` | 승인을 기다리는 중. 대기 중에는 같은 API로 이름과 학교를 고칠 수 있습니다 |
| `APPROVED` | 세션을 갱신하고 교사 화면으로 |
| `REJECTED` | `rejectReason`을 보여 주고 다시 신청할 수 있게 합니다 |
| `REVOKED` | 관리자가 권한을 거뒀습니다. 다시 신청하면 `TA001`이니 신청 폼 대신 관리자에게 문의하라고 안내합니다 |

신청 API의 오류는 이렇습니다. 화면은 `detail`을 그대로 보여 주면 됩니다.

| code | 언제 |
|---|---|
| `TA001` | 이미 승인됐거나 권한을 거둔 계정, 또는 신청 기능 전에 등록한 교사가 신청함 |
| `TA004` | 학생 도메인 이메일이거나 학생 가입 정보가 있는 계정 |
| `TA005` | 이메일이 없는 계정(이메일로 가입하지 않음) |

**이메일 인증은 나중에 붙입니다.** Supabase의 Confirm email은 켜지 않습니다. 학생은 받을 수 없는 내부 주소로 가입하므로 켜면 학생 가입이 막힙니다. 대신 교사 신청에만 인증 단계를 따로 둘 예정이고, 인증을 마치면 신청의 `emailVerifiedAt`이 채워집니다. 서버가 `TEACHER_REQUIRE_EMAIL_VERIFIED=true`가 되면 인증하지 않은 신청은 승인하지 않습니다(`TA003`). 화면은 지금 `emailVerifiedAt`을 무시해도 됩니다.

| | API |
|---|---|
| 교사 가입 신청 (처음, 수정, 재신청) | `PUT /api/v1/teacher-applications/me` |
| 내 신청 | `GET /api/v1/teacher-applications/me` |

승인을 받으면 정보가 이미 저장되어 있습니다. 바꾸려면 마이페이지에서 고칩니다.

그다음 **수업이 하나도 없는 상태**로 시작합니다. 이게 정상입니다. 대시보드가 빈 화면이 아니라 **안내 화면**이 되어야 합니다. 서버가 어디까지 했는지 알려 줍니다.

```
GET /api/v1/teacher/courses/{courseId}/dashboard  →  setup
  hasClassroom      반을 만들었나
  hasLesson         차시를 만들었나
  hasQuestion       문제를 넣었나
  hasOpenedLesson   한 번이라도 차시를 열었나
```

이 네 개로 "다음에 할 일"을 짚어 주면 됩니다.

**과목은 학교급을 따릅니다.** 마이페이지 `profile.schoolLevel`(`ELEMENTARY`·`MIDDLE`·`HIGH`)을 과목 목록 API에 넘깁니다. 특수학교와 각종학교는 `schoolLevel`이 `null`이라 정해진 목록이 없으니, 수업을 만들 때 교사가 초·중·고 중에서 고르게 해 주세요.

| | API |
|---|---|
| 내 정보 저장 | `PUT /api/v1/teacher/profile` |
| 과목 목록 | `GET /api/v1/teacher/subjects?schoolLevel=` |
| 마이페이지 | `GET /api/v1/teacher/mypage` |

### 5-2. 수업과 반 만들기

**수업은 학년도 + 학년 + 과목입니다.** 같은 과목이라도 학년이 다르면 다른 수업이고, 해가 바뀌면(3월) 같은 학년·과목도 새 수업을 만듭니다. `schoolYear`를 비우면 서울 기준 오늘의 학년도입니다(1~2월은 전년도). 한 교사가 1학년 공통과학과 2학년 지구과학을 동시에 맡을 수 있습니다.

과목은 2022 개정 교육과정 목록에서 고릅니다. 직접 입력이 아니라 **선택**입니다.

**반은 번호입니다.** "1반", "2반"처럼 숫자만 받습니다 (1~20). 반 이름을 자유 입력으로 두지 않습니다.

| | API |
|---|---|
| 과목 목록 | `GET /api/v1/teacher/subjects?schoolLevel=MIDDLE` |
| 수업 생성 | `POST /api/v1/teacher/courses` |
| 내 수업 목록 | `GET /api/v1/teacher/courses` |
| 수업 학년도 수정 | `PATCH /api/v1/teacher/courses/{courseId}` |
| 수업 삭제 | `DELETE /api/v1/teacher/courses/{courseId}` |
| 반 생성 | `POST /api/v1/teacher/classrooms` |
| 내 반 목록 | `GET /api/v1/teacher/classrooms` |
| 반 삭제 | `DELETE /api/v1/teacher/classrooms/{classroomId}` |

수업 학년도 수정의 본문은 `{ "schoolYear": 2027 }`입니다. `schoolYear`는 필수이고 2000~2100만 받습니다(벗어나거나 빠지거나 `null`이면 400). 다른 교사의 수업이면 404입니다. 같은 교사에게 같은 학년도·학년·과목의 수업이 이미 있으면 409 `CO001`("같은 학년도에 같은 학년과 과목의 수업이 이미 있습니다.")입니다. 생성도 같은 경우 `CO001`입니다. 지금 값과 같은 학년도로 보내도 오류가 아닙니다. 응답은 수정된 수업 한 건(목록 행과 같은 모양)입니다.

수업 목록과 마이페이지는 `schoolYear` 내림차순 → 학년 → 과목 순이고, 내 반 목록(`/teacher/classrooms`)과 학급 관리 반 목록(summaries)의 각 항목에도 `schoolYear`가 있습니다. 반 목록과 summaries의 순서는 기존과 같습니다.

**삭제하면 안에 있는 것이 함께 사라집니다.** 비어 있지 않아도 지울 수 있습니다.

- 반을 지우면 → 그 반의 학생 연결, 연 기록, 응시와 점수
- 수업을 지우면 → 그 수업의 반 전부(위 포함), 차시, 문제

학생 계정과 가입 정보는 남습니다. 연결만 끊깁니다. 교사가 만든 계정까지 지우려면 **반을 지우거나 내보내기 전에** 계정 삭제(5-3)를 해야 합니다. 반에서 빠진 학생은 교사가 지울 방법이 없습니다.

되돌릴 수 없으므로 **화면에서 확인을 받아야 합니다.** 무엇이 몇 개 사라지는지 숫자로 보여 주세요. 반 수와 차시 수는 `GET /api/v1/teacher/mypage`, 학생 수는 `GET /api/v1/teacher/classrooms`에 이미 들어 있어 따로 부를 API는 없습니다.

### 5-3. 학생 모으기

교사가 **합류 코드**를 발급하면 화면에 코드가 뜹니다. 학생이 그 코드를 입력하면 바로 연결됩니다.

**승인 절차는 없습니다.** 코드를 아는 사람은 그대로 들어옵니다. 대신 코드가 **5분 뒤 만료**되고, 다시 발급하면 이전 코드는 즉시 무효가 됩니다. 수업 시작할 때 띄워 두는 용도입니다.

화면에 남은 시간을 보여 주는 게 좋습니다. 잘못 들어온 학생은 교사가 내보낼 수 있고, 그 반에서 푼 기록도 함께 지워집니다.

| | API |
|---|---|
| 코드 발급 | `POST /api/v1/teacher/classrooms/{classroomId}/join-code` |
| 코드 끄기 | `DELETE /api/v1/teacher/classrooms/{classroomId}/join-code` |
| 반 학생 목록 | `GET /api/v1/teacher/classrooms/{classroomId}/students` |
| 학생 내보내기 | `DELETE /api/v1/teacher/classrooms/{classroomId}/memberships/{membershipId}` |

반 학생 목록의 각 학생에는 `studentCode`, `loginId`, `isTeacherConfirmed`도 있습니다.

| 필드 | 값 |
|---|---|
| `studentCode` | 6자 고유 코드. 가입 정보가 없으면 `null` |
| `loginId` | **이 교사가 만든 계정만** 값이 있습니다. 스스로 가입했거나 다른 교사가 만든 학생은 `null` |
| `isTeacherConfirmed` | 어느 교사든 동의를 확인하고 만든 계정이면 `true`. "선생님 확인" 표시에 씁니다 |

#### 교사가 학생 계정 만들기

만 14세 미만은 스스로 가입할 수 없어 교사가 계정을 만들어 아이디와 비밀번호를 나눠 줍니다. 만든 학생은 합류 코드 없이 바로 그 반에 들어갑니다.

| | API |
|---|---|
| 계정 일괄 생성 | `POST /api/v1/teacher/classrooms/{classroomId}/student-accounts` → 200 |
| 계정 삭제 | `DELETE /api/v1/teacher/classrooms/{classroomId}/student-accounts/{membershipId}` → 204 |

요청과 응답 예시입니다.

```json
{
  "consentFormVersion": "1.0",
  "students": [
    {"grade": 2, "classNumber": 1, "seatNumber": 7, "name": "홍길동", "consentConfirmed": true},
    {"grade": 2, "classNumber": 1, "seatNumber": 8, "name": "파란고래", "consentConfirmed": true}
  ]
}
```

```json
{
  "created": [
    {
      "rowIndex": 0,
      "name": "홍길동",
      "grade": 2,
      "classNumber": 1,
      "seatNumber": 7,
      "loginId": "otter4821",
      "password": "h7k2m9qd",
      "studentCode": "K7M3PX",
      "membershipId": 31
    }
  ],
  "failed": [
    {"rowIndex": 1, "code": "AU003", "message": "인증 서비스를 사용할 수 없습니다."}
  ]
}
```

**보내기 전**

- 한 요청에 1~20명입니다. 더 많으면 20명씩 나눠 **차례로** 보냅니다. 앞 요청의 응답을 받은 뒤 다음을 보냅니다.
- `grade`는 1~6, `classNumber`와 `seatNumber`는 1~99입니다. 학교에 없는 학년은 그 행만 `SC002`입니다.
- `name`은 1~50자이고 공백만 있거나 탭·줄바꿈 같은 제어 문자가 있으면 400입니다. 표에서 붙여 넣는다면 먼저 지워 주세요. 앞뒤 공백은 서버가 지웁니다.
- 이름 칸에는 "이름 또는 별칭. 실명이 아니어도 됩니다."라고 안내합니다. 학생 가입 화면도 같습니다.
- 값 하나라도 틀리면 요청 전체가 400 `C001`이고 아무도 만들어지지 않습니다.

**동의 확인**

- 동의서 원문은 [docs/consent/student-privacy-consent-form.md](../consent/student-privacy-consent-form.md)입니다. 인쇄 화면은 프런트가 만듭니다. 지금은 법률 검토 전 초안이라 빈칸을 채우고 검토를 마치기 전에는 배부하지 않습니다.
- `consentFormVersion`에는 화면에 쓴 동의서의 버전을 보냅니다. 현재 값은 `1.0`입니다. `SA002`면 동의서가 바뀐 것이니 새 동의서로 다시 받게 합니다.
- **학생마다** 체크를 받고 기본값은 꺼 둡니다. 전체 선택은 두지 않습니다. 문구는 이렇습니다.

  > 이 학생의 보호자(만 14세 이상이면 학생 본인)에게 개인정보 동의서(버전 1.0)를 전달했고, 서명된 동의서를 받아 보관하고 있습니다.

- 체크하지 않은 행은 보내지 않습니다. `consentConfirmed`가 `true`가 아닌 학생이 하나라도 있으면 요청 전체가 400입니다.

**응답 처리와 다시 보내기**

- `rowIndex`는 **그 요청의** `students`에서 0부터 센 위치입니다. 나눠 보냈거나 일부만 다시 보냈다면 화면의 행과 다시 맞춰야 합니다.
- 200이어도 `failed`를 확인합니다. `created`에 있는 학생은 다시 보내지 말고 `failed`의 학생만 다시 보냅니다. 같은 학생을 다시 보내면 **계정이 하나 더 생깁니다.** 서버는 중복을 찾지 않습니다.

| failed의 code | 뜻 | 할 일 |
|---|---|---|
| `SC002` | 이 학교에 없는 학년 | 학년을 고쳐 다시 보냅니다 |
| `SA001` | 겹치지 않는 아이디를 만들지 못함 | 그대로 다시 보냅니다 |
| `AU003` | 인증 서비스 장애, 또는 생성이 30초를 넘음. 남은 행도 모두 `AU003` | 잠시 뒤 다시 보냅니다 |

| 요청 전체의 결과 | 만든 학생 | 할 일 |
|---|---|---|
| 400 `C001`·`SA002`, 401, 403, 404 | 없음 | 원인을 고쳐 다시 보냅니다 |
| 서버의 5xx 오류 응답(`code`가 있음) | 없음. 드문 예외가 있습니다 | 반 학생 목록을 확인한 뒤 없는 학생만 보냅니다 |
| **응답을 받지 못함**(네트워크 끊김, 시간 초과, `code` 없는 502·504) | **만들어졌을 수 있음** | 바로 다시 보내지 말고 **반 학생 목록을 먼저 확인**합니다 |

- 응답을 못 받았을 때는 서버가 아직 만드는 중일 수 있으니 1분쯤 뒤에 목록을 불러옵니다. 학번과 이름이 같고 `loginId`가 있는 학생은 이미 만들어진 것입니다. 비밀번호는 다시 볼 수 없으므로 **비밀번호 초기화**(5-6)로 새로 받습니다.
- "드문 예외"는 서버가 저장한 직후 DB 연결이 끊긴 경우입니다. 오류 응답이지만 학생이 목록에 보입니다. 이때도 비밀번호 초기화로 해결합니다.
- 이 요청에는 **자동 재시도를 걸지 않습니다.** 서버는 30초가 지나면 새 계정을 더 만들지 않지만 진행 중인 호출까지 기다리므로, 요청 시간 제한은 60초 이상으로 둡니다.

**비밀번호**

- 이 응답에만 있고 다시 조회할 수 없습니다. 아이디와 함께 인쇄하거나 옮겨 적을 수 있는 화면을 보여 주고, 화면을 벗어나기 전에 확인을 받습니다.
- `localStorage`, `sessionStorage`, 오류 수집 도구, 로그에 남기지 않습니다.

**계정 삭제와 내보내기**

| | 내보내기 | 계정 삭제 |
|---|---|---|
| 대상 | 반의 모든 학생 | 이 교사가 만든 계정(`loginId`가 있는 학생) |
| 지워지는 것 | 그 반의 연결과 푼 기록 | 로그인 계정, 가입 정보, 모든 반의 연결과 푼 기록 |
| 학생 로그인 | 계속 됩니다 | 안 됩니다 |

- 삭제 버튼은 `loginId`가 있는 학생에게만 보이고, 되돌릴 수 없으므로 확인을 받습니다.
- `SA003`(409)은 이 교사가 만든 계정이 아닌 경우입니다. 내보내기를 안내합니다.
- `SA004`(409)는 다른 교사의 반에도 있는 학생입니다. 계정은 지울 수 없고 내보내기만 됩니다.
- `AU003` 같은 오류로 실패하면 같은 요청을 다시 보냅니다. 중간까지 지워졌어도 이어서 끝납니다.
- 다시 보낸 요청이 404면 이미 지워진 것입니다. 오류로 보여 주지 말고 반 학생 목록을 새로 불러옵니다.
- 삭제 직전에 학생이 받은 토큰은 만료(최대 1시간)될 때까지 남습니다.

### 5-4. 차시와 문제 만들기

차시 번호는 서버가 매깁니다. 추가하면 마지막 번호 다음입니다.

문제는 **객관식**과 **주관식** 두 종류입니다. 문제마다 이런 것들을 갖습니다.

- 제한 시간 (1~300초) — 이 문제 하나에 주는 시간입니다
- 해설 — 마감 후에만 학생에게 보입니다
- 이미지 — 문제 본문과 보기 각각에 붙일 수 있습니다

더하는 것과 지우는 것의 기준이 다릅니다.

- **이미 연 적 있는 차시에는 문제를 더할 수 없습니다** (`LS004`). 문제가 늘면 점수의 분모가 달라져 먼저 푼 학생과 비교할 수 없게 됩니다.
- **지우는 것은 이어서 풀 학생이 있을 때 막힙니다.** 문제가 사라지면 그 학생이 남은 문제를 건너뛰게 되기 때문입니다. 지금 열려 있으면 `LS024`, 닫았지만 푼 학생이 있는 반을 아직 마감하지 않았으면 `LS025`입니다. 푼 학생이 없으면 닫은 뒤에, 있으면 마감한 뒤에 지울 수 있습니다. 차시를 통째로 지우는 것은 푼 기록까지 함께 사라지므로 닫은 뒤에도 됩니다.
- 푼 학생이 있으면 내용 수정은 되지만 정답이나 보기를 바꾸는 건 막힙니다 (`LS012`).

**푼 학생이 있는 문제를 지우면 그 학생들의 응답도 함께 사라집니다.** 점수는 저장해 두지 않고 남은 응답을 세서 만들므로 분자와 분모가 함께 줄어듭니다. 이미 받아 본 점수가 달라지므로, 지우기 전에 확인을 받는 편이 좋습니다. 차시 목록의 `attemptedStudentCount`가 그 차시를 푼 적 있는 학생 수(수업의 모든 반 합계)이니 확인 문구에 쓰면 됩니다.

**차시를 지우면 그 차시의 문제와 연 기록, 푼 기록까지 함께 사라집니다.** 반이나 수업을 지울 때와 같은 기준입니다. 번호는 당겨지지 않습니다 — 2차시를 지워도 3차시는 그대로 3차시입니다.

| | API |
|---|---|
| 차시 목록 | `GET /api/v1/teacher/courses/{courseId}/lessons` |
| 차시 추가 | `POST /api/v1/teacher/courses/{courseId}/lessons` |
| 차시 이름 수정 | `PATCH /api/v1/teacher/courses/{courseId}/lessons/{lessonNumber}` |
| 차시 삭제 | `DELETE /api/v1/teacher/courses/{courseId}/lessons/{lessonNumber}` |
| 문제 목록 | `GET /api/v1/teacher/courses/{courseId}/lessons/{lessonNumber}/questions` |
| 문제 추가 | `POST /api/v1/teacher/courses/{courseId}/lessons/{lessonNumber}/questions` |
| 문제 상세 | `GET /api/v1/teacher/questions/{questionId}` |
| 문제 수정 | `PUT /api/v1/teacher/questions/{questionId}` |
| 문제 삭제 | `DELETE /api/v1/teacher/questions/{questionId}` |
| 이미지 업로드 | `POST /api/v1/teacher/question-images` (multipart) |
| 차시·문제 복사 | `POST /api/v1/teacher/courses/{courseId}/lessons/{lessonNumber}/copy` |

이미지는 먼저 업로드해서 `imageId`를 받고, 문제를 만들 때 그 id를 넣습니다.

**차시·문제 복사** — `{ "targetCourseId": 3, "targetLessonNumber": null, "questionIds": [11, 12] }`. `targetLessonNumber`를 비우면 대상 수업에 원본 제목으로 새 차시를 만들고, `questionIds`를 비우면 차시 전체를 복사합니다(한 번에 100문제까지). 문제·보기·제한 시간·해설이 대상 차시 맨 뒤에 붙고 학생 풀이 기록은 따라가지 않습니다. 대상 차시가 이미 열렸거나 푼 학생이 있으면 409(`LS004`), 복사할 문제가 없으면 400(`LS023`)입니다.

### 5-5. 수업 중

차시는 **열기 → 마감** 흐름입니다. 중간에 닫을 수도 있습니다.

| 동작 | 뜻 |
|---|---|
| 열기 | 학생이 풀 수 있게 됩니다. 닫았던 차시도 같은 API로 다시 엽니다 |
| 닫기 | 학생에게서 숨깁니다. 다시 열 수 있습니다 |
| 마감 | **되돌릴 수 없습니다.** 학생이 채점 결과와 정답, 해설, 내 점수와 반 평균을 볼 수 있게 됩니다 |

마감은 되돌릴 수 없으니 확인을 한 번 받는 게 좋습니다.

**닫거나 마감해도 이미 문제를 풀고 있던 학생은 그 문제를 끝까지 냅니다.** 새 문제를 시작하는 것만 막힙니다. 화면에서 "지금 n명이 풀고 있습니다"를 보여 주면 교사가 판단하기 좋습니다.

대시보드에는 지금 열려 있는 차시, 반별 진도와 평균, 그리고 **살펴볼 학생**이 올라옵니다.

- `notRespondedStudents` — 차시를 열었는데 아무 답도 하지 않은 학생
- `droppedStudents` — 직전 차시보다 정답률이 20%p 이상 떨어진 학생

| | API |
|---|---|
| 학급 관리 반 목록 | `GET /api/v1/teacher/classrooms/summaries` |
| 대시보드 | `GET /api/v1/teacher/courses/{courseId}/dashboard` |
| 차시 열기 | `POST /api/v1/teacher/classrooms/{classroomId}/lessons/{lessonNumber}/open` |
| 차시 닫기 | `POST .../close` |
| 차시 마감 | `POST .../finish` |
| 열기 예약 · 자동 마감 | `PUT /api/v1/teacher/classrooms/{classroomId}/lessons/{lessonNumber}/schedule` |
| 예약 취소 | `DELETE .../schedule` |
| 차시 문제별 결과 | `GET /api/v1/teacher/courses/{courseId}/lessons/{lessonNumber}/question-stats?classroomIds=` |

**열기 예약과 자동 마감** — `{ "openAt": "2026-11-23T09:10:00+09:00", "finishAt": "2026-11-23T09:25:00+09:00" }`처럼 **시간대를 포함해** 보냅니다. 서버 시계는 UTC라 시간대 없이 보내면 9시간 어긋납니다. 이미 열린 차시는 `finishAt`만 보냅니다(자동 마감). 차시 목록의 반별 상태에 `scheduledOpenAt`, `scheduledFinishAt`이 함께 옵니다.

- 서버는 스케줄러 없이, 시각이 지난 뒤 그 반의 상태를 **처음 읽을 때** 반영합니다. 학생이 차시 목록을 열거나 교사가 화면을 새로 고치면 열립니다.
- 다른 차시가 열려 있으면 예약 열기는 미뤄지고, 그 차시가 닫히거나 마감되면 열립니다.
- **열기 전에 마감 시각까지 지나 버리면 열지 않고 예약을 지웁니다.** 열자마자 마감되면 학생이 풀 수 없고 되돌릴 수 없기 때문입니다. 교사는 직접 열 수 있습니다.
- 교사가 직접 열면 열기 예약이, 직접 마감하면 예약 전체가 지워집니다.

**차시 문제별 결과** — 반마다 차시 상태, 응답 수, 문제별 정답 수와 분포가 옵니다. 객관식은 `options[].count`, 주관식은 `answerTexts`(공백·대소문자를 무시하고 묶은 답, 많은 순)를 씁니다. `classroomIds`를 하나 주면 차시 상세와 수업 중 화면, 여러 개 주면 반 비교, 비우면 그 수업의 모든 반입니다. 수업 중 화면은 이 API를 몇 초마다 다시 부르면 됩니다. 이 수업의 반이 아닌 id는 조용히 빠지니 요청한 반 수보다 적게 올 수 있습니다.

**학급 관리 반 목록** — 교사의 모든 반을 한 번에 줍니다. 반마다 학생 수, 지금 열린 차시(`openLesson`, 없으면 `null`)와 응답 수, 마지막으로 마감한 차시, 최근 차시 평균, 살펴볼 학생 수가 들어 있습니다. 살펴볼 학생은 정답률이 떨어졌거나 지난 차시에 답하지 않은 학생이고, **지금 열려 있는 차시에 아직 답하지 않은 학생은 세지 않습니다**(푸는 중이라서).

### 5-6. 학생 관리

| | API |
|---|---|
| 반 학생 목록·점수 | `GET /api/v1/teacher/classrooms/{classroomId}/students?keyword=` |
| 학생 상세 | `GET /api/v1/teacher/classrooms/{classroomId}/students/{membershipId}` |
| 학생의 차시 풀이 | `GET /api/v1/teacher/classrooms/{classroomId}/students/{membershipId}/lessons/{lessonNumber}/answers` |
| 점수 조회 | `GET /api/v1/teacher/courses/{courseId}/scores` (페이지) |
| 성적 내보내기 (CSV) | `GET /api/v1/teacher/courses/{courseId}/scores/export?sheet=&classroomId=&lessonNumber=` |
| 결과 덮어쓰기 | `PUT /api/v1/teacher/attempt-answers/{attemptAnswerId}/result` |
| 주관식 같은 답 한 번에 인정 | `POST /api/v1/teacher/classrooms/{classroomId}/lessons/{lessonNumber}/questions/{questionId}/answer-overrides` |
| 비밀번호 초기화 | `POST /api/v1/teacher/classrooms/{classroomId}/students/{membershipId}/password-reset` |

**결과 덮어쓰기** — 접속이 끊기는 등 사정이 있을 때 교사가 학생 이야기를 듣고 결과를 바꿉니다. 학생 상세에 문제별 `attemptAnswerId`가 들어 있고, 그걸로 지정합니다. 확정된 문제만 바꿀 수 있고 **학생이 시작조차 하지 않은 문제는 목록에 없습니다** — 교사도 손댈 수 없습니다. 원래 결과는 이력으로 남고, 바뀐 항목은 `isOverridden`으로 표시됩니다.

**학생의 차시 풀이** — 학생 상세의 차시를 골라 부릅니다. 문제 순서대로 **모든 문제**가 오고, 학생이 고른 보기(`selectedOptionId`)와 쓴 답(`answerText`), 정답(객관식 `options[].isCorrect`, 주관식 `acceptedAnswers`), 결과가 들어 있습니다. 결과에는 `RIGHT`/`WRONG`/`NONE` 말고도 `IN_PROGRESS`(푸는 중), `NOT_STARTED`(시작 안 함)가 있습니다. 화면 번호는 `number`(학생이 본 번호, 1부터)를 씁니다. 이미지는 `imageUrl`(10분 유효)입니다. 결과를 고칠 때는 `attemptAnswerId`로 결과 덮어쓰기를 부릅니다.

**주관식 같은 답 한 번에 인정** — 문제별 결과의 `answerTexts[].answerText`를 그대로 `{ "answerText": ..., "result": "RIGHT" }`로 보냅니다. 그 반·차시·문제에서 같은 답(공백·대소문자 무시)을 쓴 학생의 결과가 한 번에 바뀌고 `changedCount`가 옵니다. 취소는 `"result": "WRONG"`입니다. `rightCount == count`면 이미 모두 인정된 답입니다. 호출한 뒤에 같은 답을 낸 학생은 다시 인정해야 합니다(인정 답안 자체를 바꾸지는 않습니다).

**성적 내보내기** — JSON이 아니라 **CSV 파일**(UTF-8 BOM, 엑셀에서 바로 열림)이 옵니다. 파일 이름은 `Content-Disposition`의 `filename*`에 있습니다. `sheet`은 `STUDENT_SCORES`(학생 × 차시 점수), `QUESTION_RATES`(문제별 정답률, 소수 첫째 자리), `ANSWER_SHEET`(학생 × 문제 O/X)이고, 뒤의 둘은 `lessonNumber`가 필요합니다. `classroomId`를 비우면 모든 반입니다.

**비밀번호 초기화** — 임시 비밀번호가 **응답에 한 번만** 내려옵니다. 학생은 새 비밀번호를 정하기 전까지 다른 기능을 쓰지 못합니다(`SP007`, 6-1). 다시 조회할 수 없으니 교사가 받아 적을 수 있게 화면에 크게 보여 주세요. 초기화하면 그 학생은 로그아웃됩니다.

## 6. 학생 여정

### 6-1. 가입과 합류

학생은 두 가지 길로 들어옵니다. **초등학생과 중학교 1·2학년**은 교사가 만들어 준 계정으로 로그인하고(아래 "교사가 만든 계정의 첫 로그인"), **중학교 3학년부터와 고등학교, 특수·각종학교**는 스스로 가입할 수 있습니다.

스스로 가입은 아이디를 정해 Supabase에 가입하고, 이름·학교·학년·반·번호를 저장합니다. 그다음 교사가 띄워 준 **합류 코드**를 입력하면 반에 연결됩니다.

1. 학생이 아이디와 비밀번호를 정하면 `{아이디}@{도메인}`으로 Supabase `signUp`을 부릅니다. 이미 쓰는 아이디면 Supabase가 거절하니 그 오류를 "이미 사용 중인 아이디입니다"로 안내합니다(중복 확인용 서버 API는 없습니다).
2. 로그인 직후 가입 정보를 `POST /api/v1/student-profiles`로 저장합니다. 실패 코드는 `SP004`(학생 아이디 계정이 아님), `SP005`(이미 쓰는 아이디), `SP001`(이미 저장함), `SC002`(이 학교에 없는 학년), `SP006`(스스로 가입할 수 없는 학년)입니다.
   - 본문에 `ageConfirmed: true`가 꼭 있어야 합니다. 없으면 400입니다. "만 14세 이상입니다." 체크를 받고 기본값은 꺼 둡니다.
   - `SP006`(403)은 초등학생 전 학년과 중학교 1·2학년입니다. 가입 정보 저장에서 받으면 Supabase 계정은 이미 만들어진 뒤라 그 아이디가 남습니다. 그러니 **`signUp` 전에** 학교의 `kind`와 학년으로 먼저 막고 "선생님이 만들어 준 계정을 써 주세요"로 안내합니다. 그래도 `SP006`을 받으면 같은 안내를 하고 로그아웃합니다.
   - 학년 수정(`PATCH /api/v1/student-profiles/me`)에서도 나옵니다. 스스로 가입한 학생이 가입할 수 없는 학년으로 바꾸려는 경우입니다. 교사가 만든 학생과 이 확인이 생기기 전에 가입한 학생은 그대로 바꿀 수 있습니다.
3. 해마다 학년·반·번호가 바뀌므로 새 학년도에 `PATCH /api/v1/student-profiles/me`로 고치도록 안내합니다. 이미 합류한 반의 번호(스냅샷)는 바뀌지 않고, 새로 합류하는 반부터 새 번호가 찍힙니다.

승인을 기다리지 않습니다. 넣으면 바로 들어갑니다.

| | API |
|---|---|
| 가입 정보 저장 | `POST /api/v1/student-profiles` |
| 내 가입 정보 | `GET /api/v1/student-profiles/me` |
| 학년·반·번호 수정 | `PATCH /api/v1/student-profiles/me` `{"grade": 3, "classNumber": 2, "seatNumber": 5}` → 가입 정보 (`grade`, `classNumber`, `seatNumber` 모두 필수. 가입 정보가 없으면 `SP003`, 이 학교에 없는 학년이면 `SC002`, 번호는 1 이상) |
| 반 합류 | `POST /api/v1/classroom-memberships` |
| 내 반 목록 | `GET /api/v1/classroom-memberships` |

내 반 목록의 각 항목에는 `schoolYear`와 `openLessonNumber`(지금 열린 차시, 없으면 `null`)가 있습니다. 순서는 학년도 내림차순, 같은 학년도 안에서는 연결 순입니다. 반 합류 응답도 같은 모양입니다. 반 목록 화면에서 `openLessonNumber`가 있으면 "지금 n차시" 배지를 띄우는 용도입니다. 교사의 반 학생 목록(`GET /api/v1/teacher/classrooms/{classroomId}/memberships`)은 같은 응답 모양을 쓰지만 `openLessonNumber`는 항상 `null`입니다.

**임시 비밀번호 상태** — `GET /api/v1/student-profiles/me`의 `mustChangePassword`가 `true`면 교사가 계정을 만들었거나 비밀번호를 초기화한 상태입니다. 로그인 직후 **비밀번호 변경 화면으로 보내세요.** 바꾸면 바로 풀립니다.

**`SP007`(403)** — 비밀번호를 바꾸기 전에는 아래 표의 세 API만 됩니다. 반 목록, 합류, 문제 풀기, 리포트를 포함한 나머지 학생 API는 모두 `SP007`입니다. **어느 API에서든 `SP007`이 오면 비밀번호 변경 화면으로 보내세요.** 쓰는 도중에 교사가 초기화해도 옵니다. API 클라이언트의 공통 오류 처리에 두는 것이 좋습니다. 학교 검색은 막지 않습니다.

| | API |
|---|---|
| 내 가입 정보 | `GET /api/v1/student-profiles/me` |
| 비밀번호 변경 | `PUT /api/v1/student-profiles/me/password` `{"password": "..."}` → 204 (6~72자) |
| 아이디 변경 | `PATCH /api/v1/student-profiles/me/login-id` `{"loginId": "kim_01"}` → 가입 정보 |

#### 교사가 만든 계정의 첫 로그인

1. 받은 아이디와 비밀번호로 로그인합니다. `{아이디}@{도메인}`으로 바꾸는 방식은 같고, 가입 정보와 반 연결은 이미 되어 있습니다.
2. `GET /me`의 `mustChangePassword`가 `true`면 첫 로그인 화면으로 보냅니다.
3. 아이디를 바꾸고 싶으면(선택) `PATCH /me/login-id`를 부른 뒤 `supabase.auth.refreshSession()`을 부릅니다. 지금 세션은 유지되고 새 토큰에 새 아이디가 담깁니다. 다음 로그인부터 옛 아이디는 안 됩니다.
4. 새 비밀번호를 정해 `PUT /me/password`를 부릅니다. **처음 받은 비밀번호와 같은 값은 화면에서 막습니다.** 비밀번호는 서버에 없어 서버는 비교할 수 없고, 같은 값도 받아 줍니다.
5. 비밀번호가 바뀌면 지금 세션은 갱신할 수 없습니다. **지금 아이디와 새 비밀번호로 다시 로그인**합니다(`signInWithPassword`).

아이디 변경은 첫 로그인이 아니어도 언제든 됩니다. 규칙 위반은 400, 이미 쓰는 아이디는 409 `SP005`, 가입 정보가 없으면 409 `SP003`입니다. `AU003`이면 같은 아이디로 다시 시도하게 합니다. 드물게 옛 아이디로 로그인이 안 되면 새 아이디로 로그인해 다시 바꾸면 맞춰집니다.

### 6-2. 문제 풀기

여기가 이 서비스의 핵심이고, 규칙이 가장 빡빡한 곳입니다.

**한 문제씩, 되돌아갈 수 없습니다.**

```
문제 시작  →  (답 고르기, 수시로 임시 저장)  →  제출  →  다음 문제 시작  …  (교사가 마감)  →  채점 결과·정답·해설
```

- **시작하기 전에는 문제 본문이 내려오지 않습니다.** 개수와 제한 시간만 압니다. 미리 보고 준비하면 타이머가 의미가 없기 때문입니다.
- **시간은 "시작" 버튼을 누른 순간부터 흐릅니다.** 다음 문제의 시간은 그 문제를 시작할 때까지 흐르지 않습니다.
- 남은 시간은 `current.remainingMillis`로 내려옵니다. 이걸로 화면 타이머를 돌립니다. 기기 시계를 믿지 마세요.
- 같은 문제를 다시 시작해도 **시간이 늘어나지 않습니다.** 새로고침해도 안전합니다.
- **풀이 중에는 채점 결과와 정답을 숨기고, 교사가 차시를 마감한 뒤에 공개합니다.** 아래 "마감 후 공개"를 보세요.
- 시간을 넘기면 **임시 저장해 둔 답으로 채점**됩니다. 아무것도 없으면 미응답입니다.
- 네트워크가 끊겨 같은 제출이 두 번 가도 안전합니다. 결과가 바뀌지 않습니다.

그래서 화면은 **답을 고를 때마다 임시 저장을 보내는 게 좋습니다.** 학생이 답을 골라 놓고 제출을 못 누른 채 시간이 지나도 그 답이 인정됩니다.

| | API |
|---|---|
| 내 반의 차시 목록 | `GET /api/v1/classrooms/{classroomId}/lessons` |
| 응시 상태 | `GET /api/v1/classrooms/{classroomId}/lessons/{lessonNumber}/attempt` |
| 문제 시작 | `POST .../attempt/questions/{questionIndex}/start` |
| 답 임시 저장 | `PUT .../attempt/questions/{questionIndex}/draft` |
| 제출 | `POST .../attempt/questions/{questionIndex}/submit` |
| 마감 차시 결과 | `GET /api/v1/classrooms/{classroomId}/lessons/{lessonNumber}/result` |

**마감 후 공개** — 응시 API(`GET .../attempt`, `start`, `draft`, `submit`)는 차시가 마감(`FINISHED`)되기 전에는 채점 결과와 정답을 내리지 않습니다. 닫기만 한(`CLOSED`) 차시도 마감 전으로 봅니다.

| 필드 | 마감 전 | 마감 후 |
|---|---|---|
| `last.result` | `null` | 맞음·틀림·미응답 |
| `last.correctOptionId`, `last.correctAnswer`, `last.explanation` | `null` | 보임 |
| `correctCount` | `null`(`DONE`이어도) | 맞힌 개수 |
| `last.selectedOptionId`, `last.answerText`, `last.byTimeout` | 보임 | 보임 |

- **계약이 바뀌었습니다.** `last.result`가 `null`일 수 있습니다. `null`이면 맞고 틀림 대신 "제출 완료 · 정답은 마감 후 공개"처럼 보여 주세요. `DONE`인데 `correctCount`가 `null`이면 "맞힌 개수는 마감 후 공개"로 보여 주세요.
- 마감한 뒤 `GET .../attempt`를 다시 부르면 위 값이 모두 채워져 옵니다.
- 마감 차시 결과(`GET .../result`)와 틀린 문제 모음은 마감한 차시만 다룹니다. 마감할 때 풀고 있던 문제는 제출하거나 시간이 끝날 때까지 결과의 `correctOptionId`, `correctAnswer`, `explanation`이 `null`이고 주관식은 `options`도 비어 있습니다. 틀린 문제 모음에는 확정된 뒤에 나옵니다.
- **동작이 바뀌었습니다.** 이전에는 제출하자마자 결과와 정답이 내려왔습니다. 배포 시점에 이미 열려 있던 차시도 배포 뒤에는 마감 전까지 결과와 정답이 숨겨집니다.

**화면 복원은 응시 상태 하나로 됩니다.** 앱을 껐다 켜도 `GET .../attempt`가 지금 어디인지 알려 줍니다.

| `phase` | 뜻 | 화면 |
|---|---|---|
| `READY` | 다음 문제를 시작할 수 있음 | "시작" 버튼 |
| `IN_QUESTION` | 문제 푸는 중 | 문제 + 타이머 + 임시 저장된 내 답 |
| `DONE` | 이 차시 끝 | 결과 요약 |

`nextIndex`가 다음에 시작할 문제 번호입니다. `start`에는 반드시 이 번호를 넣습니다. 다른 번호를 넣으면 거절됩니다.

### 6-3. 리포트

학생이 자기 기록을 보는 화면입니다.

- 차시별 **내 점수와 반 평균** — 추이 그래프로 그리기 좋습니다. 마감한 차시만 값이 옵니다
- 지금 열린 차시와 내 상태
- **마감한 차시에서 틀린 문제** — 정답과 해설 포함

**마감 전 차시의 틀린 문제는 내려오지 않습니다.** 마감 전에 정답을 공개하지 않는다는 규칙과 같은 이유입니다.

**내 점수와 반 평균도 마감한 차시만 보여 줍니다.** `scores[]`와 `latestScore`에 차시마다 `isScoreVisible`이 옵니다.

- `isScoreVisible=false` — 아직 마감하지 않은 차시입니다. `correctCount`와 `classAverageCorrect`가 모두 `null`입니다. "마감 후 공개"로 표시하세요.
- `isScoreVisible=true`인데 `correctCount=null` — 그 차시를 풀지 않았습니다. "미응시"입니다.
- `isScoreVisible=true`인데 `classAverageCorrect=null` — 응답한 학생이 없습니다.
- 마감하지 않은 차시는 `totalCorrectCount`, `totalQuestionCount` 합계에서 빠집니다. 정답률이 어긋나지 않게 하려는 것입니다.
- **동작이 바뀌었습니다.** 이전에는 열린 차시의 점수와 반 평균도 바로 내려왔습니다. 교사 화면의 반 평균은 마감 전에도 그대로 보입니다.

**반 평균은 주지만 다른 학생이 누구인지는 주지 않습니다.** 이름도 학번도 점수도 내려오지 않습니다. 교사용 응답과 섞어 쓰지 않도록 주의하세요.

| | API |
|---|---|
| 내 학습 리포트 | `GET /api/v1/classrooms/{classroomId}/report` |
| 틀린 문제 모음 | `GET /api/v1/classrooms/{classroomId}/report/wrong-questions` |

## 7. 자주 헷갈리는 것

**점수가 나중에 바뀔 수 있습니다.** 학생이 문제를 열어 두고 돌아오지 않으면, 그 응답은 교사가 화면을 열어 보는 시점에 "시간 초과"로 확정됩니다. 그래서 같은 차시의 평균이 조금 뒤에 달라질 수 있습니다. 캐싱할 때 염두에 두세요.

**응답하지 않은 학생은 평균에서 빠집니다.** 0점으로 세지 않습니다. 점수가 `null`로 내려오면 "미응시"로 표시하고, 0점과 구분해 주세요.

**`membershipId`와 학생은 다릅니다.** 교사 API에서 학생을 가리킬 때는 `membershipId`(그 반에 속한 기록의 id)를 씁니다. 같은 학생이 다른 반에 있으면 다른 값입니다.

**이미지 URL은 만료됩니다.** 서명된 임시 주소로 내려옵니다. 오래 들고 있지 말고 화면을 열 때 다시 받으세요.

## 8. 아직 없는 것

- **어느 반에도 없는 학생 계정 삭제, 학생 탈퇴, 보유기간(1년) 안내와 연장** — 동의서에는 적혀 있지만 아직 API가 없습니다. 학생에게 공개하기 전에 필요합니다.
- **교사 이메일 인증** — 신청에 `emailVerifiedAt` 자리와 승인 전 확인(`TEACHER_REQUIRE_EMAIL_VERIFIED`)만 있습니다. 인증 메일을 보내고 확인하는 API는 아직 없습니다.

- **학습 피드백** — 리포트에 LLM 기반 코멘트를 붙일 예정입니다. 지금은 자리가 비어 있습니다.
- **지역으로 거르기** — 학교 검색은 이름으로만 찾습니다. 결과가 20개를 넘으면 이름을 더 입력해야 합니다.

## 9. 관리자

관리자는 `app_metadata.role=admin`인 계정입니다. 가입 화면은 없고, Supabase SQL Editor에서 직접 넣습니다.

```sql
update auth.users
set raw_app_meta_data = raw_app_meta_data || '{"role":"admin"}'
where email = '관리자 이메일';
```

넣은 뒤 그 계정은 다시 로그인해야 토큰에 역할이 들어갑니다.

### 9-1. 교사 가입 신청

기본 화면은 대기 목록입니다. 오래 기다린 신청부터 내려옵니다.

| | API |
|---|---|
| 신청 목록 | `GET /api/v1/admin/teacher-applications?status=PENDING&page=0&size=20` (status를 비우면 전체) |
| 승인 | `POST /api/v1/admin/teacher-applications/{applicationId}/approve` |
| 거절 | `POST /api/v1/admin/teacher-applications/{applicationId}/reject` `{"reason": "사유"}` (사유는 신청자에게 보입니다) |

- 거절과 권한 회수 상태의 신청도 다시 승인할 수 있습니다. 이미 승인한 신청은 `TA002`입니다.
- 관리자 자신의 신청은 승인하지 못합니다(`AD001`). 다른 관리자 계정의 신청도 승인하지 못합니다(`TA006`). 승인하면 역할이 `teacher`로 바뀌어 관리자 권한을 잃기 때문입니다.
- 이메일 인증을 요구하도록 켠 뒤에는 인증하지 않은 신청을 승인하지 못합니다(`TA003`).

### 9-2. 교사

| | API |
|---|---|
| 교사 목록 | `GET /api/v1/admin/teachers?schoolId=&keyword=&page=&size=` (keyword는 이름이나 이메일 일부, 대소문자 무시. 신청 기록이 없는 예전 교사는 이름으로만 찾힙니다) |
| 권한 회수 | `POST /api/v1/admin/teachers/{teacherUserId}/revoke` |

- `status`가 `APPROVED`면 교사, `REVOKED`면 권한을 거둔 교사입니다. 다시 권한을 주려면 `applicationId`로 승인 API를 부릅니다.
- 신청 기능 전에 등록한 교사는 `email`과 `applicationId`가 `null`입니다. 권한을 거두면 그때 신청 기록이 생깁니다.
- 권한을 거둬도 수업, 반, 기록은 그대로 남습니다.

### 9-3. 학생

| | API |
|---|---|
| 학생 목록 | `GET /api/v1/admin/students?schoolId=&grade=&classNumber=&keyword=&page=&size=` (학교, 학번 순) |
| 비밀번호 초기화 | `POST /api/v1/admin/students/{studentUserId}/password-reset` → `{"temporaryPassword": "..."}` |

임시 비밀번호는 교사 화면과 같이 **한 번만** 내려옵니다. 학생은 새 비밀번호를 정하기 전까지 `SP007`입니다.

### 9-4. 계정 정지

교사와 학생 모두 `userId`로 정지합니다. 목록의 `isSuspended`로 상태를 봅니다.

| | API |
|---|---|
| 정지 | `PUT /api/v1/admin/users/{userId}/suspension` `{"reason": "사유"}` (다시 부르면 사유만 바뀝니다) |
| 해제 | `DELETE /api/v1/admin/users/{userId}/suspension` |

- 정지하면 로그인과 토큰 갱신이 막힙니다. **이미 받은 토큰은 만료(최대 1시간)될 때까지 쓸 수 있습니다.** 권한 회수도 같습니다. 화면에 이 점을 안내해 주세요.
- 자기 계정은 정지하지 못합니다(`AD001`).

### 9-5. 문제

| | API |
|---|---|
| 전체 문제 | `GET /api/v1/admin/questions?schoolId=&subjectId=&teacherUserId=&type=&keyword=&page=&size=` (최근에 만든 순) |
| 문제 삭제 | `DELETE /api/v1/admin/questions/{questionId}` |

- 교사 목록의 `userId`를 `teacherUserId`로 넘기면 그 교사의 문제만 봅니다.
- 이미지만 있는 문제는 `content`가 `null`이고 `hasImage`가 `true`입니다. 목록에는 이미지 주소를 싣지 않습니다.
- 교사 삭제와 같은 규칙입니다. 학생이 푼 기록도 함께 지워지고, 지금 열려 있거나(`LS024`) 푼 학생이 있는데 마감하지 않은(`LS025`) 차시의 문제는 지우지 못합니다. 지우기 전에 확인을 받아 주세요.

### 9-6. 학교 목록과 동기화

동기화한 전국 학교를 페이지로 봅니다. 이름, 지역 순이고 학교마다 교사와 학생 수가 붙습니다.

| | API |
|---|---|
| 학교 목록 | `GET /api/v1/admin/schools?keyword=&region=&kind=&closed=&page=&size=` |
| 지역 목록 | `GET /api/v1/admin/schools/regions` → `["강원특별자치도", "경기도", ...]` (region 거르기 선택지) |

- 응답 행: `id`, `name`, `kind`, `region`, `officeName`, `address`, `officeCode`, `schoolCode`, `isClosed`, `syncedAt`, `teacherCount`, `studentCount`. 페이지 정보는 다른 목록과 같은 `pageInfo`입니다.
- `closed`를 비우면 폐교한 학교도 함께 나옵니다. `true`면 폐교만, `false`면 운영 중만입니다(응답 행의 이름은 `isClosed`).
- 교사·학생 수로 "실제로 쓰는 학교"를 알아볼 수 있습니다. 학교 이름을 누르면 관리자 교사·학생 목록을 그 학교로 걸러 보여 주면 편합니다(`?school=id`).

**동기화**

NEIS에서 전국 학교를 받아 서버에 맞춥니다. 관리자 화면에서 눌러 돌리고, 5~20초 걸립니다. 자동 동기화(Cloud Scheduler)는 지금 쓰지 않습니다. 배포 직후 한 번, 새 학교가 문을 여는 3월과 9월 초에 한 번씩 누릅니다.

| | API |
|---|---|
| 지금 동기화 | `POST /api/v1/admin/schools/sync` |
| 마지막 동기화 | `GET /api/v1/admin/schools/sync` → `{"latest": null 또는 {...}}` |

- 응답: `trigger`(`ADMIN` 관리자, `SCHEDULER` 자동), `status`(`RUNNING` 받는 중, `SUCCEEDED`, `FAILED`), `fetchedCount` 받은 학교, `createdCount` 새로 저장한 학교, `closedCount` 폐교로 표시한 학교, `errorMessage`(실패했을 때), `startedAt`, `finishedAt`(`RUNNING`이면 `null`).
- 시작할 때 `RUNNING`을 먼저 남깁니다. 다른 관리자가 돌리는 중이면 `GET`의 `latest.status`가 `RUNNING`이니 버튼을 막고 "다른 관리자가 받는 중"으로 보여 주세요. 그때 누르면 `SC004`입니다. 화면이 응답을 놓쳤다면(네트워크 끊김 등) `GET`을 다시 불러 결과를 확인합니다.
- 같은 학교코드면 `id`가 그대로라 기존 가입자는 영향이 없습니다. 이번에 빠진 학교는 폐교로 표시해 검색에서 숨깁니다. 한 번에 너무 많이(5% 넘게) 빠지면 NEIS 쪽 이상으로 보고 폐교 표시를 건너뜁니다.
- 실패하면 학교 목록은 바꾸지 않고 `FAILED`로 남깁니다. NEIS 키가 없으면 `SC003`(503), 이미 돌고 있으면 `SC004`, NEIS 장애면 `SC001`입니다.
- 화면에는 마지막 동기화 시각과 결과, "지금 동기화" 버튼을 두면 됩니다. 버튼은 끝날 때까지 다시 누르지 못하게 해 주세요.
