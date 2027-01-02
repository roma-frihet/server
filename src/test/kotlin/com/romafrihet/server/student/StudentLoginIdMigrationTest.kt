package com.romafrihet.server.student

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

/** 옛 학번 계정의 login_id 백필은 이전 버전 스키마에서 올려야 확인할 수 있다. */
@Testcontainers(disabledWithoutDocker = true)
class StudentLoginIdMigrationTest {
    @Test
    fun `기존 학생은 옛 로그인 이메일의 로컬파트로 login_id를 채운다`() {
        val schema = freshSchema()
        flyway(schema).target("1.0.14").load().migrate()
        val (first, second) = connect(schema).use { conn ->
            val schoolId = firstId(conn, "schools")
            insert(conn, schoolId, 2, 1, 1, null) to insert(conn, schoolId, 1, 12, 3, null)
        }

        flyway(schema).load().migrate()

        connect(schema).use { conn ->
            val schoolId = firstId(conn, "schools")
            assertThat(loginIdOf(conn, first)).isEqualTo("s$schoolId-20101")
            assertThat(loginIdOf(conn, second)).isEqualTo("s$schoolId-11203")
        }
    }

    @Test
    fun `login_id가 같으면 막힌다`() {
        val schema = freshSchema()
        flyway(schema).target("1.0.16").load().migrate()

        connect(schema).use { conn ->
            val schoolId = firstId(conn, "schools")
            insert(conn, schoolId, 1, 1, 1, "kim_01")

            assertThatThrownBy { insert(conn, schoolId, 1, 1, 4, "kim_01") }
                .isInstanceOfSatisfying(SQLException::class.java) {
                    assertThat(it.sqlState).isEqualTo("23505")
                    assertThat(it.message).contains("uk_student_profiles_login_id")
                }
        }
    }

    @Test
    fun `1_0_16 스키마는 login_id를 비울 수 없고 같은 학교 학년 반 번호를 여러 학생이 쓸 수 있다`() {
        val schema = freshSchema()
        flyway(schema).target("1.0.16").load().migrate()

        connect(schema).use { conn ->
            val schoolId = firstId(conn, "schools")
            assertThatThrownBy { insert(conn, schoolId, 1, 1, 1, null) }
                .isInstanceOfSatisfying(SQLException::class.java) { assertThat(it.sqlState).isEqualTo("23502") }

            insert(conn, schoolId, 1, 1, 1, "first_01")
            insert(conn, schoolId, 1, 1, 1, "second_01")

            conn.createStatement().use { st ->
                st.executeQuery(
                    "SELECT count(*) FROM pg_constraint WHERE conname = " +
                        "'uk_student_profiles_school_id_grade_class_number_seat_number'",
                ).use { rs ->
                    rs.next()
                    assertThat(rs.getInt(1)).isZero()
                }
            }
        }
    }

    @Test
    fun `1_0_15 직후 login_id가 비어 있는 행은 1_0_16이 채운다`() {
        val schema = freshSchema()
        flyway(schema).target("1.0.15").load().migrate()
        val (id, schoolId) = connect(schema).use { conn ->
            val schoolId = firstId(conn, "schools")
            insert(conn, schoolId, 2, 1, 1, null) to schoolId
        }

        flyway(schema).load().migrate()

        connect(schema).use { conn ->
            assertThat(loginIdOf(conn, id)).isEqualTo("s$schoolId-20101")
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

    /** loginId가 null이면 login_id 컬럼을 아예 쓰지 않아 옛 스키마에도 넣을 수 있다. */
    private fun insert(
        conn: Connection,
        schoolId: Long,
        grade: Int,
        classNumber: Int,
        seat: Int,
        loginId: String?,
    ): Long {
        val column = if (loginId == null) "" else ", login_id"
        val value = if (loginId == null) "" else ", '$loginId'"
        return conn.createStatement().use { st ->
            st.executeQuery(
                """
                INSERT INTO student_profiles
                    (id, user_id, school_id, grade, class_number, seat_number, name, created_at, updated_at$column)
                VALUES (nextval('student_profiles_seq'), '${UUID.randomUUID()}', $schoolId, $grade, $classNumber,
                    $seat, '학생', now(), now()$value)
                RETURNING id
                """,
            ).use { rs ->
                rs.next()
                rs.getLong(1)
            }
        }
    }

    private fun loginIdOf(conn: Connection, id: Long): String =
        conn.prepareStatement("SELECT login_id FROM student_profiles WHERE id = ?").use { st ->
            st.setLong(1, id)
            st.executeQuery().use { rs ->
                rs.next()
                rs.getString(1)
            }
        }

    companion object {
        @Container
        @JvmStatic
        val postgres = PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine"))
    }
}
