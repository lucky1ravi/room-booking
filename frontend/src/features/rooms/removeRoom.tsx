import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef } from "react";
import { ApiError, post } from "../../api/client";
import type { RoomInUse } from "../../api/types";
import { Button } from "../../components/Button";
import { Problem } from "../../components/Problem";

/** Removes a room, with the number of bookings that the manager was shown. */
export function useRemoveRoom(onRemoved: () => void) {
  const queries = useQueryClient();
  return useMutation({
    mutationFn: (room: RoomInUse) =>
      post<{ message: string }>(`/api/rooms/${room.id}/remove`, { bookings: room.futureBookings }),
    onSuccess: onRemoved,
    // Loads the rooms again: after a refusal they show the number to confirm now.
    onSettled: () => {
      void queries.invalidateQueries({ queryKey: ["rooms"] });
      void queries.invalidateQueries({ queryKey: ["day"] });
      void queries.invalidateQueries({ queryKey: ["my-bookings"] });
    },
    networkMode: "always",
  });
}

/** Only a refusal tells that nothing changed. After any other failure the room may be gone. */
export function removalProblem(error: Error | null): Error | null {
  if (!error || (error instanceof ApiError && (error.status === 404 || error.status === 409))) {
    return error;
  }
  return new Error("We can't say that the room is removed. Check your connection and the list, then try again.");
}

interface Props {
  room: RoomInUse;
  remove: ReturnType<typeof useRemoveRoom>;
  onClose: () => void;
}

export function RemoveRoomDialog({ room, remove, onClose }: Props) {
  const dialog = useRef<HTMLDialogElement>(null);
  useEffect(() => dialog.current?.showModal(), []);
  return (
    <dialog
      ref={dialog}
      aria-labelledby="remove-heading"
      onClose={onClose}
      // The answer of a running call must not get lost.
      onCancel={(event) => remove.isPending && event.preventDefault()}
      className="m-auto w-[calc(100%-1.5rem)] max-w-md rounded-md bg-white p-5 text-ink backdrop:bg-ink/55"
    >
      <div className="grid gap-3 wrap-anywhere">
        <h2 id="remove-heading" className="text-lg font-semibold">
          Remove {room.name}?
        </h2>
        <Problem error={removalProblem(remove.error)} />
        <p className="font-semibold">
          {room.futureBookings} {room.futureBookings === 1 ? "booking" : "bookings"} will be cancelled.
        </p>
        <p className="text-sm text-soft">
          {room.goingOn && "The booking going on now is left to run. "}
          Past bookings are kept. This can't be undone.
        </p>
        <div className="flex flex-wrap gap-2">
          <Button type="button" look="confirm" disabled={remove.isPending} onClick={() => remove.mutate(room)}>
            Yes, remove {room.name}
          </Button>
          <button
            type="button"
            onClick={onClose}
            disabled={remove.isPending}
            className="rounded border border-brand bg-white px-4 py-2 font-medium text-brand disabled:opacity-60"
          >
            Keep {room.name}
          </button>
        </div>
      </div>
    </dialog>
  );
}
