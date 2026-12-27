package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** REQ-3: rooms that exist before the release start with no screen. */
class ExistingRoomsScreenTest {

    private static FluentConfiguration flyway(DataSource database) {
        return Flyway.configure()
                .dataSource(database)
                .locations("classpath:db/migration")
                .placeholders(Map.of("appUser", "app"));
    }

    @Test
    void req_3_a_old_rooms_have_no_screen_and_keep_name_size_and_bookings() throws Exception {
        try (EmbeddedPostgres server = EmbeddedPostgres.builder()
                .setServerConfig("unix_socket_directories", "")
                .start()) {
            DataSource database = server.getPostgresDatabase();
            JdbcClient sql = JdbcClient.create(database);
            // The database as it is in today's release.
            flyway(database).target("5").load().migrate();
            sql.sql("INSERT INTO app_user (name, email, password_hash, role) "
                    + "VALUES ('Asha Invented', 'asha@example.com', 'x', 'staff')").update();
            sql.sql("INSERT INTO room (name, size, removed_at) VALUES ('Old store', 2, now())").update();
            sql.sql("INSERT INTO booking (room_id, user_id, title, starts_at, ends_at) "
                    + "SELECT r.id, u.id, 'Planning', '2026-12-28T04:30:00Z', '2026-12-28T06:30:00Z' "
                    + "FROM room r, app_user u WHERE r.name = 'Tulsi'").update();
            String rooms = "SELECT id, name, size, created_at, removed_at FROM room ORDER BY id";
            String bookings = "SELECT * FROM booking ORDER BY id";
            List<Map<String, Object>> roomsBefore = sql.sql(rooms).query().listOfRows();
            List<Map<String, Object>> bookingsBefore = sql.sql(bookings).query().listOfRows();

            flyway(database).load().migrate();

            assertThat(sql.sql("SELECT count(*) FROM information_schema.columns "
                    + "WHERE table_name = 'room' AND column_name = 'has_screen'")
                    .query(Integer.class).single())
                    .as("the column room.has_screen of 05-data-model.md").isEqualTo(1);
            assertThat(sql.sql("SELECT count(*) FROM room WHERE has_screen IS DISTINCT FROM false")
                    .query(Integer.class).single())
                    .as("old rooms with a screen or with nothing said").isZero();
            assertThat(sql.sql(rooms).query().listOfRows()).isEqualTo(roomsBefore);
            assertThat(sql.sql(bookings).query().listOfRows()).isEqualTo(bookingsBefore);
        }
    }
}
