package com.romafrihet.server.school

import com.romafrihet.server.common.entity.BaseTimeEntity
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

/**
 * NEIS에서 찾은 학교 중 누군가 고른 학교만 저장한다. 교육청 코드와 학교코드로 하나다.
 * id는 학생 로그인 이메일에 들어가므로 한 번 정해지면 바뀌지 않는다.
 */
@Entity
@Table(name = "schools")
class School private constructor(neis: NeisSchool) : BaseTimeEntity() {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "schools_seq")
    @SequenceGenerator(name = "schools_seq", sequenceName = "schools_seq", allocationSize = 50)
    val id: Long? = null

    @Column(name = "office_code", nullable = false, updatable = false, length = 10)
    var officeCode: String = neis.officeCode
        protected set

    @Column(name = "school_code", nullable = false, updatable = false, length = 10)
    var schoolCode: String = neis.schoolCode
        protected set

    @Column(nullable = false, length = 100)
    var name: String = neis.name
        protected set

    @Column(name = "office_name", nullable = false, length = 50)
    var officeName: String = neis.officeName
        protected set

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var kind: SchoolKind = neis.kind
        protected set

    @Column(nullable = false, length = 20)
    var region: String = neis.region
        protected set

    @Column(length = 200)
    var address: String? = neis.address
        protected set

    /** NEIS 전체 동기화에서 빠진 학교다. 검색에서 숨기고, 이미 쓰는 사람은 그대로 쓴다. */
    @Column(name = "is_closed", nullable = false)
    var isClosed: Boolean = false
        protected set

    /** 마지막으로 NEIS 값과 맞춘 시각이다. 전체 동기화는 이 값으로 빠진 학교를 찾는다. */
    @Column(name = "synced_at")
    var syncedAt: LocalDateTime? = null
        protected set

    fun hasGrade(grade: Int): Boolean = grade in 1..kind.maxGrade

    /** 교명이 바뀌거나 주소를 옮겨도 같은 학교코드면 같은 학교다. 고를 때마다 NEIS 값으로 맞춘다. */
    fun refresh(neis: NeisSchool, now: LocalDateTime) {
        syncedAt = now
        isClosed = false
        name = neis.name
        officeName = neis.officeName
        kind = neis.kind
        region = neis.region
        address = neis.address
    }

    companion object {
        fun create(neis: NeisSchool, now: LocalDateTime): School = School(neis).apply { syncedAt = now }
    }
}
