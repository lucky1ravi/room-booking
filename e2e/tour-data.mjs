import { randomBytes } from "node:crypto";

/**
 * Made-up records for the pictures of the screens, so that lists aren't empty. When you add
 * a screen, add two or three records for it here, through the app's own API. Never use real
 * people or real data: the pictures are kept with the change.
 */
export async function addRecords(api) {
  for (const [name, email] of [
    ["Priya Nair", "priya@example.com"],
    ["Arjun Mehta", "arjun@example.com"],
  ]) {
    // Nobody signs in as these people, so each gets a random password that is thrown away.
    const password = randomBytes(18).toString("base64url");
    await api("POST", "/api/people", { name, email, password });
  }
  // Bookings for tomorrow by the server's calendar: its times have not started at any hour.
  const { today, rooms } = await api("GET", "/api/days/today");
  const next = new Date(`${today}T00:00:00Z`);
  next.setUTCDate(next.getUTCDate() + 1);
  const day = next.toISOString().slice(0, 10);
  // One room with a screen, so that the pictures show both kinds.
  await api("POST", `/api/rooms/${rooms[0].id}/screen`, { screen: true });
  for (const [room, start, end, title] of [
    [rooms[0], "10:00", "11:00", "Sprint check-in"],
    [rooms[1], "15:00", "17:00", "Year-end all-hands: results, thank-yous and plans for the new year"],
  ]) {
    await api("POST", "/api/bookings", { room: room.id, day, start, end, title });
  }
  moreScreens.push([`/?day=${day}`, "Rooms with bookings"]);
}

/** Screens that the menu doesn't lead to, such as one record's own page: [address, name]. */
export const moreScreens = [];
