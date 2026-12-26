package com.wissen.product.account;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads and writes the accounts in app_user. */
@Repository
@RequiredArgsConstructor
public class AccountRepository {

    private static final String COLUMNS = """
            SELECT id, name, email, role, password_hash, password_version,
                   failed_sign_ins, locked_until, switched_off_at
            FROM app_user
            """;

    private final JdbcClient database;

    /** An email address is unique only among the accounts that aren't switched off. */
    public Optional<Account> activeByEmail(String email) {
        return database.sql(COLUMNS + "WHERE email = :email AND switched_off_at IS NULL")
                .param("email", email)
                .query(this::account)
                .optional();
    }

    public Optional<Account> byId(long id) {
        return database.sql(COLUMNS + "WHERE id = :id")
                .param("id", id)
                .query(this::account)
                .optional();
    }

    public List<Account> all() {
        return database.sql(COLUMNS + "ORDER BY lower(name), id")
                .query(this::account)
                .list();
    }

    public boolean hasManager() {
        return database.sql("SELECT EXISTS (SELECT 1 FROM app_user WHERE role = :role)")
                .param("role", Role.MANAGER.value())
                .query(Boolean.class)
                .single();
    }

    public long add(String name, String email, Role role, String passwordHash) {
        return database.sql("""
                        INSERT INTO app_user (name, email, password_hash, role)
                        VALUES (:name, :email, :hash, :role)
                        RETURNING id
                        """)
                .param("name", name)
                .param("email", email)
                .param("hash", passwordHash)
                .param("role", role.value())
                .query(Long.class)
                .single();
    }

    /**
     * Counts a wrong password, and locks the account at the last try allowed. It is one
     * statement, so that tries at the same moment are all counted.
     */
    public void recordFailure(long id, int tries, Instant lockUntil) {
        // After a lock, counting starts again.
        database.sql("""
                        UPDATE app_user SET
                            failed_sign_ins = CASE WHEN failed_sign_ins + 1 >= :tries
                                                   THEN 0 ELSE failed_sign_ins + 1 END,
                            locked_until = CASE WHEN failed_sign_ins + 1 >= :tries
                                                THEN :until ELSE locked_until END
                        WHERE id = :id
                        """)
                .param("tries", tries)
                .param("until", Timestamp.from(lockUntil))
                .param("id", id)
                .update();
    }

    public void clearFailures(long id) {
        database.sql("UPDATE app_user SET failed_sign_ins = 0, locked_until = NULL WHERE id = :id")
                .param("id", id)
                .update();
    }

    /**
     * Saves a new password, which also ends a lock. The new version ends the older sessions. False
     * when there is no active account with this number.
     */
    public boolean setPassword(long id, String passwordHash) {
        return database.sql("""
                        UPDATE app_user SET password_hash = :hash, password_version = password_version + 1,
                            failed_sign_ins = 0, locked_until = NULL
                        WHERE id = :id AND switched_off_at IS NULL
                        """)
                .param("hash", passwordHash)
                .param("id", id)
                .update() == 1;
    }

    private Account account(ResultSet row, int number) throws SQLException {
        Timestamp locked = row.getTimestamp("locked_until");
        return new Account(
                row.getLong("id"),
                row.getString("name"),
                row.getString("email"),
                Role.of(row.getString("role")),
                row.getString("password_hash"),
                row.getInt("password_version"),
                row.getInt("failed_sign_ins"),
                locked == null ? null : locked.toInstant(),
                row.getTimestamp("switched_off_at") == null);
    }
}
