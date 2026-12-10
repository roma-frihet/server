# 배포

GitHub Actions로 빌드하고 GCP Cloud Run에 배포한다. DB와 Auth는 Supabase를 쓴다.

| 워크플로 | 실행 시점 | 하는 일 |
|---|---|---|
| `ci.yml` | PR, `develop`/`release/**`/`production` push | `./gradlew check` |
| `deploy.yml` | Actions 탭 → Deploy → **Run workflow** | `check` → 이미지 빌드 → Artifact Registry 푸시 → Cloud Run 배포 → 헬스 체크 |

## 브랜치 흐름

```
feature/* ──PR──▶ develop ──▶ release/x.y.z ──PR──▶ production ──▶ Deploy 실행 + 승인
                  (기본 브랜치)
```

- 작업은 `develop`에서 `{type}/{설명}` 브랜치를 만들어 `develop`에 PR로 병합한다.
- production 환경에는 `production` 브랜치만 배포할 수 있다. 다른 브랜치로 실행하면 GitHub가 거부한다.
- `production`에 병합해도 자동 배포되지 않는다. 배포는 항상 Deploy 워크플로를 직접 실행하고 승인해야 진행된다.
- `main`은 쓰지 않는다.

## 릴리즈 절차

### 1. 릴리즈 브랜치 만들기

```bash
git switch develop && git pull
git switch -c release/1.0.0
git push -u origin release/1.0.0
```

릴리즈 브랜치에서는 버그 수정만 한다. 새 기능은 `develop`으로 보낸다.

### 2. production에 병합

GitHub에서 `release/1.0.0` → `production` PR을 만들고, CI가 통과하면 병합한다.

```bash
gh pr create --base production --head release/1.0.0 --title "release: 1.0.0"
```

릴리즈 브랜치에서 고친 내용이 있으면 `release/1.0.0` → `develop` PR도 만들어 되돌려 넣는다.

### 3. Deploy 실행

Actions 탭 → **Deploy** → **Run workflow**

| 항목 | 값 |
|---|---|
| Use workflow from | **`production`** (기본값이 `develop`이므로 꼭 바꾼다) |
| 배포 환경 | `production` |

CLI로는 `gh workflow run deploy.yml --ref production -f environment=production`이다.

### 4. 승인

실행 화면 위쪽의 **Review deployments** → `production` 체크 → **Approve and deploy**. 승인자는 Settings → Environments → `production` → Required reviewers에서 관리한다.

### 5. 확인

- 워크플로의 마지막 단계(헬스 체크)가 통과하면 배포가 끝난 것이다. 5~8분 걸린다.
- 서비스 주소는 실행 요약의 `production` 링크나 Cloud Run 콘솔에서 확인한다.
- 필요하면 `git tag v1.0.0 origin/production && git push origin v1.0.0`으로 태그를 남긴다.

## 긴급 수정 (hotfix)

`develop`에 아직 내보내지 않을 코드가 있을 때는 `production`에서 바로 브랜치를 만든다.

1. `production`에서 `hotfix/1.0.1`을 만들어 수정한다.
2. `hotfix/1.0.1` → `production` PR을 병합하고 3~5단계대로 배포한다.
3. `hotfix/1.0.1` → `develop` PR도 병합해 수정이 빠지지 않게 한다.

## 롤백

Cloud Run은 이전 리비전을 남겨 두므로 트래픽만 되돌리면 된다. 콘솔에서는 Cloud Run → `server-prod` → **리비전** → **트래픽 관리**에서 이전 리비전에 100%를 준다.

```bash
gcloud run revisions list --service server-prod --region asia-northeast3
gcloud run services update-traffic server-prod --region asia-northeast3 --to-revisions <이전 리비전>=100
```

Flyway 마이그레이션은 되돌아가지 않는다. 이전 리비전은 새 스키마 위에서 뜨므로, 테이블이나 컬럼 추가만 있었다면 괜찮지만 이름 변경이나 삭제가 있었다면 이전 코드가 기동하지 못한다(`ddl-auto: validate`). 이때는 롤백 대신 수정 릴리즈를 낸다.

롤백한 뒤 다음 배포를 하면 새 리비전에 트래픽이 다시 100% 간다.

## 문제 해결

| 증상 | 원인과 조치 |
|---|---|
| Run workflow 버튼이 없다 | `deploy.yml`이 기본 브랜치(`develop`)에 없다 |
| 실행 직후 "Branch is not allowed to deploy" | 브랜치를 `production`이 아닌 것으로 골랐다. Use workflow from을 `production`으로 바꾼다 |
| `Waiting`에서 멈춰 있다 | 승인 대기 상태다. Review deployments에서 승인한다 |
| GCP 인증 단계 실패 | Environment 변수 `GCP_WORKLOAD_IDENTITY_PROVIDER`, `GCP_DEPLOYER_SERVICE_ACCOUNT` 오타이거나 Workload Identity 바인딩이 빠졌다 (아래 1번) |
| Cloud Run 배포 단계에서 리비전이 준비되지 않는다 | 앱이 기동하지 못했다. Cloud Run → `server-prod` → 로그에서 Flyway나 DB 연결 오류를 확인한다 |
| DB 연결 시간 초과 | `DB_URL`이 Direct connection(`db.<ref>.supabase.co`)이다. Session pooler 주소로 바꾼다 (아래 2번) |
| 로그에 `Found non-empty schema(s) "public" but no schema history table` | Supabase가 `public`에 만든 객체(automatic RLS의 `rls_auto_enable` 함수 등) 때문이다. `application.yml`의 `baseline-on-migrate: true`, `baseline-version: 0`으로 처리한다. `baseline-version`을 빼면 기본값 1이 되어 `V1.0.0`을 건너뛰므로 지우지 않는다 |
| 앱 로그 보기 | Cloud Shell에서 `gcloud logging read 'resource.type="cloud_run_revision" AND resource.labels.service_name="server-prod"' --freshness 1h --limit 200 --order asc --format 'value(textPayload)'` |
| 헬스 체크만 실패 | 콜드스타트가 길었을 수 있다. 서비스 주소의 `/actuator/health`를 직접 열어 본다 |

## 최초 설정

아래 1~3은 환경을 처음 만들 때 한 번만 한다.

## 환경 구성

환경마다 GitHub Environment 하나, Cloud Run 서비스 하나, Supabase 프로젝트 하나를 둔다. 워크플로는 같고 Environment 변수만 다르다.

| | production | development (나중에) |
|---|---|---|
| GitHub Environment | `production` | `development` |
| Cloud Run 서비스 | `server-prod` | `server-dev` |
| 배포 브랜치 | `production` | `develop` |
| 승인 | 필요 | 불필요 |

development를 추가할 때는 아래 설정을 `server-dev` 이름으로 반복하고, `deploy.yml`의 `push` 주석을 푼다.

## 1. GCP 최초 설정 (환경마다 1회)

```bash
PROJECT_ID=<gcp-project-id>
PROJECT_NUMBER=$(gcloud projects describe "$PROJECT_ID" --format 'value(projectNumber)')
REGION=asia-northeast3          # 서울. Supabase 프로젝트도 같은 지역에 둔다
SERVICE=server-prod
GITHUB_REPO=roma-frihet/server

gcloud config set project "$PROJECT_ID"
gcloud services enable run.googleapis.com artifactregistry.googleapis.com \
  secretmanager.googleapis.com iamcredentials.googleapis.com

# 이미지 저장소 (환경끼리 공유해도 된다)
gcloud artifacts repositories create server --repository-format docker --location "$REGION"
```

### 서비스 계정

GitHub가 쓰는 배포용 계정과 Cloud Run 컨테이너가 쓰는 실행용 계정을 나눈다.

```bash
gcloud iam service-accounts create github-deployer
gcloud iam service-accounts create "$SERVICE-runtime"

DEPLOYER=github-deployer@$PROJECT_ID.iam.gserviceaccount.com
RUNTIME=$SERVICE-runtime@$PROJECT_ID.iam.gserviceaccount.com

# --allow-unauthenticated로 공개 IAM 정책을 거는 데 run.admin이 필요하다
gcloud projects add-iam-policy-binding "$PROJECT_ID" --member "serviceAccount:$DEPLOYER" --role roles/run.admin
gcloud projects add-iam-policy-binding "$PROJECT_ID" --member "serviceAccount:$DEPLOYER" --role roles/artifactregistry.writer
gcloud iam service-accounts add-iam-policy-binding "$RUNTIME" --member "serviceAccount:$DEPLOYER" --role roles/iam.serviceAccountUser
```

### Workload Identity Federation

서비스 계정 키 파일 없이 GitHub OIDC 토큰으로 인증한다. 이 저장소에서 온 토큰만 받는다.

```bash
gcloud iam workload-identity-pools create github --location global
gcloud iam workload-identity-pools providers create-oidc github \
  --location global --workload-identity-pool github \
  --issuer-uri https://token.actions.githubusercontent.com \
  --attribute-mapping "google.subject=assertion.sub,attribute.repository=assertion.repository" \
  --attribute-condition "assertion.repository=='$GITHUB_REPO'"

gcloud iam service-accounts add-iam-policy-binding "$DEPLOYER" \
  --role roles/iam.workloadIdentityUser \
  --member "principalSet://iam.googleapis.com/projects/$PROJECT_NUMBER/locations/global/workloadIdentityPools/github/attribute.repository/$GITHUB_REPO"
```

### 비밀값 (Secret Manager)

이름은 `{서비스명}-{키}`다. 값은 셸 기록에 남지 않게 `read -s`로 입력한다.

```bash
for key in db-password supabase-service-role-key; do
  read -rsp "$SERVICE-$key: " value; echo
  printf '%s' "$value" | gcloud secrets create "$SERVICE-$key" --data-file=-
  gcloud secrets add-iam-policy-binding "$SERVICE-$key" \
    --member "serviceAccount:$RUNTIME" --role roles/secretmanager.secretAccessor
done
```

**NEIS 인증키와 학교 동기화 토큰은 GitHub에서 관리한다**(3번의 Environment secrets). 배포할 때 워크플로가 Secret Manager의 `$SERVICE-neis-api-key`, `$SERVICE-school-sync-token`으로 옮기고 Cloud Run은 거기서 읽는다. 값이 바뀐 때만 새 버전을 올린다. 그러려면 배포 계정이 비밀값을 만들고 버전을 올릴 수 있어야 한다(1회).

```bash
gcloud projects add-iam-policy-binding "$PROJECT_ID" \
  --member "serviceAccount:$DEPLOYER" --role roles/secretmanager.admin
```

배포 계정은 이미 Cloud Run을 실행 계정으로 배포할 수 있어, 그 서비스를 통해 비밀값을 읽을 수 있는 셈이다. 그래서 이 권한을 더해도 범위가 크게 넓어지지 않는다.

### 학교 목록 동기화 (운영 메모)

지금은 **관리자 화면에서 수동으로** 돌린다. 배포 직후 한 번, 새 학교가 문을 여는 3월과 9월 초에 한 번씩 누른다. 신설 학교는 대부분 3월 1일에 열고 NEIS 반영이 늦을 수 있으니, 3월 첫 주에 한 번 더 누르면 안전하다. 동기화 뒤에는 목록에 없는 학교를 고를 수 없어서, 누르지 않으면 신설 학교의 교사와 학생이 가입하지 못한다.

자동으로 돌리고 싶어지면 아래 Cloud Scheduler를 설정한다. 한 번에 NEIS를 십여 번만 부르므로 매달보다 매주(`0 4 * * 1`)가 낫다.

### 학교 목록 자동 동기화 (Cloud Scheduler, 선택)

서버는 요청이 없으면 0대로 줄어 서버 안의 스케줄러를 믿을 수 없다. Cloud Scheduler가 매주 월요일 새벽에 동기화 경로를 부른다. 경로는 `X-Sync-Token` 헤더로 막는다. 토큰은 GitHub 시크릿 `SCHOOL_SYNC_TOKEN`이고, 한 번 배포하면 Secret Manager에도 들어가 있다.

```bash
# 1. SCHOOL_SYNC_TOKEN을 GitHub에 넣고(3번) 한 번 배포한다

# 2. 스케줄러 작업을 만든다. 토큰은 Secret Manager에서 꺼내 쓴다
URL=$(gcloud run services describe "$SERVICE" --region "$REGION" --format 'value(status.url)')
TOKEN=$(gcloud secrets versions access latest --secret "$SERVICE-school-sync-token")
gcloud scheduler jobs create http "$SERVICE-school-sync" \
  --location "$REGION" --schedule "0 4 * * 1" --time-zone "Asia/Seoul" \
  --uri "$URL/api/v1/internal/schools/sync" --http-method POST \
  --headers "X-Sync-Token=$TOKEN" --attempt-deadline 300s
unset TOKEN

# 3. 한 번 돌려 본다
gcloud scheduler jobs run "$SERVICE-school-sync" --location "$REGION"
```

토큰을 바꾸면 다시 배포한 뒤 스케줄러 작업의 헤더도 바꾼다(`gcloud scheduler jobs update http ... --update-headers`).

배포 직후 학교 목록이 비어 있으면 관리자 화면에서 한 번 동기화한다. 그 전에는 검색이 NEIS를 바로 부른다.

## 2. Supabase 연결 주소

Cloud Run 기본 아웃바운드는 IPv4만 쓰는데, Supabase Direct connection은 IPv6 전용이다. **Session pooler(5432)** 주소를 쓴다. CLAUDE.md 규칙대로 Transaction pooler(6543)는 Flyway에 쓰지 않는다.

- 대시보드 → Connect → Session pooler
- `DB_URL`: `jdbc:postgresql://aws-0-<region>.pooler.supabase.com:5432/postgres`
- `DB_USERNAME`: `postgres.<project-ref>`

인스턴스마다 Hikari 연결이 최대 10개 열린다. `CLOUD_RUN_MAX_INSTANCES × 10`이 Supabase 요금제의 pooler 연결 한도를 넘지 않게 한다.

## 3. GitHub Environment 설정

Settings → Environments → **New environment** → `production`

- **Required reviewers**: 승인할 사람을 지정한다. public 저장소라 Free 요금제에서도 쓸 수 있다.
- **Deployment branches and tags**: Selected branches → `production`
- **Environment variables**:

| 이름 | 예시 |
|---|---|
| `GCP_PROJECT_ID` | `roma-frihet-prod` |
| `GCP_REGION` | `asia-northeast3` |
| `ARTIFACT_REPOSITORY` | `server` |
| `CLOUD_RUN_SERVICE` | `server-prod` |
| `CLOUD_RUN_MAX_INSTANCES` | `2` (생략하면 2) |
| `GCP_WORKLOAD_IDENTITY_PROVIDER` | `projects/<PROJECT_NUMBER>/locations/global/workloadIdentityPools/github/providers/github` |
| `GCP_DEPLOYER_SERVICE_ACCOUNT` | `github-deployer@<PROJECT_ID>.iam.gserviceaccount.com` |
| `CLOUD_RUN_RUNTIME_SERVICE_ACCOUNT` | `server-prod-runtime@<PROJECT_ID>.iam.gserviceaccount.com` |
| `DB_URL` | 2번의 Session pooler JDBC 주소 |
| `DB_USERNAME` | `postgres.<project-ref>` |
| `SUPABASE_URL` | `https://<project-ref>.supabase.co` |

- **Environment secrets** (Add environment secret):

| 이름 | 값 |
|---|---|
| `NEIS_API_KEY` | 교육정보 개방포털(open.neis.go.kr)에서 받은 인증키. 없으면 학교 검색이 한 번에 5건까지만 나온다 |
| `SCHOOL_SYNC_TOKEN` | 아무도 모르는 긴 임의 문자열. `openssl rand -hex 32`로 만든다. Cloud Scheduler의 매달 동기화에 쓴다 |

터미널에서는 `gh secret set NEIS_API_KEY --env production`처럼 넣는다(값을 물어보고 화면에 남기지 않는다). 배포할 때 Secret Manager로 옮겨지므로 Cloud Run 설정에는 평문으로 남지 않는다. 비어 있으면 그 값만 건너뛰고 배포한다.

DB 비밀번호와 service_role 키는 GitHub에 넣지 않고 Secret Manager에만 둔다(1번). Workload Identity Provider 경로와 서비스 계정 이메일은 비밀값이 아니다.

## 참고

- 원격 Supabase가 레거시 HS256 JWT secret을 쓴다면 `$SERVICE-supabase-jwt-secret` 시크릿을 만들고 `deploy.yml`의 `--set-secrets`에 `SUPABASE_JWT_SECRET`을 추가한다. 새 JWT Signing Keys(JWKS)를 쓰면 필요 없다.
- `min-instances 0`이라 요청이 없으면 인스턴스가 0으로 줄고, 첫 요청에 Spring 기동 시간(수 초)만큼 콜드스타트가 생긴다. 줄이려면 `--min-instances 1`로 바꾸되 상시 과금된다.
- Flyway 마이그레이션은 앱 기동 시 실행된다. 마이그레이션이 실패하면 새 리비전이 준비되지 않아 이전 리비전이 계속 서비스한다.
