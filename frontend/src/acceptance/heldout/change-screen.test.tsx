import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { ManageRoomsPage } from "../../features/rooms/ManageRoomsPage";
import { listed, offline, ok, server, show } from "../support";

const NEEM = { id: 1, name: "Neem", size: 4, screen: true, futureBookings: 0, goingOn: false };

describe("taking a screen off", () => {
  it("[REQ-2.e] a lost connection while taking it off keeps the tag and says not saved", async () => {
    const sent: unknown[] = [];
    server((path, init) => {
      if (init?.method !== "POST") {
        return ok([NEEM]);
      }
      sent.push([path, JSON.parse(String(init.body))]);
      return offline();
    });
    show(<ManageRoomsPage />);

    await userEvent.click(await screen.findByRole("button", { name: /^Take screen off/ }));

    await waitFor(() => expect(document.body.textContent).toContain("Not saved"));
    expect(listed("Neem").textContent).toContain("Video screen");
    expect(sent).toEqual([["/api/rooms/1/screen", { screen: false }]]);
  });
});
