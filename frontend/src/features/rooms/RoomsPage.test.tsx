import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeAll, describe, expect, it, vi } from "vitest";
import { RoomsPage } from "./RoomsPage";

const TODAY = {
  day: "2026-12-25",
  today: "2026-12-25",
  lastDay: "2027-01-08",
  now: "10:15",
  firstStart: "10:30",
  toCome: 0,
  rooms: [{ id: 1, name: "Neem", size: 4, bookings: [] }],
};

function open(answer: (path: string) => Promise<Response>, manager = false) {
  vi.stubGlobal("fetch", vi.fn(answer));
  render(
    <QueryClientProvider client={new QueryClient()}>
      <RoomsPage manager={manager} />
    </QueryClientProvider>,
  );
}

const ok = (body: unknown) => Promise.resolve(new Response(JSON.stringify(body)));

describe("the rooms for a day", () => {
  afterEach(() => window.history.replaceState(null, "", "/"));
  // The test browser has no dialogs of its own.
  beforeAll(() => {
    HTMLDialogElement.prototype.showModal = function () {
      this.open = true;
    };
  });

  it("opens on the server's today and offers today and 14 days", async () => {
    const paths: string[] = [];
    open((path) => {
      paths.push(path);
      return ok(TODAY);
    });
    expect(await screen.findByRole("heading", { name: "Neem" })).toBeDefined();
    expect(paths).toEqual(["/api/days/today"]);
    expect(screen.getAllByRole("option")).toHaveLength(15);
    expect(screen.getByRole("option", { name: "Today, Fri 25 Dec" })).toBeDefined();
  });

  it("says when there are no rooms", async () => {
    open(() => ok({ ...TODAY, rooms: [] }));
    expect(await screen.findByRole("heading", { name: "No rooms yet" })).toBeDefined();
  });

  it("clears the rooms when another day can't be loaded", async () => {
    open((path) => (path.endsWith("today") ? ok(TODAY) : Promise.reject(new TypeError("offline"))));
    await screen.findByRole("heading", { name: "Neem" });
    await userEvent.setup().selectOptions(screen.getByLabelText("Day"), "2026-12-26");
    expect((await screen.findByRole("alert")).textContent).toContain("Sat 26 Dec could not be loaded.");
    expect(screen.queryByRole("heading", { name: "Neem" })).toBeNull();
    expect(screen.queryByText("Free")).toBeNull();
  });

  it("offers no time today that has started, and all of them tomorrow", async () => {
    open(() => ok(TODAY));
    const user = userEvent.setup();
    await user.click(await screen.findByRole("button", { name: "Book Neem" }));
    expect(screen.getByText("Before 10:30")).toBeDefined();
    const first = () => (screen.getByLabelText("Start") as HTMLSelectElement).options[0]?.value;
    expect(first()).toBe("10:30");
    await user.selectOptions(screen.getByLabelText("Booking day"), "2026-12-26");
    expect(first()).toBe("08:00");
    await user.selectOptions(screen.getByLabelText("Booking day"), "2026-12-25");
    expect(first()).toBe("10:30");
  });

  it("offers no booking today once the last start has passed", async () => {
    open(() => ok({ ...TODAY, now: "19:40", firstStart: "20:00" }));
    expect(await screen.findByText("No free time left")).toBeDefined();
    expect(screen.queryByRole("button", { name: "Book Neem" })).toBeNull();
  });

  it("goes to today when the address names a day that can't be booked", async () => {
    window.history.replaceState(null, "", "/?day=2026-12-01");
    open((path) =>
      path.endsWith("today")
        ? ok(TODAY)
        : Promise.resolve(new Response('{"detail":"Not that day."}', { status: 400 })),
    );
    expect(await screen.findByRole("heading", { name: "Neem" })).toBeDefined();
  });

  it.each([
    ["staff", false, 2],
    ["the office manager", true, 3],
  ])("names the limit of %s on the screen and in the booking box", async (_who, manager, hours) => {
    open(() => ok(TODAY), manager);
    await userEvent.setup().click(await screen.findByRole("button", { name: "Book Neem" }));
    expect(screen.getByText(new RegExp(`Up to ${hours} hours at a time`))).toBeDefined();
    expect(screen.getByText(new RegExp(`At most ${hours} hours\\.`))).toBeDefined();
  });

  async function fillIn(post: () => Promise<Response>) {
    open((path) => (path === "/api/bookings" ? post() : ok(TODAY)));
    const user = userEvent.setup();
    await user.click(await screen.findByRole("button", { name: "Book Neem" }));
    // The first half hour after the server's 10:15.
    expect((screen.getByLabelText("Start") as HTMLSelectElement).value).toBe("10:30");
    await user.type(screen.getByLabelText("Title"), "<b>Stand-up</b>");
    await user.click(screen.getByRole("button", { name: "Book room" }));
  }

  it("says booked only after the server's answer, with the title as plain text", async () => {
    let answer: (response: Response) => void = () => {};
    await fillIn(() => new Promise((resolve) => (answer = resolve)));
    expect(screen.queryByRole("status")).toBeNull();
    answer(new Response('{"id":7}'));
    expect((await screen.findByRole("status")).textContent).toBe(
      "Booked Neem, Fri 25 Dec, 10:30–11:30: <b>Stand-up</b>",
    );
    expect(screen.queryByRole("button", { name: "Book room" })).toBeNull();
  });

  it("says to check and try again when the connection is lost", async () => {
    await fillIn(() => Promise.reject(new TypeError("offline")));
    expect((await screen.findByRole("alert")).textContent).toBe(
      "The connection was lost, so we can't say that this is booked. Check My bookings, then try again.",
    );
    expect(screen.queryByRole("status")).toBeNull();
  });

  it("says so without waiting for the day to load again", async () => {
    let loads = 0;
    open((path) => {
      if (path === "/api/bookings") {
        return Promise.reject(new TypeError("offline"));
      }
      // Only the first load is answered, the one after the booking never is.
      return ++loads === 1 ? ok(TODAY) : new Promise<Response>(() => {});
    });
    const user = userEvent.setup();
    await user.click(await screen.findByRole("button", { name: "Book Neem" }));
    await user.click(screen.getByRole("button", { name: "Book room" }));
    expect((await screen.findByRole("alert")).textContent).toContain("The connection was lost");
    expect(screen.getByRole("button", { name: "Book room" }).hasAttribute("disabled")).toBe(false);
    expect(screen.getByRole("button", { name: "Close" }).hasAttribute("disabled")).toBe(false);
    expect(loads).toBe(2);
  });

  it("gives the server's reason for a refusal", async () => {
    await fillIn(() =>
      Promise.resolve(new Response('{"detail":"Give the booking a title."}', { status: 400 })),
    );
    expect((await screen.findByRole("alert")).textContent).toBe(
      "Give the booking a title. Nothing was booked.",
    );
  });

  it("keeps a removed room picked, so that pressing again can't book another", async () => {
    const neem = TODAY.rooms[0];
    const tulsi = { id: 2, name: "Tulsi", size: 6, bookings: [] };
    let rooms = [neem, tulsi];
    const sent: unknown[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn((path: string, init?: RequestInit) => {
        if (path !== "/api/bookings") {
          return ok({ ...TODAY, rooms });
        }
        sent.push(JSON.parse(String(init?.body)).room);
        rooms = [neem];
        const refusal = '{"detail":"Tulsi was removed by the office manager."}';
        return Promise.resolve(new Response(refusal, { status: 409 }));
      }),
    );
    render(
      <QueryClientProvider client={new QueryClient()}>
        <RoomsPage />
      </QueryClientProvider>,
    );
    const user = userEvent.setup();
    await user.click(await screen.findByRole("button", { name: "Book Tulsi" }));
    await user.click(screen.getByRole("button", { name: "Book room" }));
    expect((await screen.findByRole("alert")).textContent).toBe(
      "Tulsi was removed by the office manager. Nothing was booked.",
    );
    await waitFor(() => expect(screen.queryByRole("heading", { name: "Tulsi" })).toBeNull());
    expect((screen.getByLabelText("Room") as HTMLSelectElement).value).toBe("2");
    await user.click(screen.getByRole("button", { name: "Book room" }));
    await waitFor(() => expect(sent).toEqual([2, 2]));
  });

  const BOOKED = {
    ...TODAY,
    rooms: [
      {
        id: 1,
        name: "Neem",
        size: 4,
        bookings: [
          { id: 4, start: "09:00", end: "10:30", title: "Going on", bookedBy: "Priya", mine: false, started: true },
          { id: 5, start: "11:00", end: "12:00", title: "Demo", bookedBy: "Arjun", mine: false, started: false },
        ],
      },
    ],
  };

  it("lets the office manager cancel a booking that hasn't started", async () => {
    const paths: string[] = [];
    open((path) => {
      paths.push(path);
      return ok(path.endsWith("cancel") ? { message: "Demo is cancelled." } : BOOKED);
    }, true);
    await userEvent.setup().click(await screen.findByRole("button", { name: "Cancel Demo" }));
    expect((await screen.findByRole("status")).textContent).toBe("Demo is cancelled.");
    expect(paths).toContain("/api/bookings/5/cancel");
    expect(screen.queryByRole("button", { name: "Cancel Going on" })).toBeNull();
    expect(screen.getByText("Started, can't be cancelled")).toBeDefined();
  });

  it("gives staff no cancel button on the day", async () => {
    open(() => ok(BOOKED));
    expect(await screen.findByText("Demo")).toBeDefined();
    expect(screen.queryByRole("button", { name: "Cancel Demo" })).toBeNull();
  });
});
