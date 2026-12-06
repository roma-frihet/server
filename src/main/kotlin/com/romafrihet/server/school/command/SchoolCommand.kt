package com.romafrihet.server.school.command

class SchoolCommand private constructor() {
    data class Register(val officeCode: String, val schoolCode: String)
}
