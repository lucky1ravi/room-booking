import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";
import { PeoplePage } from "./PeoplePage";

const BOSS = { id: 1, name: "Kavita", email: "k@example.com", role: "manager", active: true, futureBookings: 0, self: true };
const ARJUN = { id: 2, name: "Arjun", email: "a@example.com", role: "staff", active: true, futureBookings: 1, self: false };

describe("people", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("says why a new password is refused, and then saves it", async () => {
    HTMLDialogElement.prototype.showModal = function () {
      this.open = true;
    };
    const sent: unknown[] = [];
    vi.stubGlobal("fetch", vi.fn((path: string, init: RequestInit) => {
      if (path !== "/api/people/2/password") {
        return Promise.resolve(new Response(JSON.stringify([BOSS, ARJUN])));
      }
      sent.push(JSON.parse(init.body as string));
      return Promise.resolve(
        sent.length === 1
          ? new Response(JSON.stringify({ detail: "Too short." }), { status: 400 })
          : new Response(JSON.stringify({ message: "New password saved for Arjun." })),
      );
    }));
    render(
      <QueryClientProvider client={new QueryClient()}>
        <PeoplePage />
      </QueryClientProvider>,
    );

    await userEvent.click(await screen.findByRole("button", { name: "Set password for Arjun" }));
    await userEvent.type(screen.getByLabelText("New password", { selector: "input" }), "seven77");
    await userEvent.click(screen.getByRole("button", { name: "Save password" }));
    expect((await screen.findByRole("alert")).textContent).toBe("Too short. The old password still works.");
    await userEvent.type(screen.getByLabelText("New password", { selector: "input" }), "8");
    await userEvent.click(screen.getByRole("button", { name: "Save password" }));

    expect((await screen.findByRole("status")).textContent).toBe("New password saved for Arjun.");
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(sent).toEqual([{ password: "seven77" }, { password: "seven778" }]);
  });

  it("asks again with the new number, and then switches the account off", async () => {
    // jsdom has no dialogs.
    HTMLDialogElement.prototype.showModal = function () {
      this.open = true;
    };
    let arjun = ARJUN;
    const sent: unknown[] = [];
    vi.stubGlobal("fetch", vi.fn((path: string, init: RequestInit) => {
      if (path !== "/api/people/2/switch-off") {
        return Promise.resolve(new Response(JSON.stringify([BOSS, arjun])));
      }
      sent.push(JSON.parse(init.body as string));
      if (sent.length === 1) {
        arjun = { ...ARJUN, futureBookings: 2 };
        return Promise.resolve(new Response(JSON.stringify({ detail: "Nothing was changed." }), { status: 409 }));
      }
      arjun = { ...ARJUN, active: false, futureBookings: 0 };
      return Promise.resolve(new Response(JSON.stringify({ message: "Arjun is switched off. 2 bookings cancelled." })));
    }));
    render(
      <QueryClientProvider client={new QueryClient()}>
        <PeoplePage />
      </QueryClientProvider>,
    );

    await userEvent.click(await screen.findByRole("button", { name: "Switch off Arjun" }));
    expect(screen.queryByRole("button", { name: "Switch off Kavita" })).toBeNull();
    expect(screen.getByText("You can't switch off your own account")).toBeDefined();
    expect(screen.getByText("1 booking will be cancelled.")).toBeDefined();
    await userEvent.click(screen.getByRole("button", { name: "Switch off account" }));
    expect(await screen.findByText("2 bookings will be cancelled.")).toBeDefined();
    expect(screen.getByRole("alert").textContent).toBe("Nothing was changed.");
    await userEvent.click(screen.getByRole("button", { name: "Switch off account" }));

    expect((await screen.findByRole("status")).textContent).toBe("Arjun is switched off. 2 bookings cancelled.");
    expect(await screen.findByText("Switched off")).toBeDefined();
    expect(screen.queryByRole("button", { name: "Switch off Arjun" })).toBeNull();
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(sent).toEqual([{ bookings: 1 }, { bookings: 2 }]);
  });
});
