import { useMutation, useQueryClient } from "@tanstack/react-query";
import { ApiError, get, post } from "../../api/client";
import type { RoomInUse } from "../../api/types";

interface Change {
  room: RoomInUse;
  wanted: boolean;
}

const saved = (name: string, screen: boolean) =>
  `Saved. ${name} ${screen ? "now has" : "no longer has"} a video screen.`;

/** Gives a room a screen or takes it off. Both the data and the error are what to say. */
export function useChangeScreen() {
  const queries = useQueryClient();
  return useMutation({
    mutationFn: async ({ room, wanted }: Change) => {
      try {
        const answer = await post<{ message: string }>(`/api/rooms/${room.id}/screen`, { screen: wanted });
        return answer.message;
      } catch (error) {
        // A refusal says that nothing was saved.
        if (error instanceof ApiError && error.status >= 400 && error.status < 500) {
          throw new Error(`Not saved. ${error.message}`);
        }
        // Without a clear answer, only the list can tell. One asked for earlier may be out of date.
        await queries.cancelQueries({ queryKey: ["rooms"] });
        const rooms = await queries
          .fetchQuery({
            queryKey: ["rooms"],
            queryFn: () => get<RoomInUse[]>("/api/rooms"),
            retry: false,
            networkMode: "always",
          })
          // Not lost: a list that can't be loaded leads to "Not saved" below, and shows its own error.
          .catch(() => undefined);
        if (rooms?.find((one) => one.id === room.id)?.screen === wanted) {
          return saved(room.name, wanted);
        }
        throw new Error(`Not saved. ${room.name} has not been changed. Check your connection and try again.`);
      }
    },
    onSettled: () => queries.invalidateQueries({ queryKey: ["rooms"] }),
    networkMode: "always",
  });
}
