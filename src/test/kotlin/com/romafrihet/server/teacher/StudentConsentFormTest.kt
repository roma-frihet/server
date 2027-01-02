package com.romafrihet.server.teacher

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.file.Path
import kotlin.io.path.readLines

class StudentConsentFormTest {
    /** 문서만 바꾸고 서버 버전을 그대로 두면 어떤 동의서로 확인했는지 기록이 틀어진다. */
    @Test
    fun `동의서 문서와 서버의 버전이 같다`() {
        val lines = Path.of("docs/consent/student-privacy-consent-form.md").readLines()

        assertThat(lines.filter { it.startsWith("버전:") })
            .containsExactly("버전: ${StudentConsentForm.CURRENT_VERSION}")
    }
}
