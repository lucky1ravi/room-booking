import { screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { ManageRoomsPage } from "../features/rooms/ManageRoomsPage";
import { RoomsPage } from "../features/rooms/RoomsPage";
import { aDay, listed, ok, room, server, show } from "./support";

const inUse = (id: number, name: string, has: boolean) => ({
  id,
  name,
  size: 4,
  screen: has,
  futureBookings: 0,
  goingOn: false,
});
const loaded = () => screen.findByRole("button", { name: "Remove Neem" });

describe("which rooms have a screen", () => {
  it("[REQ-4.a] the Rooms screen says Video screen on a room with one", async () => {
    server(() => ok(aDay()));
    show(<RoomsPage />);
    await screen.findByRole("region", { name: "Tulsi" });

    expect(room("Tulsi")!.textContent).toContain("Video screen");
  });

  it("[REQ-4.b] Manage rooms says Video screen on a room with one", async () => {
    server(() => ok([inUse(1, "Neem", false), inUse(2, "Tulsi", true)]));
    show(<ManageRoomsPage />);
    await loaded();

    expect(listed("Tulsi").textContent).toContain("Video screen");
  });

  it("[REQ-4.c] a room without a screen says nothing about it on either screen", async () => {
    server(() => ok(aDay()));
    const rooms = show(<RoomsPage />);
    await screen.findByRole("region", { name: "Neem" });
    expect(room("Neem")!.textContent).not.toMatch(/video screen|no screen/i);
    rooms.unmount();

    server(() => ok([inUse(1, "Neem", false)]));
    show(<ManageRoomsPage />);
    await loaded();
    expect(listed("Neem").textContent).not.toMatch(/video screen|no screen/i);
  });
});
