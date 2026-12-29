import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef, useState, type FormEvent, type SelectHTMLAttributes } from "react";
import { ApiError, post } from "../../api/client";
import type { Room } from "../../api/types";
import { Button } from "../../components/Button";
import { Field } from "../../components/Field";
import { Problem } from "../../components/Problem";
import { clockTime, dayName, daysFrom, minutes } from "./days";
import { CLOSES, OPENS } from "./RoomCard";

const STEP = 30;
const LIMIT_REACHED = "You already have 3 bookings to come. Cancel one in My bookings to book another.";

/** What was booked, to say so on the screen. */
export interface Made {
  room: string;
  day: string;
  start: string;
  end: string;
  title: string;
}

interface Props {
  rooms: Room[];
  room: number;
  day: string;
  calendar: { today: string; lastDay: string };
  /** Today's first start that hasn't passed, by the server's time, never the device's. */
  firstStart: string;
  /** How many bookings of my own are still to come. */
  toCome: number;
  /** The longest booking that this person may make. */
  longestHours: number;
  onBooked: (made: Made) => void;
  onClose: () => void;
}

/** Only a refusal tells that nothing was saved. After any other failure it may have been. */
function problem(error: Error | null): Error | null {
  if (!error) {
    return null;
  }
  if (error instanceof ApiError && (error.status === 400 || error.status === 409)) {
    return new Error(`${error.message} Nothing was booked.`);
  }
  const why = error instanceof ApiError && error.status === 0 ? "The connection was lost" : "Something went wrong";
  return new Error(`${why}, so we can't say that this is booked. Check My bookings, then try again.`);
}

/** The start that the form opens with: 09:00, or today's first open one, and past what is booked. */
function suggestedStart(room: Room | undefined, today: boolean, open: number): number {
  let start = today ? open : OPENS + 60;
  const taken = () =>
    room?.bookings.some((b) => minutes(b.start) < start + STEP && minutes(b.end) > start);
  while (start < CLOSES - STEP && taken()) {
    start += STEP;
  }
  return start;
}

function Choice({
  label,
  name,
  children,
  ...select
}: SelectHTMLAttributes<HTMLSelectElement> & { label: string; name: string }) {
  return (
    <div className="space-y-1">
      <label htmlFor={`booking-${name}`} className="block font-medium">
        {label}
      </label>
      <select id={`booking-${name}`} name={name} {...select}>
        {children}
      </select>
    </div>
  );
}

function times(first: number, last: number) {
  const all = [];
  for (let time = first; time <= last; time += STEP) {
    all.push(<option key={time}>{clockTime(time)}</option>);
  }
  return all;
}

export function BookingDialog({ rooms, room, day, calendar, firstStart, toCome, longestHours, onBooked, onClose }: Props) {
  const [pickedDay, setPickedDay] = useState(day);
  const open = minutes(firstStart);
  // Today is left out once its last start has passed.
  const days = daysFrom(calendar.today, calendar.lastDay).filter(
    (one) => one !== calendar.today || open < CLOSES,
  );
  const bookingDay = days.includes(pickedDay) ? pickedDay : (days[0] ?? pickedDay);
  const from = bookingDay === calendar.today ? open : OPENS;
  const dialog = useRef<HTMLDialogElement>(null);
  useEffect(() => dialog.current?.showModal(), []);
  const queries = useQueryClient();
  // Stays picked and listed also when the day is loaded again without it, so that it is never
  // swapped for another room unnoticed.
  const [pickedRoom, setPickedRoom] = useState(() => rooms.find((one) => one.id === room));
  const listed =
    !pickedRoom || rooms.some((one) => one.id === pickedRoom.id) ? rooms : [...rooms, pickedRoom];
  const book = useMutation({
    mutationFn: (wanted: Made & { roomId: number }) =>
      post("/api/bookings", {
        room: wanted.roomId,
        day: wanted.day,
        start: wanted.start,
        end: wanted.end,
        title: wanted.title,
      }),
    onSuccess: (_answer, { room, day, start, end, title }) =>
      onBooked({ room, day, start, end, title }),
    // Loads the day again: it may show what is in the way, or that the booking is there.
    // Not waited for, so that a slow connection doesn't hold back the answer.
    onSettled: () => {
      void queries.invalidateQueries({ queryKey: ["day"] });
      void queries.invalidateQueries({ queryKey: ["my-bookings"] });
    },
    networkMode: "always",
  });
  // Only before a try: after one, its answer counts, and a lost booking can be sent again.
  const full = book.isIdle && toCome >= 3;
  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const roomId = Number(form.get("room"));
    book.mutate({
      roomId,
      room: listed.find((one) => one.id === roomId)?.name ?? "",
      day: String(form.get("day")),
      start: String(form.get("start")),
      end: String(form.get("end")),
      title: String(form.get("title")).trim(),
    });
  };
  const start = suggestedStart(
    rooms.find((one) => one.id === room),
    day === calendar.today,
    open,
  );
  return (
    <dialog
      ref={dialog}
      aria-labelledby="booking-heading"
      onClose={onClose}
      // The answer of a running call must not get lost.
      onCancel={(event) => book.isPending && event.preventDefault()}
      className="m-auto w-[calc(100%-1.5rem)] max-w-md rounded-md bg-white p-5 text-ink backdrop:bg-ink/55"
    >
      {/* The server says what is wrong, so the browser's own checks are off. */}
      <form noValidate onSubmit={submit} className="grid gap-3">
        <h2 id="booking-heading" className="text-lg font-semibold">
          Book a room
        </h2>
        <Problem error={full ? new Error(LIMIT_REACHED) : problem(book.error)} />
        <Choice
          label="Room"
          name="room"
          value={pickedRoom?.id}
          onChange={(event) =>
            setPickedRoom(rooms.find((one) => one.id === Number(event.target.value)))
          }
        >
          {listed.map((one) => (
            <option key={one.id} value={one.id}>
              {one.name}
            </option>
          ))}
        </Choice>
        <Choice
          label="Booking day"
          name="day"
          value={bookingDay}
          onChange={(event) => setPickedDay(event.target.value)}
        >
          {days.map((one) => (
            <option key={one} value={one}>
              {one === calendar.today ? `Today, ${dayName(one)}` : dayName(one)}
            </option>
          ))}
        </Choice>
        <div className="grid grid-cols-2 gap-3">
          <Choice label="Start" name="start" defaultValue={clockTime(start)}>
            {times(from, CLOSES - STEP)}
          </Choice>
          <Choice label="End" name="end" defaultValue={clockTime(Math.min(start + 60, CLOSES))}>
            {times(from + STEP, CLOSES)}
          </Choice>
        </div>
        <Field label="Title" name="title" autoComplete="off" />
        <p className="text-sm text-soft">
          At most {longestHours} hours.{!full && ` You have ${toCome} of 3 bookings to come.`} India time (IST).
        </p>
        <p className="text-sm text-soft">Your name and title also show in Bench Tracker.</p>
        <div className="flex flex-wrap gap-2">
          <Button type="submit" disabled={full || book.isPending}>
            Book room
          </Button>
          <button
            type="button"
            onClick={onClose}
            disabled={book.isPending}
            className="rounded border border-brand bg-white px-4 py-2 font-medium text-brand disabled:opacity-60"
          >
            Close
          </button>
        </div>
      </form>
    </dialog>
  );
}
