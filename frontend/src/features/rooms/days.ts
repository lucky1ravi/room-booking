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

/** "09:30" as minutes after midnight. */
export function minutes(time: string): number {
  return Number(time.slice(0, 2)) * 60 + Number(time.slice(3));
}

/** 570 as "09:30". */
export function clockTime(total: number): string {
  const two = (part: number) => String(part).padStart(2, "0");
  return `${two(Math.floor(total / 60))}:${two(total % 60)}`;
}
