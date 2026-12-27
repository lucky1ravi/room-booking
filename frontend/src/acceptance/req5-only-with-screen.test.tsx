import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { RoomsPage } from "../features/rooms/RoomsPage";
import { aDay, neem, offline, ok, room, server, show, tick, tickBox } from "./support";

describe("only rooms with a screen", () => {
  it("[REQ-5.a] ticked, only the room with a screen is shown, with its bookings and free times", async () => {
    server(() => ok(aDay()));
    show(<RoomsPage />);
    await screen.findByRole("region", { name: "Tulsi" });
    const before = room("Tulsi")!.textContent;

    await tick();

    expect(room("Neem")).toBeNull();
    expect(room("Tulsi")!.textContent).toBe(before);
    expect(within(room("Tulsi")!).getByText("Demo")).toBeDefined();
  });

  it("[REQ-5.b] unticked, all rooms are shown again", async () => {
    server(() => ok(aDay()));
    show(<RoomsPage />);
    await screen.findByRole("region", { name: "Neem" });

    await tick();
    expect(room("Neem")).toBeNull();
    await tick();

    expect(room("Neem")).not.toBeNull();
    expect(room("Tulsi")).not.toBeNull();
  });

  it("[REQ-5.c] says when no room has a screen", async () => {
    server(() => ok(aDay({ rooms: [neem] })));
    show(<RoomsPage />);
    await screen.findByRole("region", { name: "Neem" });

    await tick();

    expect(screen.getByText("No rooms with a screen")).toBeDefined();
    expect(room("Neem")).toBeNull();
  });

  it("[REQ-5.d] with no rooms at all it says No rooms yet, also when ticked", async () => {
    server(() => ok(aDay({ rooms: [] })));
    show(<RoomsPage />);
    await screen.findByText("No rooms yet");

    await tick();

    expect(screen.getByText("No rooms yet")).toBeDefined();
    expect(screen.queryByText("No rooms with a screen")).toBeNull();
  });

  it("[REQ-5.e] when loading fails, nothing is shown as free", async () => {
    server((path) => (path.endsWith("today") ? ok(aDay()) : offline()));
    show(<RoomsPage />);
    await screen.findByRole("region", { name: "Neem" });
    await tick();

    await userEvent.selectOptions(screen.getByLabelText("Day"), "2026-12-26");

    expect((await screen.findByRole("alert")).textContent).toContain("could not be loaded");
    expect((await tickBox()).checked).toBe(true);
    expect(screen.queryByText("Free")).toBeNull();
    expect(screen.queryByText("No rooms with a screen")).toBeNull();
  });
});
