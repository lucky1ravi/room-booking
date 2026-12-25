import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";
import { RoomsPage } from "./RoomsPage";

const TODAY = {
  day: "2026-12-25",
  today: "2026-12-25",
  lastDay: "2027-01-08",
  now: "10:15",
  rooms: [{ id: 1, name: "Neem", size: 4 }],
};

function open(answer: (path: string) => Promise<Response>) {
  vi.stubGlobal("fetch", vi.fn(answer));
  render(
    <QueryClientProvider client={new QueryClient()}>
      <RoomsPage />
    </QueryClientProvider>,
  );
}

const ok = (body: unknown) => Promise.resolve(new Response(JSON.stringify(body)));

describe("the rooms for a day", () => {
  afterEach(() => window.history.replaceState(null, "", "/"));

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
});
