import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";
import { ManageRoomsPage } from "./ManageRoomsPage";

const NEEM = { id: 1, name: "Neem", size: 4, futureBookings: 1, goingOn: false };

function open(add: () => Response) {
  const sent: unknown[] = [];
  vi.stubGlobal("fetch", vi.fn((_path: string, init: RequestInit) => {
    if (init.method !== "POST") {
      return Promise.resolve(new Response(JSON.stringify([NEEM])));
    }
    sent.push(JSON.parse(init.body as string));
    return Promise.resolve(add());
  }));
  render(
    <QueryClientProvider client={new QueryClient()}>
      <ManageRoomsPage />
    </QueryClientProvider>,
  );
  return sent;
}

async function fillIn(name: string, size: string) {
  if (name) {
    await userEvent.type(screen.getByLabelText("Room name"), name);
  }
  if (size) {
    await userEvent.type(screen.getByLabelText("Number of people"), size);
  }
  await userEvent.click(screen.getByRole("button", { name: "Add room" }));
}

describe("manage rooms", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("lists the rooms and says that a new one is added", async () => {
    const sent = open(() => new Response(JSON.stringify({ id: 2, name: "Peepal", size: 6 })));
    expect(await screen.findByText("For 4 people · 1 booking to come")).toBeDefined();

    await fillIn("Peepal", "6");

    expect((await screen.findByRole("status")).textContent).toBe(
      "Peepal is added, for 6 people. Everyone can book it now.",
    );
    expect(sent).toEqual([{ name: "Peepal", size: 6, screen: false }]);
  });

  it("says why no room was added", async () => {
    const sent = open(() => new Response(JSON.stringify({ detail: "Enter the room name." }), { status: 400 }));

    await fillIn("", "");

    expect((await screen.findByRole("alert")).textContent).toBe("Enter the room name. No room was added.");
    expect(sent).toEqual([{ name: "", size: null, screen: false }]);
  });

  it("asks again with the new number, and then removes the room", async () => {
    // jsdom has no dialogs.
    HTMLDialogElement.prototype.showModal = function () {
      this.open = true;
    };
    let rooms = [NEEM];
    const sent: unknown[] = [];
    vi.stubGlobal("fetch", vi.fn((path: string, init: RequestInit) => {
      if (path !== "/api/rooms/1/remove") {
        return Promise.resolve(new Response(JSON.stringify(rooms)));
      }
      sent.push(JSON.parse(init.body as string));
      if (sent.length === 1) {
        rooms = [{ ...NEEM, futureBookings: 2 }];
        return Promise.resolve(new Response(JSON.stringify({ detail: "Nothing was removed." }), { status: 409 }));
      }
      rooms = [];
      return Promise.resolve(new Response(JSON.stringify({ message: "Neem is removed. 2 bookings cancelled." })));
    }));
    render(
      <QueryClientProvider client={new QueryClient()}>
        <ManageRoomsPage />
      </QueryClientProvider>,
    );

    await userEvent.click(await screen.findByRole("button", { name: "Remove Neem" }));
    expect(screen.getByText("1 booking will be cancelled.")).toBeDefined();
    await userEvent.click(screen.getByRole("button", { name: "Yes, remove Neem" }));
    expect(await screen.findByText("2 bookings will be cancelled.")).toBeDefined();
    expect(screen.getByRole("alert").textContent).toBe("Nothing was removed.");
    await userEvent.click(screen.getByRole("button", { name: "Yes, remove Neem" }));

    expect((await screen.findByRole("status")).textContent).toBe("Neem is removed. 2 bookings cancelled.");
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(sent).toEqual([{ bookings: 1 }, { bookings: 2 }]);
  });

  it("says saved when the answer got lost but the list has the change, until the next action", async () => {
    HTMLDialogElement.prototype.showModal = function () {
      this.open = true;
    };
    let rooms = [{ ...NEEM, screen: false }];
    vi.stubGlobal("fetch", vi.fn((_path: string, init: RequestInit) => {
      if (init.method !== "POST") {
        return Promise.resolve(new Response(JSON.stringify(rooms)));
      }
      rooms = [{ ...NEEM, screen: true }];
      return Promise.reject(new TypeError("offline"));
    }));
    render(
      <QueryClientProvider client={new QueryClient()}>
        <ManageRoomsPage />
      </QueryClientProvider>,
    );

    await userEvent.click(await screen.findByRole("button", { name: "Add screen to Neem" }));

    expect((await screen.findByRole("status")).textContent).toBe("Saved. Neem now has a video screen.");
    expect(screen.getByRole("button", { name: "Take screen off Neem" })).toBeDefined();
    await userEvent.click(screen.getByRole("button", { name: "Remove Neem" }));
    expect(screen.queryByRole("status")).toBeNull();
  });
});
