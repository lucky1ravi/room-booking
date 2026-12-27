import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it } from "vitest";
import { RoomsPage } from "../features/rooms/RoomsPage";
import { aDay, ok, room, server, show, tick, tickBox } from "./support";

describe("how long the tick lasts", () => {
  afterEach(() => window.history.replaceState(null, "", "/"));

  it("[REQ-6.a] the tick stays when another day is picked", async () => {
    const paths: string[] = [];
    server((path) => {
      paths.push(path);
      return ok(path.endsWith("today") ? aDay() : aDay({ day: "2026-12-26" }));
    });
    show(<RoomsPage />);
    await screen.findByRole("region", { name: "Neem" });
    await tick();

    await userEvent.selectOptions(screen.getByLabelText("Day"), "2026-12-26");

    await screen.findByRole("region", { name: "Tulsi" });
    expect(paths).toContain("/api/days/2026-12-26");
    expect((await tickBox()).checked).toBe(true);
    expect(room("Neem")).toBeNull();
  });

  it("[REQ-6.b] the tick is off after the page is loaded again", async () => {
    server(() => ok(aDay()));
    const first = show(<RoomsPage />);
    await screen.findByRole("region", { name: "Neem" });
    await tick();
    expect(room("Neem")).toBeNull();
    // The address and the browser's storage are left as they are, as on a reload.
    first.unmount();

    show(<RoomsPage />);

    await screen.findByRole("region", { name: "Neem" });
    expect((await tickBox()).checked).toBe(false);
  });

  it("[REQ-6.c] the tick is off after leaving the Rooms screen and coming back", async () => {
    server(() => ok(aDay()));
    const queries = new QueryClient();
    const page = (rooms: boolean) => (
      <QueryClientProvider client={queries}>{rooms ? <RoomsPage /> : <p>My bookings</p>}</QueryClientProvider>
    );
    const shown = render(page(true));
    await screen.findByRole("region", { name: "Neem" });
    await tick();
    expect(room("Neem")).toBeNull();

    shown.rerender(page(false));
    shown.rerender(page(true));

    await screen.findByRole("region", { name: "Neem" });
    expect((await tickBox()).checked).toBe(false);
  });
});
