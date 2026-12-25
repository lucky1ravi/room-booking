package com.wissen.product.support;

import com.wissen.product.account.Account;
import com.wissen.product.account.AccountRepository;
import com.wissen.product.account.Role;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The whole app against a real PostgreSQL that the tests start themselves. It needs no
 * Docker and no network, but it refuses to run as root.
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class ApiTest {

    protected static final String PASSWORD = "a long test password";
    protected static final String MANAGER_EMAIL = "manager@example.com";
    private static final EmbeddedPostgres DATABASE = start();

    @Autowired
    protected MockMvc api;
    @Autowired
    protected AccountRepository accounts;
    @Autowired
    protected JdbcClient database;
    @Autowired
    protected PasswordEncoder passwords;

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry settings) {
        settings.add("spring.datasource.url",
                () -> "jdbc:postgresql://localhost:" + DATABASE.getPort() + "/postgres");
        settings.add("spring.datasource.password", () -> "only-for-tests");
        settings.add("spring.flyway.user", () -> "postgres");
        settings.add("spring.flyway.password", () -> "postgres");
        settings.add("product.first-admin-email", () -> MANAGER_EMAIL);
        settings.add("product.first-admin-password", () -> PASSWORD);
    }

    /** A new account with its own email address and the test password. */
    protected Account person(Role role) {
        long id = accounts.add("Test " + role.value(), UUID.randomUUID() + "@example.com", role,
                passwords.encode(PASSWORD));
        return accounts.byId(id).orElseThrow();
    }

    protected static int databasePort() {
        return DATABASE.getPort();
    }

    /** Only the owner gets in without a password, so that the app's one is really checked. */
    private static EmbeddedPostgres start() {
        try {
            Path data = Files.createTempDirectory("product-db").resolve("data");
            // Only over the network on this computer: a closed test box allows no other way.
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
