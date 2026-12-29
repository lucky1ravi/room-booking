/**
 * A person's way through each screen, in a real browser. When you add or change a screen,
 * add or change a walk for it here: do what the screen is for, and wait for what shows
 * that it worked. A walk starts signed in as the first admin, on the first page, after the
 * records of tour-data.mjs were added. Get to a screen through the menu, as a person does.
 * A step that finds nothing within 10 seconds fails the walk. Never use real people or
 * real data.
 */
export const walks = [
  {
    name: "Book a room and be told where the name shows",
    async run(page) {
      // Tomorrow, so that there is free time at any hour.
      await page.getByLabel("Day", { exact: true }).selectOption({ index: 1 });
      await page.getByRole("button", { name: "Book Neem" }).click();
      const box = page.getByRole("dialog");
      await box.getByText("Your name and title also show in Bench Tracker.").waitFor();
      await box.getByLabel("Title").fill("Design chat");
      await box.getByRole("button", { name: "Book room" }).click();
      await page.getByRole("status").filter({ hasText: "Booked Neem" }).waitFor();
    },
  },
];
