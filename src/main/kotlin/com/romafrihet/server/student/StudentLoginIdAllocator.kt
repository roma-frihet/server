package com.romafrihet.server.student

import org.springframework.stereotype.Component

@Component
class StudentLoginIdAllocator(
    private val studentLoginIdGenerator: StudentLoginIdGenerator,
    private val studentProfileRepository: StudentProfileRepository,
) {
    /** 서로 다르고 DB에 없는 아이디를 준다. 계속 겹치면 요청한 수보다 적게 돌려줄 수 있다. */
    fun allocate(count: Int): List<String> {
        val loginIds = mutableSetOf<String>()
        var attempts = 0
        while (loginIds.size < count && attempts < MAX_ATTEMPTS) {
            val candidates = List(count - loginIds.size) { studentLoginIdGenerator.generate() }.toSet() - loginIds
            if (candidates.isNotEmpty()) {
                loginIds += candidates - studentProfileRepository.findLoginIdsIn(candidates).toSet()
            }
            attempts++
        }
        return loginIds.toList()
    }

    private companion object {
        const val MAX_ATTEMPTS = 5
    }
}
