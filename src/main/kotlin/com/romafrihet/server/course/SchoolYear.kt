package com.romafrihet.server.course

import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

/** 학년도는 3월에 시작한다. 서버 시계 zone과 무관하게 서울 날짜로 본다. */
object SchoolYear {
    val ZONE: ZoneId = ZoneId.of("Asia/Seoul")
    const val MIN = 2000
    const val MAX = 2100
    private const val START_MONTH = 3

    fun of(date: LocalDate): Int = if (date.monthValue >= START_MONTH) date.year else date.year - 1

    fun current(clock: Clock): Int = of(LocalDate.now(clock.withZone(ZONE)))
}
