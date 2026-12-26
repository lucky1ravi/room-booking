package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/** REQ-8: no overlapping bookings. */
class NoOverlapTest extends RoomBookingApi {

    /** Starts both calls at the same moment. */
    private static List<Reply> together(Callable<Reply> one, Callable<Reply> two) throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        try {
            List<Future<Reply>> running = new ArrayList<>();
            for (Callable<Reply> call : List.of(one, two)) {
                running.add(threads.submit(() -> {
                    start.await();
                    return call.call();
                }));
            }
            return List.of(running.get(0).get(), running.get(1).get());
        } finally {
            threads.shutdownNow();
        }
    }

    @Test
    void req_8_a_an_overlapping_time_is_refused_as_taken() throws Exception {
        Person first = person();
        Person second = person();
        Room room = room();
        booked(first, room, day(2), "10:00", "11:00", "First");

        Reply reply = book(second, room, day(2), "10:30", "11:30", "Second");

        assertRefused(reply, 409, "taken");
        assertThat(bookingsIn(room)).isEqualTo(1);
    }

    @Test
    void req_8_b_one_booking_may_start_when_another_ends() throws Exception {
        Person first = person();
        Person second = person();
        Room room = room();
        booked(first, room, day(2), "10:00", "11:00", "Middle");

        booked(second, room, day(2), "11:00", "12:00", "After");
        booked(second, room, day(2), "09:00", "10:00", "Before");

        assertThat(bookingsIn(room)).isEqualTo(3);
    }

    @Test
    void req_8_c_of_two_people_at_the_same_moment_exactly_one_gets_the_room() throws Exception {
        Person first = person();
        Person second = person();
        for (int round = 0; round < 3; round++) {
            Room room = room();
            int when = 2 + round;

            List<Reply> replies = together(
                    () -> book(first, room, day(when), "10:00", "11:00", "First"),
                    () -> book(second, room, day(when), "10:00", "11:00", "Second"));

            assertThat(replies).filteredOn(Reply::ok).hasSize(1);
            assertThat(replies).filteredOn(reply -> !reply.ok()).singleElement()
                    .satisfies(reply -> assertRefused(reply, 409, "taken"));
            assertThat(bookingsIn(room)).isEqualTo(1);
        }
    }

    @Test
    void req_8_d_pressing_book_twice_makes_one_booking() throws Exception {
        Person person = person();
        Room room = room();

        List<Reply> replies = together(
                () -> book(person, room, day(2), "14:00", "15:00", "Twice"),
                () -> book(person, room, day(2), "14:00", "15:00", "Twice"));

        assertThat(replies).allMatch(Reply::ok);
        assertThat(bookingsIn(room)).isEqualTo(1);
    }
}
