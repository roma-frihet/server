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

/** 학교 목록 동기화 한 번이다. 시작할 때 RUNNING으로 남기고 끝나면 결과를 채운다. */
@Entity
@Table(name = "school_sync_runs")
class SchoolSyncRun private constructor(trigger: SchoolSyncTrigger, requestedBy: UUID?, startedAt: LocalDateTime) :
    BaseTimeEntity() {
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
    @Column(nullable = false, length = 20)
    var status: SchoolSyncStatus = SchoolSyncStatus.RUNNING
        protected set

    @Column(name = "fetched_count", nullable = false)
    var fetchedCount: Int = 0
        protected set

    @Column(name = "created_count", nullable = false)
    var createdCount: Int = 0
        protected set

    @Column(name = "closed_count", nullable = false)
    var closedCount: Int = 0
        protected set

    @Column(name = "error_message", length = 200)
    var errorMessage: String? = null
        protected set

    @Column(name = "started_at", nullable = false, updatable = false)
    var startedAt: LocalDateTime = startedAt
        protected set

    @Column(name = "finished_at")
    var finishedAt: LocalDateTime? = null
        protected set

    fun succeed(counts: SchoolSyncCounts, now: LocalDateTime) {
        status = SchoolSyncStatus.SUCCEEDED
        fetchedCount = counts.fetched
        createdCount = counts.created
        closedCount = counts.closed
        finishedAt = now
    }

    fun fail(message: String, now: LocalDateTime) {
        status = SchoolSyncStatus.FAILED
        errorMessage = message.take(MAX_ERROR_LENGTH)
        finishedAt = now
    }

    companion object {
        fun start(command: SchoolCommand.Sync, now: LocalDateTime) =
            SchoolSyncRun(command.trigger, command.requestedBy, now)

        private const val MAX_ERROR_LENGTH = 200
    }
}

data class SchoolSyncCounts(val fetched: Int, val created: Int, val closed: Int)
