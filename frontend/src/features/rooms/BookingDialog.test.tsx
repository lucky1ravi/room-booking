import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { aDay, ok, server, show } from "../../acceptance/support";
import { RoomsPage } from "./RoomsPage";

const LIMIT = /You already have 3 bookings to come\. Cancel one/;
const book = () => screen.getByRole<HTMLButtonElement>("button", { name: "Book room" });

async function openBox() {
  show(<RoomsPage />);
  await userEvent.click(await screen.findByRole("button", { name: "Book Neem" }));
}

describe("the booking limit and a changing count", () => {
  it("follows the count that opening the box loads", async () => {
    let loads = 0;
    server(() => ok(aDay({ toCome: ++loads === 1 ? 3 : 2 })));
    await openBox();

    await waitFor(() => expect(book().disabled).toBe(false));
    expect(screen.queryByText(LIMIT)).toBeNull();
  });

  it("lets a booking whose answer got lost be sent again, also at 3", async () => {
    let sent = false;
    server((path) => {
      if (path === "/api/bookings") {
        sent = true;
        return Promise.reject(new TypeError("offline"));
      }
      return ok(aDay({ toCome: sent ? 3 : 2 }));
    });
    await openBox();
    await userEvent.click(book());

    expect(await screen.findByText(/You have 3 of 3 bookings to come/)).toBeDefined();
    expect(screen.queryByText(LIMIT)).toBeNull();
    expect(book().disabled).toBe(false);
  });
});
