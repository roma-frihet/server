package com.romafrihet.server.student.command

import java.util.UUID

class StudentLoginIdCommand private constructor() {
    data class Change(val userId: UUID, val loginId: String)
}
