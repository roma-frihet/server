package com.romafrihet.server.admin

import com.romafrihet.server.teacher.event.StudentAccountDeletedEvent
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

/** 계정 삭제와 같은 트랜잭션에서 지운다. 계정은 없는데 정지 기록만 남는 상태를 만들지 않는다. */
@Component
class StudentAccountDeletedListener(private val accountSuspensionService: AccountSuspensionService) {
    @EventListener
    fun handle(event: StudentAccountDeletedEvent) = accountSuspensionService.deleteRecord(event.userId)
}
