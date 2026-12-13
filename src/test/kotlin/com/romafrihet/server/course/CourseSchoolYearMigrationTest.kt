package com.romafrihet.server.course

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import org.testcontainers.junit.jupiter.Container
import org.testcontainers.junit.jupiter.Testcontainers
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import java.util.UUID

/** 기존 수업의 학년도 백필과 제약 교체는 이전 버전 스키마에서 올려야 확인할 수 있다. */
@Testcontainers(disabledWithoutDocker = true)
class CourseSchoolYearMigrationTest {
    @Test
    fun `기존 수업은 만든 시각으로 학년도를 채운다`() {
        val schema = freshSchema()
        flyway(schema).target("1.0.13").load().migrate()
        val userId = UUID.randomUUID()
        val (february, march) = connect(schema).use { conn ->
            val schoolId = firstId(conn, "schools")
            val subjectId = firstId(conn, "subjects")
            insertLegacy(conn, userId, schoolId, 1, subjectId, "2026-02-28 23:59:00") to
                insertLegacy(conn, userId, schoolId, 2, subjectId, "2026-03-01 00:00:00")
        }

        flyway(schema).load().migrate()

        connect(schema).use { conn ->
            assertThat(schoolYearOf(conn, february)).isEqualTo(2025)
            assertThat(schoolYearOf(conn, march)).isEqualTo(2026)
        }
    }

    @Test
    fun `마이그레이션 뒤에는 학년도가 다르면 같은 수업을 넣을 수 있고 같으면 막힌다`() {
        val schema = freshSchema()
        flyway(schema).load().migrate()
        val userId = UUID.randomUUID()

        connect(schema).use { conn ->
            val schoolId = firstId(conn, "schools")
            val subjectId = firstId(conn, "subjects")
            insert(conn, userId, schoolId, subjectId, 2026)
            insert(conn, userId, schoolId, subjectId, 2027)

            assertThatThrownBy { insert(conn, userId, schoolId, subjectId, 2026) }
                .isInstanceOfSatisfying(SQLException::class.java) { assertThat(it.sqlState).isEqualTo("23505") }
            assertThatThrownBy { insert(conn, userId, schoolId, subjectId, null) }
                .isInstanceOfSatisfying(SQLException::class.java) { assertThat(it.sqlState).isEqualTo("23502") }
        }
    }

    /** 두 테스트가 한 컨테이너를 쓰므로 스키마를 나눠 마이그레이션 상태가 섞이지 않게 한다. */
    private fun freshSchema(): String = "m_" + UUID.randomUUID().toString().replace("-", "").take(12)

    private fun flyway(schema: String) = Flyway
        .configure()
        .dataSource(postgres.jdbcUrl, postgres.username, postgres.password)
        .schemas(schema)
        .defaultSchema(schema)
        .createSchemas(true)
        .locations("classpath:db/migration")

    private fun connect(schema: String): Connection =
        DriverManager.getConnection(postgres.jdbcUrl, postgres.username, postgres.password).apply {
            this.schema = schema
        }

    private fun firstId(conn: Connection, table: String): Long = conn.createStatement().use { st ->
        st.executeQuery("SELECT id FROM $table ORDER BY id LIMIT 1").use { rs ->
            rs.next()
            rs.getLong(1)
        }
    }

    private fun insertLegacy(
        conn: Connection,
        userId: UUID,
        schoolId: Long,
        grade: Int,
        subjectId: Long,
        createdAt: String,
    ): Long = conn
        .prepareStatement(
            """
            INSERT INTO courses (id, user_id, school_id, grade, subject_id, created_at, updated_at)
            VALUES (nextval('courses_seq'), ?, ?, ?, ?, ?::timestamp, ?::timestamp)
            RETURNING id
            """,
        ).use { st ->
            st.setObject(1, userId)
            st.setLong(2, schoolId)
            st.setInt(3, grade)
            st.setLong(4, subjectId)
            st.setString(5, createdAt)
            st.setString(6, createdAt)
            st.executeQuery().use { rs ->
                rs.next()
                rs.getLong(1)
            }
        }

    private fun insert(conn: Connection, userId: UUID, schoolId: Long, subjectId: Long, schoolYear: Int?) {
        val columns = if (schoolYear == null) "" else ", school_year"
        val values = if (schoolYear == null) "" else ", $schoolYear"
        conn.createStatement().use { st ->
            st.executeUpdate(
                """
                INSERT INTO courses (id, user_id, school_id, grade, subject_id, created_at, updated_at$columns)
                VALUES (nextval('courses_seq'), '$userId', $schoolId, 2, $subjectId, now(), now()$values)
                """,
            )
        }
    }

    private fun schoolYearOf(conn: Connection, courseId: Long): Int =
        conn.prepareStatement("SELECT school_year FROM courses WHERE id = ?").use { st ->
            st.setLong(1, courseId)
            st.executeQuery().use { rs ->
                rs.next()
                rs.getInt(1)
            }
        }

    companion object {
        @Container
        @JvmStatic
        val postgres = PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine"))
    }
}
