import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { RoomsPage } from "../../features/rooms/RoomsPage";
import { aDay, ok, refused, server, show } from "../support";

describe("where a booker's name shows, after a refusal", () => {
  it("[REQ-8.a] the line stays in the Book dialog after the server refused a booking", async () => {
    server((path) =>
      path === "/api/bookings" ? refused(409, "That time is taken.") : ok(aDay()),
    );
    show(<RoomsPage manager={false} />);
    await userEvent.click(await screen.findByRole("button", { name: "Book Neem" }));
    await userEvent.type(screen.getByLabelText("Title"), "Stand-up");
    await userEvent.click(screen.getByRole("button", { name: "Book room" }));
    await screen.findByRole("alert");

    expect(screen.getByRole("dialog").textContent).toContain(
      "Your name and title also show in Bench Tracker.",
    );
  });
});
