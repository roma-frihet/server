package com.romafrihet.server.student

/** 첫 비밀번호나 초기화한 비밀번호를 바꾸기 전의 학생도 부를 수 있는 핸들러에 붙인다. */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class AllowedBeforePasswordChange
