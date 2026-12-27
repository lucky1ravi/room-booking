import type { Booking, Room } from "../../api/types";
import { Button } from "../../components/Button";
import { CancelButton, type Cancel } from "../bookings/cancel";
import { clockTime, minutes } from "./days";
import { ScreenTag } from "./ScreenTag";

/** Rooms are booked between 08:00 and 20:00, in minutes after midnight. */
export const OPENS = 8 * 60;
export const CLOSES = 20 * 60;

/** The free times from then on, between the bookings, which come earliest first. */
function freeTimes(bookings: Booking[], from: number) {
  const free: { start: number; end: number }[] = [];
  for (const booking of bookings) {
    if (minutes(booking.start) > from) {
      free.push({ start: from, end: minutes(booking.start) });
    }
    from = Math.max(from, minutes(booking.end));
  }
  if (from < CLOSES) {
    free.push({ start: from, end: CLOSES });
  }
  return free;
}

/** Where a time sits on the room's bar, in percent. */
const share = (time: number) => ((time - OPENS) / (CLOSES - OPENS)) * 100;

interface Props {
  room: Room;
  /** The first time of the day that can still be booked: later than 08:00 only today. */
  from: number;
  onBook: () => void;
  /** Given to the office manager, who may cancel any booking. */
  cancel?: Cancel;
}

export function RoomCard({ room, from, onBook, cancel }: Props) {
  const free = freeTimes(room.bookings, from);
  const rows = [
    ...room.bookings.map((booking) => ({
      start: minutes(booking.start),
      row: (
        <li key={booking.id} className="flex flex-wrap gap-x-4 border-t border-line py-2">
          <span className="w-full font-semibold md:w-28">
            {booking.start}–{booking.end}
          </span>
          <span className="min-w-0 flex-1 basis-48 wrap-anywhere">
            <strong>{booking.title}</strong>
            <br />
            <span className="text-sm text-soft">
              Booked by {booking.bookedBy}
              {booking.mine && " (you)"}
            </span>
          </span>
          {cancel && (
            <CancelButton id={booking.id} title={booking.title} started={booking.started} cancel={cancel} />
          )}
        </li>
      ),
    })),
    ...free.map((time) => ({
      start: time.start,
      row: (
        <li key={`free-${time.start}`} className="flex flex-wrap gap-x-4 border-t border-line py-2 text-brand">
          <span className="w-full font-semibold md:w-28">
            {clockTime(time.start)}–{clockTime(time.end)}
          </span>
          <span>Free</span>
        </li>
      ),
    })),
  ].sort((a, b) => a.start - b.start);
  return (
    <section aria-label={room.name} className="mt-4 rounded-md border border-line bg-white p-4">
      {/* A long name without spaces breaks, also in the button. */}
      <div className="flex flex-wrap items-center justify-between gap-2 wrap-anywhere">
        <div className="min-w-0">
          <h2 className="text-lg font-semibold">{room.name}</h2>
          <p className="text-sm text-soft">
            For {room.size} {room.size === 1 ? "person" : "people"} {room.screen && <ScreenTag />}
          </p>
        </div>
        {free.length > 0 ? (
          <Button type="button" onClick={onBook}>
            Book {room.name}
          </Button>
        ) : (
          <span className="rounded bg-tint px-2 text-sm font-semibold text-danger">No free time left</span>
        )}
      </div>
      <div aria-hidden="true" className="relative mt-3 h-4 overflow-hidden rounded border border-brand/30 bg-tint">
        {from > OPENS && (
          <i
            className="absolute inset-y-0 left-0 bg-[repeating-linear-gradient(45deg,#cdd4d1_0_4px,#e9edeb_4px_8px)]"
            style={{ width: `${share(from)}%` }}
          />
        )}
        {room.bookings.map((booking) => (
          <i
            key={booking.id}
            className="absolute inset-y-0 border-r-2 border-white bg-brand"
            style={{
              left: `${share(minutes(booking.start))}%`,
              width: `${share(minutes(booking.end)) - share(minutes(booking.start))}%`,
            }}
          />
        ))}
      </div>
      <div aria-hidden="true" className="flex justify-between text-sm text-soft">
        <span>08:00</span>
        <span>12:00</span>
        <span>16:00</span>
        <span>20:00</span>
      </div>
      <ul className="mt-2">
        {from > OPENS && (
          <li className="flex flex-wrap gap-x-4 border-t border-line py-2 text-sm text-soft">
            <span className="w-full font-semibold md:w-28">Before {clockTime(from)}</span>
            <span>Already started, can't be booked</span>
          </li>
        )}
        {rows.map((row) => row.row)}
      </ul>
    </section>
  );
}
