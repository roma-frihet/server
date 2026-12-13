# PR 본문 형식

```markdown
## 요약
무엇을 왜 바꿨는지 2~3줄

Closes #{이슈 번호}

## AC 충족 ({n}/{m})
| AC | 상태 | 근거 |
|---|---|---|
| AC1: ... | ✅ 충족 | 테스트 이름, `파일:줄` |
| AC2: ... | ⚠️ 부분 | 빠진 것 |

## 변경 사항
- `{type}: ...` 커밋별 한 줄

## 검증
- `./gradlew check`: 통과
- Testcontainers: 실행됨 | Docker가 없어 건너뜀(CI에서 실행)
- API 변경: 없음 | `tools/api-tester/`와 README 반영

## 리뷰 메모
reviewer가 남긴 medium, low 지적과 남은 일

🤖 Generated with [Claude Code](https://claude.com/claude-code)
```

- 상태는 ✅ 충족, ⚠️ 부분, ❌ 미충족 셋만 씁니다.
- ❌나 ⚠️가 있으면 요약에 이유를 적습니다. 숨기지 않습니다.
