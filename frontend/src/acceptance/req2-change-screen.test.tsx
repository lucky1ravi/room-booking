import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { ManageRoomsPage } from "../features/rooms/ManageRoomsPage";
import { listed, offline, ok, refused, server, show } from "./support";

const NEEM = { id: 1, name: "Neem", size: 4, screen: false, futureBookings: 0, goingOn: false };
const press = async () => userEvent.click(await screen.findByRole("button", { name: /^Add screen/ }));

describe("changing a room's screen", () => {
  it("[REQ-2.a] the manager gives a room a screen, and the list shows it", async () => {
    let rooms = [NEEM];
    const sent: unknown[] = [];
    server((path, init) => {
      if (init?.method !== "POST") {
        return ok(rooms);
      }
      sent.push([path, JSON.parse(String(init.body))]);
      rooms = [{ ...NEEM, screen: true }];
      return ok({ message: "Saved. Neem now has a video screen." });
    });
    show(<ManageRoomsPage />);

    await press();

    await waitFor(() => expect(listed("Neem").textContent).toContain("Video screen"));
    expect(sent).toEqual([["/api/rooms/1/screen", { screen: true }]]);
  });

  it("[REQ-2.d] says that it was not saved when the room has been removed", async () => {
    let rooms = [NEEM];
    server((_path, init) => {
      if (init?.method !== "POST") {
        return ok(rooms);
      }
      rooms = [];
      return refused(409, "Neem has been removed.");
    });
    show(<ManageRoomsPage />);

    await press();

    await waitFor(() => expect(document.body.textContent).toContain("Not saved"));
    expect(document.body.textContent).toContain("Neem has been removed.");
  });

  it("[REQ-2.e] a lost connection is not shown as saved", async () => {
    server((_path, init) => (init?.method === "POST" ? offline() : ok([NEEM])));
    show(<ManageRoomsPage />);

    await press();

    await waitFor(() => expect(document.body.textContent).toContain("Not saved"));
    expect(listed("Neem").textContent).not.toContain("Video screen");
  });
});
