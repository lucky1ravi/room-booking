import { screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { RoomsPage } from "../../features/rooms/RoomsPage";
import { aDay, ok, room, server, show, tick } from "../support";

describe("only rooms with a screen, for the manager", () => {
  it("[REQ-5.a] the manager can tick it too, and the tick calls nothing", async () => {
    const paths: string[] = [];
    server((path) => {
      paths.push(path);
      return ok(aDay());
    });
    show(<RoomsPage manager />);
    await screen.findByRole("region", { name: "Neem" });

    await tick();

    expect(room("Neem")).toBeNull();
    expect(room("Tulsi")).not.toBeNull();
    expect(paths).toEqual(["/api/days/today"]);
  });
});
