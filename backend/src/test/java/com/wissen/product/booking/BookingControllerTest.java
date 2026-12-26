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
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class BookingControllerTest extends ApiTest {

    private static final LocalDate DAY = LocalDate.parse("2030-03-04");

    @Autowired
    private BookingController bookings;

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
            }
        } finally {
            threads.shutdownNow();
        }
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
