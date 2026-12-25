/** Days are counted and named in UTC, so that the device's time zone plays no part. */
const NAME = new Intl.DateTimeFormat("en-GB", {
  weekday: "short",
  day: "numeric",
  month: "short",
  timeZone: "UTC",
});

/** "2026-12-25" as "Fri 25 Dec". */
export function dayName(day: string): string {
  return NAME.format(new Date(`${day}T00:00:00Z`)).replace(",", "");
}

/** Every day from the first to the last, both included. */
export function daysFrom(first: string, last: string): string[] {
  const days: string[] = [];
  const next = new Date(`${first}T00:00:00Z`);
  for (let day = first; day <= last; day = next.toISOString().slice(0, 10)) {
    days.push(day);
    next.setUTCDate(next.getUTCDate() + 1);
  }
  return days;
}
