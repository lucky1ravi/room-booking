package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.jayway.jsonpath.JsonPath;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Room Booking seen from outside: the calls of 05-architecture.md, and the tables of
 * 05-data-model.md to check what was saved.
 *
 * <p>The names that the calls take:
 * <ul>
 * <li>POST /api/sign-in: a form with email and password</li>
 * <li>POST /api/bookings: room (the room's id), day, start, end, title</li>
 * <li>POST /api/people: name, email, password</li>
 * <li>POST /api/people/{id}/password: password</li>
 * <li>POST /api/rooms: name, size</li>
 * <li>POST /api/rooms/{id}/remove and /api/people/{id}/switch-off: bookings (the confirmed number)</li>
 * </ul>
 * The first office manager comes from the settings that the app reads today
 * (product.first-admin-email and product.first-admin-password).
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class RoomBookingApi {

    protected static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    protected static final String PASSWORD = "monsoon8";
    protected static final String MANAGER_EMAIL = "manager@example.com";
    protected static final String MANAGER_PASSWORD = "manager-first-password-2026";

    private static final EmbeddedPostgres DATABASE = start();
    private static final AtomicInteger ADDRESSES = new AtomicInteger();

    @Autowired
    protected MockMvc api;

    /** Looks into the database as its owner. */
    protected final JdbcClient database = JdbcClient.create(DATABASE.getPostgresDatabase());

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry settings) {
        settings.add("spring.datasource.url",
                () -> "jdbc:postgresql://localhost:" + DATABASE.getPort() + "/postgres");
        settings.add("spring.datasource.password", () -> "only-for-tests");
        settings.add("spring.flyway.user", () -> "postgres");
        settings.add("spring.flyway.password", () -> "postgres");
        settings.add("product.secret-key", () -> "dGVzdC1vbmx5LWtleS10aGlydHktdHdvLWJ5dGVzISE=");
        settings.add("product.first-company", () -> "Office");
        settings.add("product.first-admin-email", () -> MANAGER_EMAIL);
        settings.add("product.first-admin-password", () -> MANAGER_PASSWORD);
    }

    public record Reply(int status, String body, String cacheControl) {

        public boolean ok() {
            return status >= 200 && status < 300;
        }

        public Object json() {
            return JsonPath.parse(body).json();
        }
    }

    public record Person(long id, String name, String email, MockHttpSession session) {
    }

    public record Room(long id, String name) {
    }

    // ---- calls

    private Reply send(MockHttpServletRequestBuilder request, MockHttpSession session) throws Exception {
        if (session != null) {
            request.session(session);
        }
        var response = api.perform(request.secure(true)).andReturn().getResponse();
        return new Reply(response.getStatus(), response.getContentAsString(),
                response.getHeader("Cache-Control"));
    }

    protected Reply read(MockHttpSession session, String path) throws Exception {
        return send(get(path), session);
    }

    protected Reply change(MockHttpSession session, String path, Map<String, ?> body) throws Exception {
        return send(post(path).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json(body)),
                session);
    }

    private static String json(Map<String, ?> body) {
        List<String> fields = new ArrayList<>();
        body.forEach((key, value) -> fields.add("\"" + key + "\":"
                + (value instanceof Number ? value.toString()
                        : "\"" + value.toString().replace("\\", "\\\\").replace("\"", "\\\"") + "\"")));
        return "{" + String.join(",", fields) + "}";
    }

    public record SignIn(Reply reply, MockHttpSession session) {
    }

    /** Each try comes from its own address, so that the limit of 30 a minute plays no part. */
    protected SignIn trySignIn(String email, String password) throws Exception {
        int n = ADDRESSES.incrementAndGet();
        String address = "10." + (n / 65536 % 256) + "." + (n / 256 % 256) + "." + (n % 256);
        var result = api.perform(post("/api/sign-in").secure(true).with(csrf())
                .header("X-Forwarded-For", address)
                .with(request -> {
                    request.setRemoteAddr(address);
                    return request;
                })
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("email", email)
                .param("username", email)
                .param("password", password)).andReturn();
        var response = result.getResponse();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        return new SignIn(new Reply(response.getStatus(), response.getContentAsString(),
                response.getHeader("Cache-Control")), session == null ? new MockHttpSession() : session);
    }

    protected MockHttpSession signIn(String email, String password) throws Exception {
        SignIn tried = trySignIn(email, password);
        assertThat(tried.reply().ok())
                .as("sign-in with email and password, answer %s %s", tried.reply().status(), tried.reply().body())
                .isTrue();
        assertThat(read(tried.session(), "/api/me").status()).as("signed in after sign-in").isEqualTo(200);
        return tried.session();
    }

    protected boolean canSignIn(String email, String password) throws Exception {
        SignIn tried = trySignIn(email, password);
        return tried.reply().ok() && read(tried.session(), "/api/me").status() == 200;
    }

    protected MockHttpSession manager() throws Exception {
        return signIn(MANAGER_EMAIL, MANAGER_PASSWORD);
    }

    protected static String unique(String start) {
        return start + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    protected Reply addPerson(MockHttpSession by, String name, String email, String password) throws Exception {
        return change(by, "/api/people", Map.of("name", name, "email", email, "password", password));
    }

    /** A new staff member, added by the manager and signed in. */
    protected Person person() throws Exception {
        String name = unique("Person");
        String email = name.toLowerCase() + "@example.com";
        Reply added = addPerson(manager(), name, email, PASSWORD);
        assertThat(added.ok()).as("add a person: %s %s", added.status(), added.body()).isTrue();
        return new Person(userId(email), name, email, signIn(email, PASSWORD));
    }

    /** A second office manager, so that a test can fill up a manager's bookings. */
    protected Person otherManager() throws Exception {
        // First: the app must be able to sign a manager in at all.
        manager();
        String name = unique("Boss");
        String email = name.toLowerCase() + "@example.com";
        database.sql("INSERT INTO app_user (name, email, password_hash, password_version, role, created_at) "
                + "VALUES (:name, :email, :hash, 1, 'manager', now())")
                .param("name", name)
                .param("email", email)
                .param("hash", new BCryptPasswordEncoder(12).encode(PASSWORD))
                .update();
        return new Person(userId(email), name, email, signIn(email, PASSWORD));
    }

    protected long userId(String email) {
        return database.sql("SELECT id FROM app_user WHERE email = :email AND switched_off_at IS NULL")
                .param("email", email)
                .query(Long.class).single();
    }

    protected long countAccounts(String email) {
        return database.sql("SELECT count(*) FROM app_user WHERE lower(email) = lower(:email)")
                .param("email", email)
                .query(Long.class).single();
    }

    protected Room room() throws Exception {
        String name = unique("Room");
        Reply added = change(manager(), "/api/rooms", Map.of("name", name, "size", 6));
        assertThat(added.ok()).as("add a room: %s %s", added.status(), added.body()).isTrue();
        return new Room(roomId(name), name);
    }

    protected long roomId(String name) {
        return database.sql("SELECT id FROM room WHERE name = :name AND removed_at IS NULL")
                .param("name", name)
                .query(Long.class).single();
    }

    protected static LocalDate day(int fromToday) {
        return LocalDate.now(IST).plusDays(fromToday);
    }

    protected Reply book(Person person, Room room, LocalDate day, String start, String end, String title)
            throws Exception {
        return change(person.session(), "/api/bookings", Map.of("room", room.id(), "roomId", room.id(),
                "day", day.toString(), "start", start, "end", end, "title", title));
    }

    /** Books, expects success and returns the booking's id. */
    protected long booked(Person person, Room room, LocalDate day, String start, String end, String title)
            throws Exception {
        Reply reply = book(person, room, day, start, end, title);
        assertThat(reply.ok()).as("book: %s %s", reply.status(), reply.body()).isTrue();
        return database.sql("SELECT id FROM booking WHERE room_id = :room AND user_id = :user "
                + "AND title = :title AND cancelled_at IS NULL")
                .param("room", room.id())
                .param("user", person.id())
                .param("title", title)
                .query(Long.class).single();
    }

    /** Puts a booking straight into the database, for times that nobody can book any more. */
    protected long stored(Person person, Room room, OffsetDateTime start, OffsetDateTime end, String title) {
        return database.sql("INSERT INTO booking (room_id, user_id, title, starts_at, ends_at, created_at) "
                + "VALUES (:room, :user, :title, :start, :end, now()) RETURNING id")
                .param("room", room.id())
                .param("user", person.id())
                .param("title", title)
                .param("start", start)
                .param("end", end)
                .query(Long.class).single();
    }

    protected static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }

    protected Reply cancel(MockHttpSession by, long booking) throws Exception {
        return change(by, "/api/bookings/" + booking + "/cancel", Map.of());
    }

    protected Reply removeRoom(MockHttpSession by, long room, int confirmed) throws Exception {
        return change(by, "/api/rooms/" + room + "/remove", Map.of("bookings", confirmed, "confirmed", confirmed));
    }

    protected Reply switchOff(MockHttpSession by, long user, int confirmed) throws Exception {
        return change(by, "/api/people/" + user + "/switch-off",
                Map.of("bookings", confirmed, "confirmed", confirmed));
    }

    protected Reply setPassword(MockHttpSession by, long user, String password) throws Exception {
        return change(by, "/api/people/" + user + "/password", Map.of("password", password));
    }

    // ---- what is saved

    protected long bookingsIn(Room room) {
        return database.sql("SELECT count(*) FROM booking WHERE room_id = :room AND cancelled_at IS NULL")
                .param("room", room.id())
                .query(Long.class).single();
    }

    protected boolean isCancelled(long booking) {
        return database.sql("SELECT cancelled_at IS NOT NULL FROM booking WHERE id = :id")
                .param("id", booking)
                .query(Boolean.class).single();
    }

    protected String cancelReason(long booking) {
        return database.sql("SELECT coalesce(cancel_reason, '') FROM booking WHERE id = :id")
                .param("id", booking)
                .query(String.class).single();
    }

    // ---- what is answered

    /** Every object in the answer that has this field, in the order of the answer. */
    protected static List<Map<String, Object>> objectsWith(Object json, String field) {
        List<Map<String, Object>> found = new ArrayList<>();
        collect(json, field, found);
        return found;
    }

    private static void collect(Object json, String field, List<Map<String, Object>> found) {
        if (json instanceof Map<?, ?> map) {
            Map<String, Object> object = new LinkedHashMap<>();
            map.forEach((key, value) -> object.put(String.valueOf(key), value));
            if (object.containsKey(field)) {
                found.add(object);
            }
            object.values().forEach(value -> collect(value, field, found));
        } else if (json instanceof List<?> list) {
            list.forEach(value -> collect(value, field, found));
        }
    }

    /** All texts and numbers in an answer. */
    protected static List<String> values(Object json) {
        List<String> found = new ArrayList<>();
        if (json instanceof Map<?, ?> map) {
            map.values().forEach(value -> found.addAll(values(value)));
        } else if (json instanceof List<?> list) {
            list.forEach(value -> found.addAll(values(value)));
        } else if (json != null) {
            found.add(json.toString());
        }
        return found;
    }

    /** The room in the day view, or null when it isn't shown. */
    protected Map<String, Object> shownRoom(MockHttpSession who, LocalDate day, String name) throws Exception {
        Reply reply = read(who, "/api/days/" + day);
        assertThat(reply.status()).as("day view: %s", reply.body()).isEqualTo(200);
        return objectsWith(reply.json(), "size").stream()
                .filter(room -> name.equals(room.get("name")))
                .findFirst().orElse(null);
    }

    protected List<Map<String, Object>> shownBookings(MockHttpSession who, LocalDate day, String room)
            throws Exception {
        Map<String, Object> shown = shownRoom(who, day, room);
        assertThat(shown).as("room %s in the day view", room).isNotNull();
        return objectsWith(shown, "title");
    }

    protected List<Map<String, Object>> myBookings(Person person) throws Exception {
        Reply reply = read(person.session(), "/api/my-bookings");
        assertThat(reply.status()).as("my bookings: %s", reply.body()).isEqualTo(200);
        return objectsWith(reply.json(), "title");
    }

    protected static boolean markedCancelled(Map<String, Object> booking) {
        return booking.entrySet().stream().anyMatch(field -> {
            String key = field.getKey().toLowerCase();
            Object value = field.getValue();
            // Not "canCancel" or "cancellable", which say what may still be done.
            boolean cancelField = (key.contains("cancelled") || key.contains("canceled") || key.contains("reason"))
                    && value != null && !Boolean.FALSE.equals(value) && !"".equals(value);
            boolean cancelValue = value instanceof String text && !key.equals("title")
                    && (text.toLowerCase().contains("cancelled") || text.toLowerCase().contains("canceled")
                            || text.equalsIgnoreCase("room_removed"));
            return cancelField || cancelValue;
        });
    }

    /** A refusal has this status and a sentence that holds these words. */
    protected static void assertRefused(Reply reply, int status, String... words) {
        assertThat(reply.status()).as("status, answer %s", reply.body()).isEqualTo(status);
        for (String word : words) {
            assertThat(values(reply.json())).as("the sentence for the screen")
                    .anyMatch(text -> text.contains(" ") && text.toLowerCase().contains(word.toLowerCase()));
        }
    }

    /** Only the owner gets in without a password, so that the app's one is really checked. */
    private static EmbeddedPostgres start() {
        try {
            Path data = Files.createTempDirectory("acceptance-db").resolve("data");
            EmbeddedPostgres started = EmbeddedPostgres.builder()
                    .setDataDirectory(data)
                    .setServerConfig("unix_socket_directories", "")
                    .start();
            Files.writeString(data.resolve("pg_hba.conf"), """
                    host all postgres 127.0.0.1/32 trust
                    host all postgres ::1/128 trust
                    host all all 127.0.0.1/32 scram-sha-256
                    host all all ::1/128 scram-sha-256
                    """);
            try (Connection owner = started.getPostgresDatabase().getConnection();
                    Statement reload = owner.createStatement()) {
                reload.execute("SELECT pg_reload_conf()");
            }
            return started;
        } catch (IOException | SQLException problem) {
            throw new IllegalStateException("The test database can't start.", problem);
        }
    }
}
