package com.wissen.product.apps;

import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Entries of the call record are kept for one year. */
@Slf4j
@Component
@RequiredArgsConstructor
class OldCallDeletion {

    private final JdbcClient database;

    /** One minute after the start, then every 6 hours. */
    @Scheduled(initialDelay = 1, fixedDelay = 6 * 60, timeUnit = TimeUnit.MINUTES)
    void run() {
        try {
            database.sql("SELECT delete_old_app_calls()").query().singleRow();
        } catch (DataAccessException failed) {
            // Left to itself, the timer would log the error's own text.
            log.error("Old entries of the call record can't be deleted. The next run tries again.");
        }
    }
}
