package com.wissen.product.apps;

import static com.wissen.product.config.TimeConfig.OFFICE;

import com.wissen.product.web.AppException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Today's bookings for another app. AppKeyFilter has checked its key. */
@Slf4j
@RestController
@RequiredArgsConstructor
class TodaysBookingsController {

    static final String PATH = "/api/apps/bookings/today";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    /** Exactly what the other app is told about a booking. */
    record Booking(String room, String start, String end, String title, String bookedBy) {
    }

    record Today(List<Booking> bookings) {
    }

    private final JdbcClient database;
    private final Clock clock;
    private final CallRecord calls;

    /** The list goes out only once its entry in the call record is committed. */
    @GetMapping(PATH)
    ResponseEntity<Today> today() {
        LocalDate day = LocalDate.ofInstant(clock.instant(), OFFICE);
        List<Booking> bookings;
        try {
            bookings = bookingsOn(day);
        } catch (DataAccessException unreadable) {
            // The error's own text can quote what was read, so it isn't logged.
            log.error("Today's bookings for another app can't be read.");
            record(CallRecord.Result.FAILED);
            throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "Today's bookings can't be read.");
        }
        record(CallRecord.Result.ANSWERED);
        // The type is fixed, so that no Accept header can turn a recorded answer into a refusal.
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_JSON).body(new Today(bookings));
    }

    private void record(CallRecord.Result result) {
        try {
            calls.add(CallRecord.BENCH_TRACKER, result);
        } catch (DataAccessException unwritable) {
            log.error("A call from another app can't be recorded.");
            throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "The call can't be recorded.");
        }
    }

    /** Removed rooms and switched-off people stay: what wasn't cancelled is listed. */
    private List<Booking> bookingsOn(LocalDate day) {
        return database.sql("""
                        SELECT r.name AS room, b.starts_at, b.ends_at, b.title, p.name AS booked_by
                        FROM booking b JOIN room r ON r.id = b.room_id JOIN app_user p ON p.id = b.user_id
                        WHERE b.cancelled_at IS NULL AND b.starts_at >= :from AND b.starts_at < :to
                        ORDER BY b.starts_at, lower(r.name), b.id
                        """)
                .param("from", day.atStartOfDay(OFFICE).toOffsetDateTime())
                .param("to", day.plusDays(1).atStartOfDay(OFFICE).toOffsetDateTime())
                .query((row, number) -> new Booking(row.getString("room"),
                        time(row.getObject("starts_at", OffsetDateTime.class)),
                        time(row.getObject("ends_at", OffsetDateTime.class)),
                        row.getString("title"), row.getString("booked_by")))
                .list();
    }

    private static String time(OffsetDateTime moment) {
        return moment.atZoneSameInstant(OFFICE).format(TIME);
    }
}
