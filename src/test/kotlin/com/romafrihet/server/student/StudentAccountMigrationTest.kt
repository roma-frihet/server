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

/** 기존 학생 행이 새 컬럼을 어떻게 받는지는 이전 버전 스키마에서 올려야 확인할 수 있다. */
@Testcontainers(disabledWithoutDocker = true)
class StudentAccountMigrationTest {
    @Test
    fun `기존 학생은 새 컬럼이 모두 비어 있다`() {
        val schema = freshSchema()
        flyway(schema).target("1.0.16").load().migrate()
        connect(schema).use { conn -> insertStudent(conn, "legacy_01") }

        flyway(schema).load().migrate()

        connect(schema).use { conn ->
            conn.createStatement().use { st ->
                st.executeQuery(
                    """
                    SELECT count(*), count(created_by_user_id), count(consent_confirmed_at),
                        count(consent_form_version), count(age_confirmed_at)
                    FROM student_profiles
                    """,
                ).use { rs ->
                    rs.next()
                    assertThat((1..5).map(rs::getInt)).containsExactly(1, 0, 0, 0, 0)
                }
            }
        }
    }

    @Test
    fun `만든 교사가 있으면 동의 시각과 버전도 있어야 한다`() {
        val schema = freshSchema()
        flyway(schema).target("1.0.17").load().migrate()

        connect(schema).use { conn ->
            val id = insertStudent(conn, "made_01")
            val teacher = "created_by_user_id = '${UUID.randomUUID()}'"

            assertThat(update(conn, id, "$teacher, consent_confirmed_at = now(), consent_form_version = '1.0'"))
                .isEqualTo(1)

            val other = insertStudent(conn, "made_02")
            assertThatThrownBy { update(conn, other, teacher) }
                .isInstanceOfSatisfying(SQLException::class.java) {
                    assertThat(it.sqlState).isEqualTo("23514")
                    assertThat(it.message).contains("ck_student_profiles_consent")
                }
        }
    }

    @Test
    fun `기존 학생은 형식에 맞는 서로 다른 고유 코드를 받는다`() {
        val schema = freshSchema()
        flyway(schema).target("1.0.17").load().migrate()
        connect(schema).use { conn ->
            insertStudent(conn, "code_01")
            insertStudent(conn, "code_02")
        }

        flyway(schema).load().migrate()

        connect(schema).use { conn ->
            val codes = conn.createStatement().use { st ->
                st.executeQuery("SELECT student_code FROM student_profiles").use { rs ->
                    buildList { while (rs.next()) add(rs.getString(1)) }
                }
            }
            assertThat(codes).hasSize(2).doesNotHaveDuplicates()
                .allMatch { it.matches(Regex("[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6}")) }
        }
    }

    @Test
    fun `고유 코드는 비우거나 겹칠 수 없다`() {
        val schema = freshSchema()
        flyway(schema).target("1.0.17").load().migrate()
        val (first, second) = connect(schema).use { conn ->
            insertStudent(conn, "code_03") to insertStudent(conn, "code_04")
        }
        flyway(schema).load().migrate()

        connect(schema).use { conn ->
            assertThatThrownBy { update(conn, first, "student_code = NULL") }
                .isInstanceOfSatisfying(SQLException::class.java) { assertThat(it.sqlState).isEqualTo("23502") }
            val taken = "student_code = (SELECT student_code FROM student_profiles WHERE id = $first)"
            assertThatThrownBy { update(conn, second, taken) }
                .isInstanceOfSatisfying(SQLException::class.java) {
                    assertThat(it.sqlState).isEqualTo("23505")
                    assertThat(it.message).contains("uk_student_profiles_student_code")
                }
        }
    }

    /** 배포 중이거나 되돌렸을 때 이전 리비전은 student_code를 모른 채 학생을 저장한다. */
    @Test
    fun `고유 코드를 보내지 않아도 형식에 맞는 서로 다른 코드가 들어간다`() {
        val schema = freshSchema()
        flyway(schema).load().migrate()

        connect(schema).use { conn ->
            repeat(50) { insertStudent(conn, "old_$it") }

            val codes = conn.createStatement().use { st ->
                st.executeQuery("SELECT student_code FROM student_profiles").use { rs ->
                    buildList { while (rs.next()) add(rs.getString(1)) }
                }
            }
            assertThat(codes).hasSize(50).doesNotHaveDuplicates()
                .allMatch { it.matches(Regex("[ABCDEFGHJKMNPQRSTUVWXYZ23456789]{6}")) }
        }
    }

    /** 테스트가 한 컨테이너를 함께 쓰므로 스키마를 나눠 마이그레이션 상태가 섞이지 않게 한다. */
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

    private fun insertStudent(conn: Connection, loginId: String): Long = conn.createStatement().use { st ->
        st.executeQuery(
            """
            INSERT INTO student_profiles
                (id, user_id, school_id, grade, class_number, seat_number, name, login_id, created_at, updated_at)
            SELECT nextval('student_profiles_seq'), '${UUID.randomUUID()}', id, 1, 1, 1, '학생', '$loginId',
                now(), now()
            FROM schools ORDER BY id LIMIT 1
            RETURNING id
            """,
        ).use { rs ->
            rs.next()
            rs.getLong(1)
        }
    }

    private fun update(conn: Connection, id: Long, assignments: String): Int = conn.createStatement().use { st ->
        st.executeUpdate("UPDATE student_profiles SET $assignments WHERE id = $id")
    }

    companion object {
        @Container
        @JvmStatic
        val postgres = PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine"))
    }
}
