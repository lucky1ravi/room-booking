import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { ManageRoomsPage } from "../features/rooms/ManageRoomsPage";
import { ok, server, show } from "./support";

function open() {
  const sent: Record<string, unknown>[] = [];
  server((_path, init) => {
    if (init?.method !== "POST") {
      return ok([]);
    }
    sent.push(JSON.parse(String(init.body)));
    return ok({ id: 3, name: "Gulmohar", size: 6, screen: sent.at(-1)?.screen === true });
  });
  show(<ManageRoomsPage />);
  return sent;
}

async function fillIn() {
  await userEvent.type(screen.getByLabelText("Room name"), "Gulmohar");
  await userEvent.type(screen.getByLabelText("Number of people"), "6");
}

const box = () => screen.getByRole<HTMLInputElement>("checkbox", { name: "Has a video screen" });

describe("adding a room", () => {
  it("[REQ-1.a] the manager can say that the new room has a screen", async () => {
    const sent = open();
    await fillIn();

    await userEvent.click(box());
    await userEvent.click(screen.getByRole("button", { name: "Add room" }));

    await waitFor(() => expect(sent).toEqual([{ name: "Gulmohar", size: 6, screen: true }]));
  });

  it("[REQ-1.b] the screen choice starts as no screen", async () => {
    const sent = open();
    await fillIn();

    expect(box().checked).toBe(false);
    await userEvent.click(screen.getByRole("button", { name: "Add room" }));

    await waitFor(() => expect(sent).toHaveLength(1));
    expect(sent[0]?.screen ?? false).toBe(false);
  });
});
