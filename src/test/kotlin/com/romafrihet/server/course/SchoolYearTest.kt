package com.romafrihet.server.course

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class SchoolYearTest {
    @Test
    fun `3월 1일부터 그 해 학년도다`() {
        assertThat(SchoolYear.of(LocalDate.of(2026, 3, 1))).isEqualTo(2026)
        assertThat(SchoolYear.of(LocalDate.of(2026, 12, 31))).isEqualTo(2026)
    }

    @Test
    fun `1월과 2월은 전 학년도다`() {
        assertThat(SchoolYear.of(LocalDate.of(2026, 1, 1))).isEqualTo(2025)
        assertThat(SchoolYear.of(LocalDate.of(2026, 2, 28))).isEqualTo(2025)
    }

    @Test
    fun `시계가 UTC여도 서울 날짜로 계산한다`() {
        val utc = ZoneOffset.UTC
        // KST 2026-02-28 23:59
        assertThat(SchoolYear.current(Clock.fixed(Instant.parse("2026-02-28T14:59:00Z"), utc))).isEqualTo(2025)
        // KST 2026-03-01 00:00
        assertThat(SchoolYear.current(Clock.fixed(Instant.parse("2026-02-28T15:00:00Z"), utc))).isEqualTo(2026)
    }
}
