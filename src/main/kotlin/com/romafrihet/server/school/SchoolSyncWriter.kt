package com.romafrihet.server.school

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import java.sql.Timestamp
import java.time.LocalDateTime

/**
 * 전국 학교(약 1만 3천 곳)를 한 번에 쓴다. 엔티티로 하나씩 저장하면 원격 DB를 1만 번 넘게 왕복하므로
 * INSERT ... ON CONFLICT를 묶어서 보낸다. 부르는 쪽의 트랜잭션 안에서 실행한다.
 *
 * id는 schools_seq에서 행마다 nextval로 받는다. 시퀀스가 50씩 오르므로 id 사이가 벌어지지만,
 * Hibernate가 받는 블록과 겹치지 않아 안전하다.
 */
@Component
class SchoolSyncWriter(private val jdbcTemplate: JdbcTemplate) {
    /** 다른 동기화가 쓰고 있으면 false다. 트랜잭션이 끝나면 풀린다. */
    fun tryLock(): Boolean =
        jdbcTemplate.queryForObject("select pg_try_advisory_xact_lock(?)", Boolean::class.java, LOCK_KEY) == true

    fun count(): Int = jdbcTemplate.queryForObject("select count(*) from schools", Int::class.java) ?: 0

    fun upsertAll(schools: List<NeisSchool>, now: LocalDateTime) {
        val at = Timestamp.valueOf(now)
        schools.chunked(BATCH_SIZE).forEach { chunk ->
            jdbcTemplate.batchUpdate(UPSERT, chunk, chunk.size) { ps, school ->
                // UPSERT의 ? 순서와 같다.
                listOf(
                    school.officeCode,
                    school.officeName,
                    school.schoolCode,
                    school.name,
                    school.kind.name,
                    school.region,
                    school.address,
                    at,
                ).forEachIndexed { index, value -> ps.setObject(index + 1, value) }
            }
        }
    }

    fun countOpen(): Int =
        jdbcTemplate.queryForObject("select count(*) from schools where is_closed = false", Int::class.java) ?: 0

    fun countNotSyncedSince(syncedAt: LocalDateTime): Int = jdbcTemplate.queryForObject(
        "select count(*) from schools where is_closed = false and (synced_at is null or synced_at < ?)",
        Int::class.java,
        Timestamp.valueOf(syncedAt),
    ) ?: 0

    /** 이번에 받지 못한 학교를 폐교로 표시한다. 다 받은 뒤에만 부른다. */
    fun closeNotSyncedSince(syncedAt: LocalDateTime): Int = jdbcTemplate.update(
        """
        update schools set is_closed = true, updated_at = now()
        where is_closed = false and (synced_at is null or synced_at < ?)
        """,
        Timestamp.valueOf(syncedAt),
    )

    private companion object {
        const val LOCK_KEY = 4_810_001L
        const val BATCH_SIZE = 500

        /** 같은 값이면 행을 건드리지 않도록 바뀐 경우만 이름과 주소를 고친다. synced_at은 항상 맞춘다. */
        val UPSERT =
            """
            insert into schools (id, office_code, office_name, school_code, name, kind, region, address,
                                 is_closed, synced_at, created_at, updated_at)
            values (nextval('schools_seq'), ?, ?, ?, ?, ?, ?, ?, false, ?, now(), now())
            on conflict (office_code, school_code) do update
            set office_name = excluded.office_name,
                name        = excluded.name,
                kind        = excluded.kind,
                region      = excluded.region,
                address     = excluded.address,
                is_closed   = false,
                synced_at   = excluded.synced_at,
                updated_at  = case
                    when (schools.office_name, schools.name, schools.kind, schools.region, schools.address, schools.is_closed)
                         is distinct from (excluded.office_name, excluded.name, excluded.kind, excluded.region, excluded.address, false)
                    then now() else schools.updated_at end
            """.trimIndent()
    }
}
