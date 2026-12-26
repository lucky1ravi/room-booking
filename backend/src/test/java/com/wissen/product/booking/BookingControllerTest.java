package com.wissen.product.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.wissen.product.account.Account;
import com.wissen.product.account.Role;
import com.wissen.product.auth.SignedInUser;
import com.wissen.product.support.ApiTest;
import com.wissen.product.web.AppException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

class BookingControllerTest extends ApiTest {

    private static final LocalDate DAY = LocalDate.parse("2030-03-04");
    /** 10:15 in India on the Friday before DAY. A test may move it, and it is put back. */
    private static final Instant NOW = Instant.parse("2030-03-01T04:45:00Z");
    private static final SetClock CLOCK = new SetClock();

    private static class SetClock extends Clock {

        private volatile Instant now = NOW;

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(now, zone);
        }
    }

    @TestConfiguration
    static class TheTime {

        @Bean
        @Primary
        Clock setClock() {
            return CLOCK;
        }
    }

    @AfterEach
    void putTheClockBack() {
        CLOCK.now = NOW;
    }

    @Autowired
    private BookingController bookings;

    @Autowired
    private MyBookingsController mine;

    private long room() {
        return database.sql("INSERT INTO room (name, size) VALUES (:name, 4) RETURNING id")
                .param("name", "Room " + UUID.randomUUID())
                .query(Long.class)
                .single();
    }

    private SignedInUser staff() {
        Account account = person(Role.STAFF);
        return new SignedInUser(account.id(), Role.STAFF, 1);
    }

    private static BookingController.NewBooking wanted(long room) {
        return new BookingController.NewBooking(room, DAY, LocalTime.of(10, 0), LocalTime.of(11, 0), "Plan");
    }

    private long saved(long room) {
        return database.sql("SELECT count(*) FROM booking WHERE room_id = :room")
                .param("room", room)
                .query(Long.class)
                .single();
    }

    @Test
    void aBookingCanBeCancelledUntilTheMomentItStarts() {
        SignedInUser person = staff();
        long booking = bookings.book(wanted(room()), person).id();
        CLOCK.now = Instant.parse("2030-03-04T04:30:00Z"); // 10:00 in India on DAY

        assertThatThrownBy(() -> mine.cancel(booking, person))
                .isInstanceOf(AppException.class)
                .hasMessage("Plan has already started, so it can't be cancelled.");
        assertThat(mine.mine(person).bookings()).singleElement()
                .satisfies(shown -> assertThat(shown.started()).isTrue());

        CLOCK.now = CLOCK.now.minusSeconds(1);
        assertThat(mine.cancel(booking, person).message()).startsWith("Plan is cancelled.");
    }

    @Test
    void anEndedBookingStopsCountingAndLeavesTheListTheNextDay() {
        SignedInUser person = staff();
        bookings.book(wanted(room()), person);
        CLOCK.now = Instant.parse("2030-03-04T05:30:00Z"); // 11:00 in India, when it ends

        assertThat(mine.mine(person).toCome()).isZero();
        assertThat(mine.mine(person).bookings()).hasSize(1);

        CLOCK.now = Instant.parse("2030-03-04T18:30:00Z"); // midnight in India
        assertThat(mine.mine(person).bookings()).isEmpty();
    }

    @Test
    void ofTwentyCallsAtTheSameMomentExactlyOneIsBookedFiftyTimesOver() throws Exception {
        List<SignedInUser> people = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            people.add(staff());
        }
        ExecutorService threads = Executors.newFixedThreadPool(20);
        try {
            for (int round = 0; round < 50; round++) {
                long room = room();
                CyclicBarrier together = new CyclicBarrier(20);
                List<Future<Boolean>> calls = new ArrayList<>();
                for (SignedInUser person : people) {
                    calls.add(threads.submit(() -> {
                        together.await(30, TimeUnit.SECONDS);
                        try {
                            bookings.book(wanted(room), person);
                            return true;
                        } catch (AppException refused) {
                            assertThat(refused.getMessage()).startsWith("That time is taken");
                            return false;
                        }
                    }));
                }
                int booked = 0;
                for (Future<Boolean> call : calls) {
                    booked += call.get() ? 1 : 0;
                }
                assertThat(booked).isEqualTo(1);
                assertThat(saved(room)).isEqualTo(1);
                // So that no winner reaches the limit of 3 bookings in a later round.
                database.sql("UPDATE booking SET cancelled_at = now(), cancel_reason = 'owner' WHERE room_id = :room")
                        .param("room", room)
                        .update();
            }
        } finally {
            threads.shutdownNow();
        }
    }

    /** The session check ran before the switch-off; the check under the lock still refuses. */
    @Test
    void aSwitchedOffAccountCannotBookEvenPastTheSessionCheck() {
        long room = room();
        SignedInUser person = staff();
        database.sql("UPDATE app_user SET switched_off_at = now() WHERE id = :id").param("id", person.id()).update();

        assertThatThrownBy(() -> bookings.book(wanted(room), person))
                .hasMessage("This account is switched off. Nothing was booked.");
        assertThat(saved(room)).isZero();
    }

    @Test
    void theSameBookingAgainIsAnsweredWithTheOneThatIsThere() {
        long room = room();
        SignedInUser person = staff();

        long first = bookings.book(wanted(room), person).id();

        assertThat(bookings.book(wanted(room), person).id()).isEqualTo(first);
        assertThat(saved(room)).isEqualTo(1);
    }

    @Test
    void aRemovedRoomIsNamedInTheRefusal() {
        long room = room();
        database.sql("UPDATE room SET name = :name, removed_at = now() WHERE id = :id")
                .param("name", "Gone " + room)
                .param("id", room)
                .update();

        assertThatThrownBy(() -> bookings.book(wanted(room), staff()))
                .hasMessage("Gone " + room + " was removed by the office manager.");
    }

    @Test
    void aRefusalByTheDatabasesOwnGuardReadsAsTaken() throws Exception {
        long room = room();
        SignedInUser person = staff();
        // Saved without the lock and not yet committed: the app's own look can't see it.
        try (Connection other = DriverManager.getConnection(
                "jdbc:postgresql://localhost:" + databasePort() + "/postgres", "postgres", "postgres");
                Statement insert = other.createStatement()) {
            other.setAutoCommit(false);
            insert.execute("INSERT INTO booking (room_id, user_id, title, starts_at, ends_at) VALUES (" + room + ", "
                    + staff().id() + ", 'Other', '2030-03-04 10:30+05:30', '2030-03-04 11:30+05:30')");

            CompletableFuture<BookingController.Booked> call =
                    CompletableFuture.supplyAsync(() -> bookings.book(wanted(room), person));
            waitUntilACallWaits();
            other.commit();

            assertThatThrownBy(() -> call.get(30, TimeUnit.SECONDS))
                    .cause()
                    .isInstanceOf(AppException.class)
                    .hasMessage("That time is taken.");
        }
        assertThat(saved(room)).isEqualTo(1);
    }

    private static BookingController.NewBooking at(long room, String day, String start, String end) {
        return new BookingController.NewBooking(room, LocalDate.parse(day), LocalTime.parse(start),
                LocalTime.parse(end), "Plan");
    }

    @Test
    void atQuarterPastTenATenOClockStartIsRefusedAndHalfPastIsBooked() {
        long room = room();
        SignedInUser person = staff();

        assertThatThrownBy(() -> bookings.book(at(room, "2030-03-01", "10:00", "11:00"), person))
                .hasMessage("10:00 today has already started. Pick 10:30 or later.");
        bookings.book(at(room, "2030-03-01", "10:30", "11:00"), person);

        assertThat(saved(room)).isEqualTo(1);
    }

    @Test
    void theLastDayIsTheFourteenthAndNoDayBeforeToday() {
        long room = room();
        SignedInUser person = staff();

        for (String day : new String[] {"2030-02-28", "2030-03-16"}) {
            assertThatThrownBy(() -> bookings.book(at(room, day, "11:00", "12:00"), person))
                    .hasMessage("You can book today and the next 14 days, up to Fri 15 Mar.");
        }
        bookings.book(at(room, "2030-03-15", "11:00", "12:00"), person);

        assertThat(saved(room)).isEqualTo(1);
    }

    @Test
    void theTimeIsReadAfterTheLocks() throws Exception {
        long room = room();
        SignedInUser person = staff();
        try (Connection other = DriverManager.getConnection(
                "jdbc:postgresql://localhost:" + databasePort() + "/postgres", "postgres", "postgres");
                Statement lock = other.createStatement()) {
            other.setAutoCommit(false);
            lock.execute("SELECT id FROM room WHERE id = " + room + " FOR UPDATE");

            // 10:30 is still to come when the call is made.
            CompletableFuture<BookingController.Booked> call = CompletableFuture.supplyAsync(
                    () -> bookings.book(at(room, "2030-03-01", "10:30", "11:00"), person));
            waitUntilACallWaits();
            CLOCK.now = NOW.plusSeconds(15 * 60);
            other.commit();

            assertThatThrownBy(() -> call.get(30, TimeUnit.SECONDS))
                    .cause()
                    .hasMessage("10:30 today has already started. Pick 11:00 or later.");
        }
        assertThat(saved(room)).isZero();
    }

    @Test
    void theFirstOpenStartIsTheNextHalfHourWithinTheOpeningHours() {
        assertThat(BookingController.firstOpenStart(LocalTime.parse("00:10"))).hasToString("08:00");
        assertThat(BookingController.firstOpenStart(LocalTime.parse("08:00"))).hasToString("08:30");
        assertThat(BookingController.firstOpenStart(LocalTime.parse("09:59:59"))).hasToString("10:00");
        assertThat(BookingController.firstOpenStart(LocalTime.parse("23:45"))).hasToString("20:00");
    }

    private void waitUntilACallWaits() throws InterruptedException, SQLException {
        long giveUp = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        try (Connection owner = DriverManager.getConnection(
                "jdbc:postgresql://localhost:" + databasePort() + "/postgres", "postgres", "postgres");
                Statement look = owner.createStatement()) {
            while (System.nanoTime() < giveUp) {
                try (var found = look.executeQuery("SELECT count(*) FROM pg_locks WHERE NOT granted")) {
                    found.next();
                    if (found.getInt(1) > 0) {
                        return;
                    }
                }
                Thread.sleep(20);
            }
        }
        throw new AssertionError("The call never waited for the other booking.");
    }
}
