import { useQuery } from "@tanstack/react-query";
import { get } from "../../api/client";
import type { MyBooking, MyBookings } from "../../api/types";
import { Button } from "../../components/Button";
import { dayName } from "../rooms/days";
import { CancelAnswer, CancelButton, useCancel } from "./cancel";

const WHY: Record<NonNullable<MyBooking["cancelReason"]>, string> = {
  owner: "Cancelled by you",
  manager: "Cancelled by the office manager",
  room_removed: "Cancelled: the room was removed",
  account_off: "Cancelled: the account was switched off",
};

export function MyBookingsPage() {
  const cancel = useCancel();
  const mine = useQuery({
    queryKey: ["my-bookings"],
    queryFn: () => get<MyBookings>("/api/my-bookings"),
    retry: false,
    gcTime: 0,
    networkMode: "always",
  });
  const found = mine.isError ? undefined : mine.data;
  return (
    <>
      <h1 className="text-2xl font-semibold">My bookings</h1>
      <p className="text-sm text-soft">
        {found && `${found.toCome} of 3 bookings still to come. `}
        Times are India time (IST). You can cancel until a booking starts.
      </p>
      <CancelAnswer cancel={cancel} />
      {mine.isPending && <p className="mt-4">Loading…</p>}
      {mine.isError && (
        <div className="mt-4 space-y-3">
          <p role="alert" className="text-danger">
            <strong>Your bookings could not be loaded.</strong>
            <br />
            Check your connection.
          </p>
          <Button type="button" onClick={() => mine.refetch()}>
            Try again
          </Button>
        </div>
      )}
      {found && found.bookings.length > 0 && (
        <ul className="mt-4 divide-y divide-line rounded-md border border-line bg-white px-4">
          {found.bookings.map((booking) => (
            <li key={booking.id} className="flex flex-wrap gap-x-4 gap-y-1 py-2">
              <span className="w-full font-semibold md:w-28">
                {booking.day === found.today && (
                  <>
                    Today
                    <br />
                  </>
                )}
                {dayName(booking.day)}
                <br />
                {booking.start}–{booking.end}
              </span>
              <span className="min-w-0 flex-1 basis-48 wrap-anywhere">
                <strong className={booking.cancelReason ? "text-soft line-through" : ""}>{booking.title}</strong>
                <br />
                <span className="text-sm text-soft">{booking.room}</span>
                {booking.cancelReason && (
                  <>
                    <br />
                    <span className="rounded bg-tint px-2 text-sm font-semibold text-danger">
                      {WHY[booking.cancelReason]}
                    </span>
                  </>
                )}
              </span>
              {!booking.cancelReason && (
                <CancelButton id={booking.id} title={booking.title} started={booking.started} cancel={cancel} />
              )}
            </li>
          ))}
        </ul>
      )}
      {found?.bookings.length === 0 && (
        <div className="mt-4 rounded-md border border-line bg-white p-4">
          <h2 className="text-lg font-semibold">You have no bookings</h2>
          <p className="text-sm text-soft">Bookings for today and later days show here.</p>
          <a href="/" className="text-brand underline">
            See free rooms
          </a>
        </div>
      )}
    </>
  );
}
