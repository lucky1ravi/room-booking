package com.wissen.product.acceptance;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.ServletException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Room Booking as another app sees it: the call of 05-contract.md and the table app_call of
 * 05-data-model.md. Bench Tracker's key is set with APPS_BENCHTRACKER_KEY, and the app's clock is
 * set by the test. Every test has an India day of its own.
 */
@Import(AppCallApi.SetClock.class)
public abstract class AppCallApi extends RoomBookingApi {

    /** The made-up key of the contract's example. */
    protected static final String KEY = "made-up-key-for-tests-only-000001";
    protected static final String WRONG_KEY = "made-up-wrong-key-for-tests-0000002";
    protected static final String PATH = "/api/apps/bookings/today";

    private static final AtomicInteger DAYS = new AtomicInteger();

    @DynamicPropertySource
    static void appKey(DynamicPropertyRegistry settings) {
        settings.add("APPS_BENCHTRACKER_KEY", () -> KEY);
    }

    static final class TestClock extends Clock {

        private volatile Instant now = Instant.parse("2031-01-01T06:30:00Z");

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(now, zone);
        }
    }

    @TestConfiguration
    static class SetClock {

        @Bean
        @Primary
        TestClock testClock() {
            return new TestClock();
        }
    }

    @Autowired
    private TestClock clock;

    /** This test's "today" in India. */
    protected LocalDate today;

    @BeforeEach
    void aDayOfItsOwn() {
        today = LocalDate.of(2031, 1, 10).plusDays(10L * DAYS.incrementAndGet());
        at("12:00");
        database.sql("DELETE FROM booking").update();
        if (database.sql("SELECT to_regclass('app_call') IS NOT NULL").query(Boolean.class).single()) {
            database.sql("DELETE FROM app_call").update();
        }
    }

    protected void at(String time) {
        at(today, time);
    }

    protected void at(LocalDate day, String time) {
        clock.now = moment(day, time).toInstant();
    }

    protected static OffsetDateTime moment(LocalDate day, String time) {
        return day.atTime(LocalTime.parse(time)).atZone(IST).toOffsetDateTime();
    }

    // ---- calls

    protected record Answer(int status, String body, String contentType, String cacheControl, String headers) {
    }

    protected Answer call(String method, String path, String... authorization) throws Exception {
        var request = request(HttpMethod.valueOf(method), path).secure(true);
        if (authorization.length > 0) {
            request.header("Authorization", (Object[]) authorization);
        }
        try {
            var response = api.perform(request).andReturn().getResponse();
            StringBuilder headers = new StringBuilder();
            response.getHeaderNames()
                    .forEach(name -> headers.append(name).append('=').append(response.getHeaders(name)).append('\n'));
            return new Answer(response.getStatus(), response.getContentAsString(), response.getContentType(),
                    response.getHeader("Cache-Control"), headers.toString());
        } catch (ServletException unhandled) {
            // A server would answer this with 500 and no data.
            return new Answer(500, "", null, null, "");
        }
    }

    protected Answer callWith(String key) throws Exception {
        return call("GET", PATH, "Bearer " + key);
    }

    protected List<Map<String, Object>> list() throws Exception {
        Answer answer = callWith(KEY);
        org.assertj.core.api.Assertions.assertThat(answer.status())
                .as("the list, answer %s", answer.body()).isEqualTo(200);
        return JsonPath.read(answer.body(), "$.bookings");
    }

    /** Each entry as "room start end title". */
    protected List<String> lines() throws Exception {
        return list().stream()
                .map(b -> b.get("room") + " " + b.get("start") + " " + b.get("end") + " " + b.get("title"))
                .toList();
    }

    // ---- data

    /** The room in use with this name; made when there is none. */
    protected Room roomNamed(String name) {
        Long id = database.sql("SELECT id FROM room WHERE name = :name AND removed_at IS NULL")
                .param("name", name)
                .query(Long.class).optional()
                .orElseGet(() -> database.sql("INSERT INTO room (name, size) VALUES (:name, 4) RETURNING id")
                        .param("name", name)
                        .query(Long.class).single());
        return new Room(id, name);
    }

    protected Person booker(String name) {
        String email = unique("booker").toLowerCase() + "@example.com";
        long id = database.sql("INSERT INTO app_user (name, email, password_hash, role) "
                + "VALUES (:name, :email, 'no-password-hash', 'staff') RETURNING id")
                .param("name", name)
                .param("email", email)
                .query(Long.class).single();
        return new Person(id, name, email, null);
    }

    protected long on(LocalDate day, Room room, Person person, String start, String end, String title) {
        return stored(person, room, moment(day, start), moment(day, end), title);
    }

    protected void cancelled(long booking, String reason) {
        database.sql("UPDATE booking SET cancelled_at = created_at, cancel_reason = :reason WHERE id = :id")
                .param("reason", reason)
                .param("id", booking)
                .update();
    }

    // ---- the call record

    protected record Entry(Instant calledAt, String app, String result) {
    }

    protected List<Entry> entries() {
        return database.sql("SELECT called_at, app, result FROM app_call ORDER BY id")
                .query((row, n) -> new Entry(row.getObject("called_at", OffsetDateTime.class).toInstant(),
                        row.getString("app"), row.getString("result")))
                .list();
    }

    /** Every entry with all its columns, as text. */
    protected String wholeRecord() {
        return database.sql("SELECT coalesce(string_agg(row_to_json(c)::text, ' '), '') FROM app_call c")
                .query(String.class).single();
    }

    protected void addEntries(int count, String app, String result, OffsetDateTime when) {
        database.sql("INSERT INTO app_call (called_at, app, result) "
                + "SELECT :when, :app, :result FROM generate_series(1, " + count + ")")
                .param("when", when)
                .param("app", app)
                .param("result", result)
                .update();
    }

    protected long unknownEntries() {
        return database.sql("SELECT count(*) FROM app_call WHERE app = 'unknown'").query(Long.class).single();
    }

    /** Until mendRecord(), no entry can be written. */
    protected void breakRecord() {
        database.sql("CREATE OR REPLACE FUNCTION test_no_entry() RETURNS trigger LANGUAGE plpgsql "
                + "AS $$ BEGIN RAISE EXCEPTION 'no entry, says the test'; END $$").update();
        database.sql("CREATE TRIGGER test_no_entry BEFORE INSERT ON app_call "
                + "FOR EACH ROW EXECUTE FUNCTION test_no_entry()").update();
    }

    protected void mendRecord() {
        database.sql("DROP TRIGGER IF EXISTS test_no_entry ON app_call").update();
    }

    /** Until mendList(), the app can't read bookings. */
    protected void breakList() {
        database.sql("REVOKE SELECT ON booking FROM app").update();
    }

    protected void mendList() {
        database.sql("GRANT SELECT ON booking TO app").update();
    }
}
