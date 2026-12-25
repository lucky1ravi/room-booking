export type Role = "staff" | "manager";

export interface Me {
  name: string;
  role: Role;
}

export interface Booking {
  id: number;
  start: string;
  end: string;
  title: string;
  bookedBy: string;
  mine: boolean;
}

export interface Room {
  id: number;
  name: string;
  size: number;
  bookings: Booking[];
}

/** Days are "2026-12-26" and times "09:00", always in India time. */
export interface Day {
  day: string;
  today: string;
  lastDay: string;
  now: string;
  rooms: Room[];
}

export interface Person {
  id: number;
  name: string;
  email: string;
  role: Role;
  active: boolean;
}
