import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState, type FormEvent } from "react";
import { ApiError, get, post } from "../../api/client";
import type { RoomInUse } from "../../api/types";
import { Button } from "../../components/Button";
import { Field } from "../../components/Field";
import { Problem } from "../../components/Problem";
import { useChangeScreen } from "./changeScreen";
import { RemoveRoomDialog, removalProblem, useRemoveRoom } from "./removeRoom";
import { ScreenTag } from "./ScreenTag";

/** A refusal means that nothing was saved. Any other failure doesn't tell. */
function refusal(error: Error | null): Error | null {
  if (error instanceof ApiError && (error.status === 400 || error.status === 409)) {
    return new Error(`${error.message} No room was added.`);
  }
  return error;
}

const people = (size: number) => `${size} ${size === 1 ? "person" : "people"}`;

function useAddRoom() {
  const queries = useQueryClient();
  return useMutation({
    mutationFn: (form: HTMLFormElement) => {
      const data = new FormData(form);
      const size = data.get("size");
      return post<{ name: string; size: number }>("/api/rooms", {
        name: data.get("name"),
        size: size ? Number(size) : null,
        screen: data.has("screen"),
      });
    },
    onSuccess: (_room, form) => form.reset(),
    onSettled: () => queries.invalidateQueries({ queryKey: ["rooms"] }),
    networkMode: "always",
  });
}

interface AddRoomProps {
  add: ReturnType<typeof useAddRoom>;
  /** Called before the room is sent. */
  onAdd: () => void;
}

function AddRoom({ add, onAdd }: AddRoomProps) {
  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    onAdd();
    add.mutate(event.currentTarget);
  };
  return (
    // The server says what is wrong, so the browser's own checks are off.
    <form noValidate onSubmit={submit} className="grid gap-3 rounded-md border border-line bg-white p-4">
      <h2 className="text-lg font-semibold">Add a room</h2>
      <Field label="Room name" name="name" autoComplete="off" />
      <Field label="Number of people" name="size" type="number" autoComplete="off" />
      <label className="flex items-center gap-2">
        <input type="checkbox" name="screen" />
        Has a video screen
      </label>
      <Problem error={refusal(add.error)} />
      {add.data && (
        <p role="status" className="rounded-md border border-brand/40 bg-tint px-3 py-2 wrap-anywhere">
          {add.data.name} is added, for {people(add.data.size)}. Everyone can book it now.
        </p>
      )}
      <Button type="submit" disabled={add.isPending}>
        Add room
      </Button>
    </form>
  );
}

export function ManageRoomsPage() {
  const rooms = useQuery({
    queryKey: ["rooms"],
    queryFn: () => get<RoomInUse[]>("/api/rooms"),
    retry: false,
    networkMode: "always",
  });
  // The number of the room that the manager is asked about.
  const [asked, setAsked] = useState<number>();
  const remove = useRemoveRoom(() => setAsked(undefined));
  // Gone from the list means that there is nothing left to ask.
  const room = rooms.data?.find((one) => one.id === asked);
  const add = useAddRoom();
  const change = useChangeScreen();
  // A new action clears the last message. A call still running keeps its place, so its answer shows.
  const clearMessages = () => [add, remove, change].forEach((call) => call.isPending || call.reset());
  const ask = (id: number) => {
    clearMessages();
    setAsked(id);
  };
  return (
    <>
      <h1 className="text-2xl font-semibold">Manage rooms</h1>
      {!room && <Problem error={removalProblem(remove.error)} />}
      <Problem error={change.error} />
      {change.data && (
        <p role="status" className="mt-3 rounded-md border border-brand/40 bg-tint px-3 py-2 wrap-anywhere">
          {change.data}
        </p>
      )}
      {remove.data && (
        <p role="status" className="mt-3 rounded-md border border-brand/40 bg-tint px-3 py-2 wrap-anywhere">
          {remove.data.message}
        </p>
      )}
      <div className="mt-4 grid items-start gap-5 md:grid-cols-[minmax(0,1fr)_20rem]">
        <div className="rounded-md border border-line bg-white px-4 py-2">
          {rooms.isPending && <p>Loading…</p>}
          <Problem error={rooms.error} />
          {rooms.data?.length === 0 && <h2 className="py-2 text-lg font-semibold">No rooms yet</h2>}
          <ul className="divide-y divide-line">
            {rooms.data?.map((room) => (
              <li key={room.id} className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1 py-2">
                <span className="min-w-0 flex-1 basis-48 wrap-anywhere">
                  <strong>{room.name}</strong> {room.screen && <ScreenTag />}
                  <br />
                  <span className="text-sm text-soft">
                    For {people(room.size)} · {room.futureBookings}{" "}
                    {room.futureBookings === 1 ? "booking" : "bookings"} to come
                  </span>
                </span>
                <span className="flex flex-wrap gap-2">
                  <Button
                    type="button"
                    look="plain"
                    aria-label={room.screen ? `Take screen off ${room.name}` : `Add screen to ${room.name}`}
                    disabled={change.isPending}
                    onClick={() => {
                      clearMessages();
                      change.mutate({ room, wanted: !room.screen });
                    }}
                  >
                    {room.screen ? "Take screen off" : "Add screen"}
                  </Button>
                  <Button type="button" look="danger" aria-label={`Remove ${room.name}`} onClick={() => ask(room.id)}>
                    Remove
                  </Button>
                </span>
              </li>
            ))}
          </ul>
        </div>
        <AddRoom add={add} onAdd={clearMessages} />
      </div>
      {room && <RemoveRoomDialog room={room} remove={remove} onClose={() => setAsked(undefined)} />}
    </>
  );
}
