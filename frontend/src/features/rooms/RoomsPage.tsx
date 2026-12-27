import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { ApiError, get } from "../../api/client";
import type { Day } from "../../api/types";
import { Button } from "../../components/Button";
import { CancelAnswer, useCancel } from "../bookings/cancel";
import { BookingDialog, type Made } from "./BookingDialog";
import { dayName, daysFrom, minutes } from "./days";
import { OPENS, RoomCard } from "./RoomCard";

/** The day in the page's address, such as /?day=2026-12-26, or today. */
function dayInAddress(): string {
  const day = new URLSearchParams(window.location.search).get("day") ?? "";
  return /^\d{4}-\d{2}-\d{2}$/.test(day) ? day : "today";
}

export function RoomsPage({ manager = false }: { manager?: boolean }) {
  // Only for the words on the screen: the server holds each person to their limit.
  const longestHours = manager ? 3 : 2;
  const [picked, setPicked] = useState(dayInAddress);
  // Kept while another day loads or fails, so that a day can still be picked.
  const [calendar, setCalendar] = useState<{ today: string; lastDay: string }>();
  // The room that the booking dialog was opened for, and the last booking made there.
  const [booking, setBooking] = useState<number>();
  const [made, setMade] = useState<Made>();
  // Not in the address or the browser's storage: off again after a reload or leaving the screen.
  const [onlyScreen, setOnlyScreen] = useState(false);
  // What a cancel says takes the place of the last booking's message.
  const cancel = useCancel(() => setMade(undefined));
  const day = useQuery({
    queryKey: ["day", picked],
    queryFn: async () => {
      try {
        const found = await get<Day>(`/api/days/${picked}`);
        setCalendar({ today: found.today, lastDay: found.lastDay });
        return found;
      } catch (error) {
        // An old address may name a day that can't be picked any more.
        if (picked !== "today" && error instanceof ApiError && error.status === 400) {
          setPicked("today");
        }
        throw error;
      }
    },
    retry: false,
    // Nothing old is shown for a day, and a lost connection is an error, not a long wait.
    gcTime: 0,
    networkMode: "always",
  });
  const pick = (next: string) => {
    window.history.replaceState(null, "", `/?day=${next}`);
    setPicked(next);
    setMade(undefined);
    cancel.reset();
  };
  const open = (room: number) => {
    setMade(undefined);
    cancel.reset();
    setBooking(room);
    // A booking may have been made or cancelled elsewhere. The box opens without waiting for it.
    void day.refetch();
  };
  const booked = (done: Made) => {
    setBooking(undefined);
    if (done.day !== shown) {
      pick(done.day);
    }
    setMade(done);
  };
  const shown = picked === "today" ? calendar?.today : picked;
  // After a failure nothing is shown as free, also when an earlier answer is still there.
  const found = day.isError ? undefined : day.data;
  const listed = found?.rooms.filter((room) => !onlyScreen || room.screen);
  return (
    <>
      <h1 className="text-2xl font-semibold">Rooms</h1>
      <p className="text-sm text-soft">
        All times are India time (IST).
        {found && ` It is now ${found.now} on ${dayName(found.today)}.`}
      </p>
      <div className="mt-3 flex flex-wrap items-end gap-x-6 gap-y-2">
        {calendar && (
          <div className="w-full max-w-xs space-y-1">
            <label htmlFor="day" className="block font-medium">
              Day
            </label>
            <select id="day" value={shown} onChange={(event) => pick(event.target.value)}>
              {daysFrom(calendar.today, calendar.lastDay).map((option) => (
                <option key={option} value={option}>
                  {option === calendar.today ? `Today, ${dayName(option)}` : dayName(option)}
                </option>
              ))}
            </select>
          </div>
        )}
        <label className="flex min-h-11 items-center gap-2 font-medium">
          <input type="checkbox" checked={onlyScreen} onChange={(event) => setOnlyScreen(event.target.checked)} />
          Only rooms with a screen
        </label>
      </div>
      {calendar && (
        <p className="mt-2 text-sm text-soft">
          You can book today and the next 14 days, up to {dayName(calendar.lastDay)}.
          <br />
          Up to {longestHours} hours at a time, at most 3 bookings to come.
        </p>
      )}
      {made && (
        <p role="status" className="mt-3 rounded-md border border-brand/40 bg-tint px-3 py-2 wrap-anywhere">
          Booked {made.room}, {dayName(made.day)}, {made.start}–{made.end}: {made.title}
        </p>
      )}
      <CancelAnswer cancel={cancel} />
      {day.isPending && <p className="mt-4">Loading…</p>}
      {day.isError && (
        <div className="mt-4 space-y-3">
          <p role="alert" className="text-danger">
            <strong>{shown ? dayName(shown) : "The day"} could not be loaded.</strong>
            <br />
            Check your connection. We don't know which rooms are free.
          </p>
          <Button type="button" onClick={() => day.refetch()}>
            Try again
          </Button>
        </div>
      )}
      {found && listed?.map((room) => (
        <RoomCard
          key={room.id}
          room={room}
          from={found.day === found.today ? minutes(found.firstStart) : OPENS}
          onBook={() => open(room.id)}
          cancel={manager ? cancel : undefined}
        />
      ))}
      {found?.rooms.length === 0 && (
        <div className="mt-4 rounded-md border border-line bg-white p-4">
          <h2 className="text-lg font-semibold">No rooms yet</h2>
          <p className="text-sm text-soft">The office manager adds rooms. They will show here.</p>
        </div>
      )}
      {!!found?.rooms.length && listed?.length === 0 && (
        <div className="mt-4 rounded-md border border-line bg-white p-4">
          <h2 className="text-lg font-semibold">No rooms with a screen</h2>
        </div>
      )}
      {/* Stays open also when the day can't be loaded, so that its message can be read. */}
      {booking !== undefined && day.data && calendar && shown && (
        <BookingDialog
          rooms={day.data.rooms}
          room={booking}
          day={shown}
          calendar={calendar}
          firstStart={day.data.firstStart}
          toCome={day.data.toCome}
          longestHours={longestHours}
          onBooked={booked}
          onClose={() => setBooking(undefined)}
        />
      )}
    </>
  );
}
