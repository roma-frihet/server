package com.romafrihet.server.student

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class StudentCodeGeneratorTest {
    private val repository = mockk<StudentProfileRepository>()
    private val generator = StudentCodeGenerator(repository)

    @Test
    fun `1,000개가 모두 형식에 맞고 서로 다르며 DB는 한 번만 확인한다`() {
        every { repository.findStudentCodes(any()) } returns emptyList()

        val codes = generator.allocate(1_000)

        assertThat(codes).hasSize(1_000).doesNotHaveDuplicates()
            .allMatch { it.matches(Regex("[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6}")) }
        verify(exactly = 1) { repository.findStudentCodes(any()) }
    }

    @Test
    fun `이미 있는 코드는 주지 않고 모자란 만큼 다시 뽑는다`() {
        val taken = mutableListOf<String>()
        every { repository.findStudentCodes(any()) } answers {
            val candidates = firstArg<Collection<String>>()
            if (taken.isEmpty()) candidates.take(2).also(taken::addAll) else emptyList()
        }

        val codes = generator.allocate(3)

        assertThat(codes).hasSize(3).doesNotHaveDuplicates().doesNotContainAnyElementsOf(taken)
        verify(exactly = 2) { repository.findStudentCodes(any()) }
    }
}
