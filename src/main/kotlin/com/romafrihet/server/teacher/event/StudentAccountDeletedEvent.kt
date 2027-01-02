package com.romafrihet.server.teacher.event

import java.util.UUID

/** 교사가 학생 계정을 지웠다. 그 계정에 딸린 다른 기능의 기록도 지워야 한다. */
data class StudentAccountDeletedEvent(val userId: UUID)
