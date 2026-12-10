package com.romafrihet.server.school.command

import com.romafrihet.server.school.SchoolSyncTrigger
import java.util.UUID

class SchoolCommand private constructor() {
    data class Register(val officeCode: String, val schoolCode: String)

    /** requestedBy는 관리자가 눌렀을 때만 있다. */
    data class Sync(val trigger: SchoolSyncTrigger, val requestedBy: UUID?)
}
