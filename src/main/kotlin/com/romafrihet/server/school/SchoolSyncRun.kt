package com.romafrihet.server.school

import com.romafrihet.server.common.entity.BaseTimeEntity
import com.romafrihet.server.school.command.SchoolCommand
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.SequenceGenerator
import jakarta.persistence.Table
import java.time.LocalDateTime
import java.util.UUID

/** 학교 목록 동기화 한 번의 결과다. 관리자 화면에 마지막 동기화를 보여 준다. */
@Entity
@Table(name = "school_sync_runs")
class SchoolSyncRun private constructor(
    trigger: SchoolSyncTrigger,
    requestedBy: UUID?,
    status: SchoolSyncStatus,
    startedAt: LocalDateTime,
    finishedAt: LocalDateTime,
) : BaseTimeEntity() {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "school_sync_runs_seq")
    @SequenceGenerator(name = "school_sync_runs_seq", sequenceName = "school_sync_runs_seq", allocationSize = 50)
    val id: Long? = null

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    var trigger: SchoolSyncTrigger = trigger
        protected set

    @Column(name = "requested_by", updatable = false)
    var requestedBy: UUID? = requestedBy
        protected set

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    var status: SchoolSyncStatus = status
        protected set

    @Column(name = "fetched_count", nullable = false, updatable = false)
    var fetchedCount: Int = 0
        protected set

    @Column(name = "created_count", nullable = false, updatable = false)
    var createdCount: Int = 0
        protected set

    @Column(name = "closed_count", nullable = false, updatable = false)
    var closedCount: Int = 0
        protected set

    @Column(name = "error_message", updatable = false, length = 200)
    var errorMessage: String? = null
        protected set

    @Column(name = "started_at", nullable = false, updatable = false)
    var startedAt: LocalDateTime = startedAt
        protected set

    @Column(name = "finished_at", nullable = false, updatable = false)
    var finishedAt: LocalDateTime = finishedAt
        protected set

    companion object {
        fun succeeded(
            command: SchoolCommand.Sync,
            counts: SchoolSyncCounts,
            startedAt: LocalDateTime,
            now: LocalDateTime,
        ) = SchoolSyncRun(command.trigger, command.requestedBy, SchoolSyncStatus.SUCCEEDED, startedAt, now).apply {
            fetchedCount = counts.fetched
            createdCount = counts.created
            closedCount = counts.closed
        }

        fun failed(command: SchoolCommand.Sync, message: String, startedAt: LocalDateTime, now: LocalDateTime) =
            SchoolSyncRun(command.trigger, command.requestedBy, SchoolSyncStatus.FAILED, startedAt, now).apply {
                errorMessage = message.take(MAX_ERROR_LENGTH)
            }

        private const val MAX_ERROR_LENGTH = 200
    }
}

data class SchoolSyncCounts(val fetched: Int, val created: Int, val closed: Int)
