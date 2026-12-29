import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { RoomsPage } from "../features/rooms/RoomsPage";
import { aDay, ok, server, show } from "./support";

const NOTICE = "Your name and title also show in Bench Tracker.";

async function openBox(manager = false) {
  show(<RoomsPage manager={manager} />);
  await userEvent.click(await screen.findByRole("button", { name: "Book Neem" }));
}
const box = () => screen.getByRole("dialog").textContent;

describe("where a booker's name shows", () => {
  it("[REQ-8.a] staff are told in the Book dialog that name and title show in Bench Tracker", async () => {
    server(() => ok(aDay()));
    await openBox();

    expect(box()).toContain(NOTICE);
  });

  it("[REQ-8.a] the office manager is told the same", async () => {
    server(() => ok(aDay()));
    await openBox(true);

    expect(box()).toContain(NOTICE);
  });

  it("[REQ-8.b] a person with 3 bookings to come still sees the whole line", async () => {
    server(() => ok(aDay({ toCome: 3 })));
    await openBox();

    expect(box()).toContain(NOTICE);
  });
});
