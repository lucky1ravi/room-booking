package com.wissen.product.apps;

import static com.wissen.product.config.TimeConfig.OFFICE;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The record of calls from other apps. It holds no names, titles or keys, and an error's own text
 * is never logged, because it can quote what was sent or read.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CallRecord {

    static final String BENCH_TRACKER = "benchtracker";
    private static final String UNKNOWN = "unknown";
    /** Strangers can't fill the database: at most this many entries for them on one India day. */
    private static final int UNKNOWN_A_DAY = 100;
    /** The number of the database lock under which those entries are counted and added. */
    private static final long UNKNOWN_LOCK = 7_001;

    enum Result { ANSWERED, REFUSED, FAILED }

    private final JdbcClient database;
    private final TransactionTemplate transaction;
    private final Clock clock;

    /** Only one call of an unknown caller at a time may hold a connection, so booking goes on. */
    private final ReentrantLock unknownTurn = new ReentrantLock();
    /** The India day that is known to be full, so that it costs the database nothing more. */
    private volatile LocalDate fullDay;

    /** Committed when this returns. Throws DataAccessException when it can't be written. */
    void add(String app, Result result) {
        add(app, result, clock.instant());
    }

    /** A call with the key that got nothing. It stays refused even when it can't be recorded. */
    void addRefused(String app) {
        try {
            add(app, Result.REFUSED);
        } catch (DataAccessException unwritable) {
            log.error("A refused call from another app can't be recorded.");
        }
    }

    /** A call without the key. It stays refused whether or not it gets an entry. */
    void addRefusedUnknown() {
        Instant now = clock.instant();
        LocalDate day = LocalDate.ofInstant(now, OFFICE);
        if (day.equals(fullDay) || !takeTurn()) {
            return;
        }
        try {
            if (!day.equals(fullDay) && transaction.execute(status -> addBelowCap(now, day))) {
                fullDay = day;
            }
        } catch (DataAccessException | TransactionException unwritable) {
            log.error("A refused call from an unknown caller can't be recorded.");
        } finally {
            unknownTurn.unlock();
        }
    }

    private boolean takeTurn() {
        try {
            boolean taken = unknownTurn.tryLock(2, TimeUnit.SECONDS);
            if (!taken) {
                log.warn("A call from an unknown caller got no entry: too many at once.");
            }
            return taken;
        } catch (InterruptedException stopping) {
            Thread.currentThread().interrupt();
            log.warn("A call from an unknown caller got no entry: the wait was interrupted.");
            return false;
        }
    }

    /**
     * Runs in one transaction. The database lock also counts when an old and a new container
     * overlap. Returns whether the day is now full.
     */
    private boolean addBelowCap(Instant now, LocalDate day) {
        database.sql("SELECT pg_advisory_xact_lock(:lock)").param("lock", UNKNOWN_LOCK).query().singleRow();
        long entries = database.sql("""
                        SELECT count(*) FROM app_call
                        WHERE app = :app AND called_at >= :from AND called_at < :to
                        """)
                .param("app", UNKNOWN)
                .param("from", day.atStartOfDay(OFFICE).toOffsetDateTime())
                .param("to", day.plusDays(1).atStartOfDay(OFFICE).toOffsetDateTime())
                .query(Long.class).single();
        if (entries >= UNKNOWN_A_DAY) {
            return true;
        }
        add(UNKNOWN, Result.REFUSED, now);
        return entries + 1 >= UNKNOWN_A_DAY;
    }

    private void add(String app, Result result, Instant at) {
        database.sql("INSERT INTO app_call (called_at, app, result) VALUES (:at, :app, :result)")
                .param("at", at.atOffset(ZoneOffset.UTC))
                .param("app", app)
                .param("result", result.name().toLowerCase(Locale.ROOT))
                .update();
    }
}
