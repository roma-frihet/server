package com.romafrihet.server.student

import org.springframework.stereotype.Component
import java.security.SecureRandom

/**
 * 로그인 아이디를 남에게 알리지 않고 학생을 가리키는 공개용 코드를 만든다.
 * 학교, 학번, 이름, 가입 순서를 짐작하지 못하게 무작위로 뽑고, 헷갈리는 글자는 뺀다.
 */
@Component
class StudentCodeGenerator(private val studentProfileRepository: StudentProfileRepository) {
    private val random = SecureRandom()

    fun allocate(count: Int): List<String> {
        val codes = mutableSetOf<String>()
        while (codes.size < count) {
            val candidates = mutableSetOf<String>()
            while (codes.size + candidates.size < count) {
                val code = generate()
                if (code !in codes) candidates += code
            }
            codes += candidates - studentProfileRepository.findStudentCodes(candidates).toSet()
        }
        return codes.toList()
    }

    private fun generate(): String = String(CharArray(LENGTH) { ALPHABET[random.nextInt(ALPHABET.length)] })

    private companion object {
        const val LENGTH = 6

        // V1.0.18의 백필과 같은 문자여야 한다.
        const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    }
}
