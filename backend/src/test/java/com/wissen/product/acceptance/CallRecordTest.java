package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/** REQ-6: record each call from another app. */
class CallRecordTest extends AppCallApi {

    @Test
    void req_6_a_an_answered_call_is_one_entry_with_time_app_and_result_only() throws Exception {
        on(today, roomNamed("Neem"), booker("Quillon"), "09:00", "09:30", "Zebra");
        at("10:15");

        assertThat(callWith(KEY).status()).isEqualTo(200);

        assertThat(entries()).containsExactly(
                new Entry(moment(today, "10:15").toInstant(), "benchtracker", "answered"));
        assertThat(database.sql("SELECT column_name FROM information_schema.columns "
                + "WHERE table_name = 'app_call'").query(String.class).list())
                .containsExactlyInAnyOrder("id", "called_at", "app", "result");
        assertThat(wholeRecord()).doesNotContain("Quillon").doesNotContain("Zebra").doesNotContain(KEY);
    }

    @Test
    void req_6_a_a_list_that_cannot_be_read_is_answered_500_and_recorded_as_failed() throws Exception {
        at("10:15");
        Answer answer;
        breakList();
        try {
            answer = callWith(KEY);
        } finally {
            mendList();
        }

        assertThat(answer.status()).isEqualTo(500);
        assertThat(entries()).containsExactly(
                new Entry(moment(today, "10:15").toInstant(), "benchtracker", "failed"));
    }

    @Test
    void req_6_b_a_wrong_key_is_recorded_as_unknown_and_refused() throws Exception {
        at("10:15");

        assertThat(callWith(WRONG_KEY).status()).isEqualTo(401);

        assertThat(entries()).containsExactly(
                new Entry(moment(today, "10:15").toInstant(), "unknown", "refused"));
        assertThat(wholeRecord()).doesNotContain(WRONG_KEY);
    }

    @Test
    void req_6_b_another_path_or_method_with_the_key_is_404_and_recorded_as_refused() throws Exception {
        assertThat(call("GET", "/api/apps/bookings/tomorrow", "Bearer " + KEY).status()).isEqualTo(404);
        assertThat(call("POST", PATH, "Bearer " + KEY).status()).isEqualTo(404);

        assertThat(entries()).extracting(Entry::app, Entry::result).containsExactly(
                org.assertj.core.groups.Tuple.tuple("benchtracker", "refused"),
                org.assertj.core.groups.Tuple.tuple("benchtracker", "refused"));
    }

    @Test
    void req_6_c_without_an_entry_there_are_no_bookings() throws Exception {
        on(today, roomNamed("Neem"), booker("Quillon"), "09:00", "09:30", "Zebra");
        assertThat(callWith(KEY).status()).isEqualTo(200);

        Answer answer;
        breakRecord();
        try {
            answer = callWith(KEY);
        } finally {
            mendRecord();
        }

        assertThat(answer.status()).isEqualTo(500);
        assertThat(answer.body()).doesNotContain("Quillon").doesNotContain("Zebra");
    }

    @Test
    void req_6_d_50_calls_at_once_after_99_entries_make_exactly_100() throws Exception {
        addEntries(99, "unknown", "refused", moment(today, "09:00"));
        CountDownLatch go = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(50);
        List<Integer> statuses = new ArrayList<>();
        try {
            List<Future<Integer>> calls = new ArrayList<>();
            for (int i = 0; i < 50; i++) {
                boolean withKey = i % 2 == 0;
                calls.add(pool.submit(() -> {
                    go.await();
                    return (withKey ? callWith(WRONG_KEY) : call("GET", PATH)).status();
                }));
            }
            go.countDown();
            for (Future<Integer> one : calls) {
                statuses.add(one.get(60, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(statuses).hasSize(50).containsOnly(401);
        assertThat(unknownEntries()).isEqualTo(100);
        for (int i = 0; i < 5; i++) {
            assertThat(callWith(WRONG_KEY).status()).isEqualTo(401);
        }
        assertThat(unknownEntries()).isEqualTo(100);
    }

    @Test
    void req_6_e_after_100_unknown_entries_bench_tracker_still_gets_the_list_and_an_entry() throws Exception {
        addEntries(100, "unknown", "refused", moment(today, "09:00"));

        assertThat(callWith(KEY).status()).isEqualTo(200);

        assertThat(entries()).filteredOn(e -> e.app().equals("benchtracker")).extracting(Entry::result)
                .containsExactly("answered");
    }

    @Test
    void req_6_f_the_next_india_day_unknown_calls_are_recorded_again() throws Exception {
        addEntries(100, "unknown", "refused", moment(today, "09:00"));
        at("23:59");
        assertThat(callWith(WRONG_KEY).status()).isEqualTo(401);
        assertThat(unknownEntries()).as("the day is full").isEqualTo(100);

        at(today.plusDays(1), "00:01");
        assertThat(callWith(WRONG_KEY).status()).isEqualTo(401);

        assertThat(unknownEntries()).isEqualTo(101);
    }
}
