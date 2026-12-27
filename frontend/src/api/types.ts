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
  started: boolean;
}

export interface Room {
  id: number;
  name: string;
  size: number;
  /** Whether the room has a video screen. */
  screen: boolean;
  bookings: Booking[];
}

/** Days are "2026-12-26" and times "09:00", always in India time. */
export interface Day {
  day: string;
  today: string;
  lastDay: string;
  now: string;
  /** The first start today that hasn't passed; "20:00" when there is none. */
  firstStart: string;
  /** How many bookings of my own are still to come. */
  toCome: number;
  rooms: Room[];
}

/** A room as the office manager sees it under Manage rooms. */
export interface RoomInUse {
  id: number;
  name: string;
  size: number;
  screen: boolean;
  futureBookings: number;
  goingOn: boolean;
}

export interface MyBooking {
  id: number;
  day: string;
  start: string;
  end: string;
  room: string;
  title: string;
  /** null while the booking counts. */
  cancelReason: "owner" | "manager" | "room_removed" | "account_off" | null;
  started: boolean;
}

export interface MyBookings {
  today: string;
  toCome: number;
  bookings: MyBooking[];
}

export interface Person {
  id: number;
  name: string;
  email: string;
  role: Role;
  active: boolean;
  futureBookings: number;
  /** The signed-in manager's own account. */
  self: boolean;
}
