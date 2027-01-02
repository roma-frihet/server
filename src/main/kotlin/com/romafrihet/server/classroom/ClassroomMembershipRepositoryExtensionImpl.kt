package com.romafrihet.server.classroom

import com.querydsl.jpa.impl.JPAQueryFactory
import com.romafrihet.server.classroom.QClassroomMembership.classroomMembership
import jakarta.persistence.LockModeType
import java.util.UUID

class ClassroomMembershipRepositoryExtensionImpl(private val queryFactory: JPAQueryFactory) :
    ClassroomMembershipRepositoryExtension {
    override fun queryForShare(classroomId: Long, userId: UUID): ClassroomMembership? = queryFactory
        .selectFrom(classroomMembership)
        .where(classroomMembership.classroom.id.eq(classroomId), classroomMembership.userId.eq(userId))
        .setLockMode(LockModeType.PESSIMISTIC_READ)
        .fetchOne()

    override fun queryAllForUpdate(userId: UUID): List<ClassroomMembership> = queryFactory
        .selectFrom(classroomMembership)
        .where(classroomMembership.userId.eq(userId))
        .orderBy(classroomMembership.id.asc())
        .setLockMode(LockModeType.PESSIMISTIC_WRITE)
        .fetch()
}
