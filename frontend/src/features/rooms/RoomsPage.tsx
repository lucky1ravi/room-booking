import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { get } from "../../api/client";
import type { Day, Room } from "../../api/types";
import { Button } from "../../components/Button";
import { dayName, daysFrom } from "./days";

/** The day in the page's address, such as /?day=2026-12-26, or today. */
function dayInAddress(): string {
  const day = new URLSearchParams(window.location.search).get("day") ?? "";
  return /^\d{4}-\d{2}-\d{2}$/.test(day) ? day : "today";
}

function RoomCard({ room }: { room: Room }) {
  return (
    <section aria-label={room.name} className="mt-4 rounded-md border border-line bg-white p-4">
      <h2 className="text-lg font-semibold">{room.name}</h2>
      <p className="text-sm text-soft">
        For {room.size} {room.size === 1 ? "person" : "people"}
      </p>
      <div aria-hidden="true" className="mt-3 h-4 rounded border border-brand/30 bg-tint" />
      <div aria-hidden="true" className="flex justify-between text-sm text-soft">
        <span>08:00</span>
        <span>12:00</span>
        <span>16:00</span>
        <span>20:00</span>
      </div>
      <ul className="mt-2">
        <li className="flex gap-4 border-t border-line py-2 text-brand">
          <span className="w-28 font-semibold">08:00–20:00</span>
          <span>Free</span>
        </li>
      </ul>
    </section>
  );
}

export function RoomsPage() {
  const [picked, setPicked] = useState(dayInAddress);
  // Kept while another day loads or fails, so that a day can still be picked.
  const [calendar, setCalendar] = useState<{ today: string; lastDay: string }>();
  const day = useQuery({
    queryKey: ["day", picked],
    queryFn: async () => {
      const found = await get<Day>(`/api/days/${picked}`);
      setCalendar({ today: found.today, lastDay: found.lastDay });
      // An old address may name a day that can't be picked any more.
      if (found.day < found.today || found.day > found.lastDay) {
        setPicked("today");
      }
      return found;
    },
    retry: false,
    // Nothing old is shown for a day, and a lost connection is an error, not a long wait.
    gcTime: 0,
    networkMode: "always",
  });
  const pick = (next: string) => {
    window.history.replaceState(null, "", `/?day=${next}`);
    setPicked(next);
  };
  const shown = picked === "today" ? calendar?.today : picked;
  // After a failure nothing is shown as free, also when an earlier answer is still there.
  const found = day.isError ? undefined : day.data;
  return (
    <>
      <h1 className="text-2xl font-semibold">Rooms</h1>
      <p className="text-sm text-soft">
        All times are India time (IST).
        {found && ` It is now ${found.now} on ${dayName(found.today)}.`}
      </p>
      {calendar && (
        <div className="mt-3 max-w-xs space-y-1">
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
      {found?.rooms.map((room) => <RoomCard key={room.id} room={room} />)}
      {found?.rooms.length === 0 && (
        <div className="mt-4 rounded-md border border-line bg-white p-4">
          <h2 className="text-lg font-semibold">No rooms yet</h2>
          <p className="text-sm text-soft">The office manager adds rooms. They will show here.</p>
        </div>
      )}
    </>
  );
}
