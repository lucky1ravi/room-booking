import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { MyBookingsPage } from "./MyBookingsPage";

const BOOKING = { id: 7, day: "2026-12-26", start: "09:00", end: "10:00", room: "Neem", title: "Design review" };

function open(answer: (path: string) => unknown) {
  vi.stubGlobal(
    "fetch",
    vi.fn((path: string) => Promise.resolve(new Response(JSON.stringify(answer(path))))),
  );
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MyBookingsPage />
    </QueryClientProvider>,
  );
}

describe("my bookings", () => {
  it("cancels a booking, and then shows it as cancelled", async () => {
    let reason: string | null = null;
    open((path) => {
      if (path === "/api/bookings/7/cancel") {
        reason = "owner";
        return { message: "Design review is cancelled." };
      }
      const bookings = [{ ...BOOKING, cancelReason: reason, started: false }];
      return { today: "2026-12-25", toCome: reason ? 0 : 1, bookings };
    });
    await userEvent.setup().click(await screen.findByRole("button", { name: "Cancel Design review" }));
    expect(await screen.findByText("Cancelled by you")).toBeDefined();
    expect(screen.getByRole("status").textContent).toBe("Design review is cancelled.");
    expect(screen.getByText(/0 of 3 bookings still to come/)).toBeDefined();
    expect(screen.queryByRole("button", { name: "Cancel Design review" })).toBeNull();
  });

  it("says when there are none", async () => {
    open(() => ({ today: "2026-12-25", toCome: 0, bookings: [] }));
    expect(await screen.findByRole("heading", { name: "You have no bookings" })).toBeDefined();
  });
});
