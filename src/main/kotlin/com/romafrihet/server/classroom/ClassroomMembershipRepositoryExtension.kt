package com.romafrihet.server.classroom

import java.util.UUID

/** 학생이 응시를 만드는 일과 교사가 계정을 지우거나 내보내는 일이 겹치지 않게 멤버십을 잠그고 읽는다. */
interface ClassroomMembershipRepositoryExtension {
    /** 계정 삭제나 내보내기가 먼저 잠갔으면 끝나길 기다리고, 그사이 지워졌으면 null이다. 공유 잠금이라 응시끼리는 기다리지 않는다. */
    fun queryForShare(classroomId: Long, userId: UUID): ClassroomMembership?

    /** 내보내는 동안 그 반에서 새 응시를 만들지 못하게 한다. 그사이 지워졌으면 null이다. */
    fun queryForUpdate(id: Long, classroomId: Long): ClassroomMembership?

    /** 계정을 지우는 동안 그 학생이 새 응시를 만들지 못하게 모든 반의 멤버십을 잠근다. */
    fun queryAllForUpdate(userId: UUID): List<ClassroomMembership>
}
