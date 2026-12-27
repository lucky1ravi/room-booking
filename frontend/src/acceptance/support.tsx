import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactElement } from "react";
import { vi } from "vitest";

/** A made-up day, as the server answers it. The dates are fixed, so no clock is involved. */
export const neem = { id: 1, name: "Neem", size: 4, screen: false, bookings: [] };
export const tulsi = {
  id: 2,
  name: "Tulsi",
  size: 8,
  screen: true,
  bookings: [
    { id: 7, start: "12:00", end: "13:00", title: "Demo", bookedBy: "Arjun", mine: false, started: false },
  ],
};

export function aDay(change: Record<string, unknown> = {}) {
  return {
    day: "2026-12-25",
    today: "2026-12-25",
    lastDay: "2027-01-08",
    now: "07:15",
    firstStart: "08:00",
    toCome: 0,
    rooms: [neem, tulsi],
    ...change,
  };
}

export const ok = (body: unknown) => Promise.resolve(new Response(JSON.stringify(body)));
export const refused = (status: number, detail: string) =>
  Promise.resolve(new Response(JSON.stringify({ detail }), { status }));
export const offline = () => Promise.reject<Response>(new TypeError("offline"));

export function server(answer: (path: string, init?: RequestInit) => Promise<Response>) {
  vi.stubGlobal("fetch", vi.fn(answer));
}

export function show(page: ReactElement) {
  // The test browser has no dialogs of its own.
  HTMLDialogElement.prototype.showModal = function () {
    this.open = true;
  };
  return render(<QueryClientProvider client={new QueryClient()}>{page}</QueryClientProvider>);
}

export const room = (name: string) => screen.queryByRole("region", { name });

/** A room's entry under Manage rooms. */
export const listed = (name: string) =>
  screen.getAllByRole("listitem").find((item) => item.textContent?.includes(name))!;

export const tickBox = () =>
  screen.findByRole<HTMLInputElement>("checkbox", { name: "Only rooms with a screen" });

export async function tick() {
  await userEvent.click(await tickBox());
}
