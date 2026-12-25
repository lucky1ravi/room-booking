import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef, type FormEvent, type SelectHTMLAttributes } from "react";
import { ApiError, post } from "../../api/client";
import type { Room } from "../../api/types";
import { Button } from "../../components/Button";
import { Field } from "../../components/Field";
import { Problem } from "../../components/Problem";
import { clockTime, dayName, daysFrom, minutes } from "./days";
import { CLOSES, OPENS } from "./RoomCard";

const STEP = 30;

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
  /** The server's time now, never the device's. */
  now: string;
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
  return new Error(`${why}, so we can't say that this is booked. Check the day's bookings, then try again.`);
}

/** The start that the form opens with: 09:00, or later today, and past what is booked. */
function firstStart(room: Room | undefined, today: boolean, now: string): number {
  let start = today ? Math.max(OPENS, (Math.floor(minutes(now) / STEP) + 1) * STEP) : OPENS + 60;
  start = Math.min(start, CLOSES - STEP);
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

export function BookingDialog({ rooms, room, day, calendar, now, onBooked, onClose }: Props) {
  const dialog = useRef<HTMLDialogElement>(null);
  useEffect(() => dialog.current?.showModal(), []);
  const queries = useQueryClient();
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
    },
    networkMode: "always",
  });
  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const roomId = Number(form.get("room"));
    book.mutate({
      roomId,
      room: rooms.find((one) => one.id === roomId)?.name ?? "",
      day: String(form.get("day")),
      start: String(form.get("start")),
      end: String(form.get("end")),
      title: String(form.get("title")).trim(),
    });
  };
  const start = firstStart(
    rooms.find((one) => one.id === room),
    day === calendar.today,
    now,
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
        <Problem error={problem(book.error)} />
        <Choice label="Room" name="room" defaultValue={room}>
          {rooms.map((one) => (
            <option key={one.id} value={one.id}>
              {one.name}
            </option>
          ))}
        </Choice>
        <Choice label="Booking day" name="day" defaultValue={day}>
          {daysFrom(calendar.today, calendar.lastDay).map((one) => (
            <option key={one} value={one}>
              {one === calendar.today ? `Today, ${dayName(one)}` : dayName(one)}
            </option>
          ))}
        </Choice>
        <div className="grid grid-cols-2 gap-3">
          <Choice label="Start" name="start" defaultValue={clockTime(start)}>
            {times(OPENS, CLOSES - STEP)}
          </Choice>
          <Choice label="End" name="end" defaultValue={clockTime(Math.min(start + 60, CLOSES))}>
            {times(OPENS + STEP, CLOSES)}
          </Choice>
        </div>
        <Field label="Title" name="title" autoComplete="off" />
        <p className="text-sm text-soft">All times are India time (IST).</p>
        <div className="flex flex-wrap gap-2">
          <Button type="submit" disabled={book.isPending}>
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
