package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/** REQ-10: at most 3 bookings to come. */
class ThreeToComeTest extends RoomBookingApi {

    @Test
    void req_10_a_a_fourth_booking_is_refused() throws Exception {
        Person person = person();
        Room room = room();
        for (int i = 1; i <= 3; i++) {
            booked(person, room, day(i), "09:00", "10:00", "Number " + i);
        }

        Reply reply = book(person, room, day(4), "09:00", "10:00", "Number four");

        assertRefused(reply, 409, "3");
        assertThat(bookingsIn(room)).isEqualTo(3);
    }

    @Test
    void req_10_b_a_cancelled_booking_no_longer_counts() throws Exception {
        Person person = person();
        Room room = room();
        long first = booked(person, room, day(1), "09:00", "10:00", "Number 1");
        booked(person, room, day(2), "09:00", "10:00", "Number 2");
        booked(person, room, day(3), "09:00", "10:00", "Number 3");

        assertThat(cancel(person.session(), first).ok()).isTrue();

        booked(person, room, day(4), "09:00", "10:00", "Replacement");
        assertThat(book(person, room, day(5), "09:00", "10:00", "One too many").status()).isEqualTo(409);
    }

    @Test
    void req_10_b_an_ended_booking_no_longer_counts() throws Exception {
        Person person = person();
        Room room = room();
        stored(person, room, now().minusDays(2), now().minusDays(2).plusHours(1), "Over");
        booked(person, room, day(2), "09:00", "10:00", "Number 2");
        booked(person, room, day(3), "09:00", "10:00", "Number 3");

        booked(person, room, day(4), "09:00", "10:00", "Third to come");

        assertThat(book(person, room, day(5), "09:00", "10:00", "One too many").status()).isEqualTo(409);
    }

    @Test
    void req_10_c_two_at_the_same_moment_with_2_bookings_make_only_one_more() throws Exception {
        Person person = person();
        Room room = room();
        Room other = room();
        booked(person, room, day(1), "09:00", "10:00", "Number 1");
        booked(person, room, day(2), "09:00", "10:00", "Number 2");

        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService threads = Executors.newFixedThreadPool(2);
        List<Reply> replies = new ArrayList<>();
        try {
            List<Future<Reply>> running = new ArrayList<>();
            for (Room wanted : List.of(room, other)) {
                running.add(threads.submit(() -> {
                    start.await();
                    return book(person, wanted, day(3), "11:00", "12:00", "At once");
                }));
            }
            for (Future<Reply> one : running) {
                replies.add(one.get());
            }
        } finally {
            threads.shutdownNow();
        }

        assertThat(replies).filteredOn(Reply::ok).hasSize(1);
        assertThat(bookingsIn(room) + bookingsIn(other)).isEqualTo(3);
    }
}
