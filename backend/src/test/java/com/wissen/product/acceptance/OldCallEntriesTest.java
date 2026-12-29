package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.config.IntervalTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.scheduling.config.Task;

/**
 * REQ-7: delete old call entries. "The daily deletion has run" means: what the app's own Spring
 * timers run has run. The test runs it at once and doesn't wait for the timer.
 */
class OldCallEntriesTest extends AppCallApi {

    @Autowired(required = false)
    private List<ScheduledTaskHolder> timers = List.of();

    private void runTheDailyDeletion() {
        List<Task> tasks = timers.stream()
                .flatMap(holder -> holder.getScheduledTasks().stream())
                .map(scheduled -> scheduled.getTask())
                .toList();
        assertThat(tasks).as("a timer in the app that runs by itself").isNotEmpty();
        tasks.stream()
                .filter(task -> !(task instanceof IntervalTask timed)
                        || timed.getIntervalDuration().compareTo(Duration.ofDays(1)) <= 0)
                .forEach(task -> task.getRunnable().run());
    }

    private void entry(String age) {
        database.sql("INSERT INTO app_call (called_at, app, result) "
                + "VALUES (now() - interval '" + age + "', 'benchtracker', 'answered')").update();
    }

    private long count(String table) {
        return database.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }

    @Test
    void req_7_a_an_entry_of_1_year_and_1_day_is_deleted_and_nothing_else() throws Exception {
        on(today.minusDays(800), roomNamed("Neem"), booker("Asha"), "09:00", "10:00", "Long ago");
        entry("1 year 1 day");
        long bookings = count("booking");
        long accounts = count("app_user");

        runTheDailyDeletion();

        assertThat(count("app_call")).isZero();
        assertThat(count("booking")).isEqualTo(bookings);
        assertThat(count("app_user")).isEqualTo(accounts);
    }

    @Test
    void req_7_b_an_entry_of_364_days_stays() {
        entry("364 days");

        runTheDailyDeletion();

        assertThat(count("app_call")).isEqualTo(1);
    }
}
