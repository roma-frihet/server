---
name: feature-workflow
description: 기능 추가, 버그 수정, 리팩터링처럼 코드를 바꾸는 요청을 받으면 사용합니다. explorer → planner → GitHub 이슈 → implementer(Task마다 커밋) → reviewer → 푸시와 PR(AC 충족 표 포함)까지 한 흐름으로 진행합니다. 한두 줄 수정이나 문서만 고치는 요청에는 쓰지 않습니다.
---

# 기능 작업 흐름

Superpowers 스킬로 일하되, 이 문서와 `CLAUDE.md`가 Superpowers의 기본 동작보다 우선합니다.

| Superpowers 기본 | 이 저장소 |
|---|---|
| `using-git-worktrees`로 워크트리 생성 | 쓰지 않습니다. 훅이 메인 체크아웃 기준으로 동작합니다. `develop`에서 딴 브랜치에서 작업합니다 |
| 계획과 설계를 `docs/superpowers/`에 커밋 | 로컬에만 둡니다(`.gitignore`). 공유 원본은 GitHub 이슈입니다 |
| 계획 후 실행 방식을 질문 | 묻지 않고 바로 실행합니다 |
| `finishing-a-development-branch`의 3가지 선택지 | 항상 푸시하고 `develop`으로 PR을 엽니다. 병합하지 않습니다 |
| 범용 서브에이전트 | `explorer`, `planner`, `implementer`, `reviewer` 에이전트를 씁니다 |

## 0. 요구사항 확인

요청이 모호하면 `superpowers:brainstorming`으로 사용자와 먼저 정리합니다. 무엇을 만들지 분명하면 건너뜁니다.

## 1. 브랜치

작업 트리가 깨끗한지 확인하고 `develop`에서 브랜치를 땁니다.

```bash
git fetch origin develop
git switch -c {type}/{kebab-case-설명} origin/develop
```

이미 `develop`에서 딴 작업 브랜치에 있으면 그대로 씁니다. `develop`, `production`, `release/*`에서는 커밋하지 않습니다.

## 2. 탐색: explorer

`explorer` 에이전트에 요구사항을 넘겨 관련 코드와 관례를 보고받습니다.

## 3. 계획: planner

`planner` 에이전트에 요구사항과 explorer 보고를 넘깁니다. 질문이 돌아오면 사용자에게 묻고 다시 넘깁니다. 계획을 읽고 AC가 요구사항을 모두 담는지 확인합니다.

## 4. 이슈 생성

planner가 만든 `.issue.md`를 본문으로 이슈를 만듭니다.

```bash
gh issue create --title "{기능 이름}" --body-file docs/superpowers/plans/{계획}.issue.md
```

이슈 번호를 기억하고 계획 파일 맨 위에 `이슈: #N`을 적어 둡니다.

## 5. 구현: implementer와 reviewer

`superpowers:subagent-driven-development`의 Task 루프를 따르되, 구현은 `implementer`, Task 검토는 `reviewer` 에이전트로 띄웁니다.

- Task마다 `BASE=$(git rev-parse HEAD)`를 기록하고 `implementer`를 새로 띄웁니다. 프롬프트에는 Task 전문, 관련 AC, 계획 파일 경로, 이슈 번호를 넣습니다.
- `implementer`가 커밋하면 `reviewer`에 `BASE..HEAD`와 Task를 넘겨 검토합니다.
- `CHANGES_REQUESTED`이면 지적을 담아 `implementer`를 다시 띄워 고치고 커밋하게 합니다. 같은 Task에서 3번 넘게 반복되면 멈추고 사용자에게 알립니다.
- Task 사이에 사용자에게 진행 여부를 묻지 않습니다.

## 6. 마지막 검토

모든 Task가 끝나면 `reviewer`에 `origin/develop..HEAD` 전체와 이슈의 AC를 넘겨 마지막 검토를 받습니다. high 지적이 있으면 5단계로 돌아가 고칩니다.

## 7. PR

`references/pr-template.md` 형식으로 PR 본문을 `build/harness/pr-body.md`에 씁니다. AC 충족 표는 reviewer의 마지막 보고를 그대로 옮깁니다. 그다음 스크립트로 검사, 푸시, PR 생성을 한 번에 합니다.

```bash
sh .claude/skills/feature-workflow/scripts/open-pr.sh {이슈 번호} "{type}: {한국어 요약}" build/harness/pr-body.md
```

스크립트는 `./gradlew check`가 실패하면 푸시하지 않습니다. 이미 PR이 있으면 본문만 갱신합니다.

## 8. 보고

사용자에게 이슈와 PR 링크, AC 충족률, 검증 결과를 알립니다. Docker가 없어 Testcontainers 테스트가 건너뛰어졌다면 따로 적습니다. PR은 병합하지 않습니다.
