import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { RoomsPage } from "../../features/rooms/RoomsPage";
import { aDay, ok, server, show } from "../support";

describe("the longest booking on the screen", () => {
  it("[REQ-7.a] the manager reads 3 hours, on the screen and in the booking box", async () => {
    server(() => ok(aDay()));
    show(<RoomsPage manager />);

    await userEvent.click(await screen.findByRole("button", { name: "Book Neem" }));

    expect(screen.getByRole("dialog").textContent).toContain("3 hours");
    expect(document.body.textContent).not.toContain("2 hours");
  });
});
