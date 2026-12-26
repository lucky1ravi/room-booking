package com.wissen.product.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

/** REQ-14: cancel your own booking. */
class CancelOwnTest extends RoomBookingApi {

    @Test
    void req_14_a_a_cancelled_booking_is_marked_and_the_time_is_free() throws Exception {
        Person owner = person();
        Person other = person();
        Room room = room();
        long booking = booked(owner, room, day(1), "09:00", "10:00", "Mine");
        assertThat(markedCancelled(myBookings(owner).get(0))).as("not marked before").isFalse();

        Reply reply = cancel(owner.session(), booking);

        assertThat(reply.ok()).as(reply.body()).isTrue();
        assertThat(cancelReason(booking)).isEqualTo("owner");
        assertThat(myBookings(owner)).singleElement()
                .satisfies(shown -> assertThat(markedCancelled(shown)).isTrue());
        booked(other, room, day(1), "09:00", "10:00", "Now mine");
    }

    @Test
    void req_14_b_a_started_booking_stays() throws Exception {
        Person owner = person();
        Room room = room();
        long booking = stored(owner, room, now().minusMinutes(30), now().plusMinutes(60), "Going on");

        Reply reply = cancel(owner.session(), booking);

        assertRefused(reply, 409, "");
        assertThat(isCancelled(booking)).isFalse();
    }

    @Test
    void req_14_c_another_persons_booking_cannot_be_cancelled() throws Exception {
        Person owner = person();
        Person other = person();
        Room room = room();
        long booking = booked(owner, room, day(2), "09:00", "10:00", "Theirs");

        Reply reply = cancel(other.session(), booking);

        assertThat(reply.status()).as(reply.body()).isEqualTo(403);
        assertThat(isCancelled(booking)).isFalse();
    }

    @Test
    void req_14_d_cancelling_again_changes_nothing_and_says_it_is_cancelled() throws Exception {
        Person owner = person();
        Room room = room();
        long booking = booked(owner, room, day(2), "09:00", "10:00", "Once");
        assertThat(cancel(manager(), booking).ok()).isTrue();
        OffsetDateTime first = cancelledAt(booking);

        Reply again = cancel(owner.session(), booking);

        assertThat(again.body().toLowerCase()).contains("cancel");
        assertThat(cancelledAt(booking)).isEqualTo(first);
        assertThat(cancelReason(booking)).isEqualTo("manager");
    }

    private OffsetDateTime cancelledAt(long booking) {
        return database.sql("SELECT cancelled_at FROM booking WHERE id = :id")
                .param("id", booking)
                .query((row, n) -> row.getObject(1, OffsetDateTime.class))
                .single();
    }
}
