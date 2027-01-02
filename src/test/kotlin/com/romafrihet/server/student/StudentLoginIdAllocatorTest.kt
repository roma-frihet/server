package com.romafrihet.server.student

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class StudentLoginIdAllocatorTest {
    private val generator = mockk<StudentLoginIdGenerator>()
    private val repository = mockk<StudentProfileRepository>()
    private val allocator = StudentLoginIdAllocator(generator, repository)

    @Test
    fun `서로 다른 아이디를 요청한 수만큼 준다`() {
        every { generator.generate() } returnsMany listOf("sky0001", "sky0001", "sun0002")
        every { repository.findLoginIdsIn(any()) } returns emptyList()

        assertThat(allocator.allocate(2)).containsExactly("sky0001", "sun0002")
    }

    @Test
    fun `이미 쓰는 아이디는 빼고 다시 뽑는다`() {
        every { generator.generate() } returnsMany listOf("sky0001", "sun0002", "map0003")
        every { repository.findLoginIdsIn(any()) } returnsMany listOf(listOf("sky0001"), emptyList())

        assertThat(allocator.allocate(2)).containsExactly("sun0002", "map0003")
        verify(exactly = 2) { repository.findLoginIdsIn(any()) }
    }

    @Test
    fun `계속 겹치면 5회 뒤 모은 만큼만 준다`() {
        every { generator.generate() } returns "sky0001"
        every { repository.findLoginIdsIn(any()) } returns listOf("sky0001")

        assertThat(allocator.allocate(1)).isEmpty()
        verify(exactly = 5) { repository.findLoginIdsIn(any()) }
    }
}
