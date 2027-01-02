package com.romafrihet.server.admin

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.util.UUID

interface AccountSuspensionRepository : JpaRepository<AccountSuspension, Long> {
    fun findByUserId(userId: UUID): AccountSuspension?

    fun findAllByUserIdIn(userIds: Collection<UUID>): List<AccountSuspension>

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from AccountSuspension s where s.userId = :userId")
    fun deleteByUserId(userId: UUID)
}
