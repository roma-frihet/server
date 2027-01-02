package com.romafrihet.server.teacher

import com.romafrihet.server.classroom.ClassroomRepository
import com.romafrihet.server.security.SupabaseAuthClient
import com.romafrihet.server.student.StudentLoginIdAllocator
import com.romafrihet.server.teacher.command.StudentAccountCommand
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Clock
import java.util.UUID

class StudentAccountServiceTest {
    private val classroomRepository = mockk<ClassroomRepository>()
    private val loginIdAllocator = mockk<StudentLoginIdAllocator>()
    private val supabaseAuthClient = mockk<SupabaseAuthClient>()
    private val service = StudentAccountService(
        classroomRepository = classroomRepository,
        classroomMembershipRepository = mockk(relaxed = true),
        studentProfileRepository = mockk(relaxed = true),
        studentLoginIdAllocator = loginIdAllocator,
        studentLoginEmailPolicy = mockk(),
        studentCodeGenerator = mockk { every { allocate(0) } returns emptyList() },
        temporaryPasswordGenerator = mockk(),
        supabaseAuthClient = supabaseAuthClient,
        clock = Clock.systemDefaultZone(),
        transactionManager = mockk(relaxed = true),
    )

    @Test
    fun `줄 수 있는 아이디가 없으면 Supabase를 부르지 않고 SA001이다`() {
        val teacherId = UUID.randomUUID()
        every { classroomRepository.findByIdAndCourseUserId(1L, teacherId) } returns
            mockk { every { course.school.hasGrade(2) } returns true }
        every { loginIdAllocator.allocate(any()) } returns emptyList()

        val result = service.create(
            StudentAccountCommand.Create(
                teacherId,
                1L,
                StudentConsentForm.CURRENT_VERSION,
                listOf(StudentAccountCommand.Student(grade = 2, classNumber = 1, seatNumber = 1, name = "홍길동")),
            ),
        )

        assertThat(result.created).isEmpty()
        assertThat(result.failed.map { it.code }).containsExactly("SA001")
        verify(exactly = 0) { supabaseAuthClient.createUser(any(), any(), any()) }
    }
}
