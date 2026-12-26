import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef } from "react";
import { ApiError, post } from "../../api/client";
import type { Person } from "../../api/types";
import { Button } from "../../components/Button";
import { Problem } from "../../components/Problem";

/** Switches off an account, with the number of bookings that the manager was shown. */
export function useSwitchOff(onDone: () => void) {
  const queries = useQueryClient();
  return useMutation({
    mutationFn: (person: Person) =>
      post<{ message: string }>(`/api/people/${person.id}/switch-off`, { bookings: person.futureBookings }),
    onSuccess: onDone,
    // Loads the people again: after a refusal they show the number to confirm now.
    onSettled: () => {
      void queries.invalidateQueries({ queryKey: ["people"] });
      void queries.invalidateQueries({ queryKey: ["rooms"] });
      void queries.invalidateQueries({ queryKey: ["day"] });
    },
    networkMode: "always",
  });
}

/** Only a refusal tells that nothing changed. After any other failure the account may be off. */
export function switchOffProblem(error: Error | null): Error | null {
  if (!error || (error instanceof ApiError && (error.status === 404 || error.status === 409))) {
    return error;
  }
  return new Error(
    "We can't say that the account is switched off. Check your connection and the list, then try again.",
  );
}

interface Props {
  person: Person;
  switchOff: ReturnType<typeof useSwitchOff>;
  onClose: () => void;
}

export function SwitchOffDialog({ person, switchOff, onClose }: Props) {
  const dialog = useRef<HTMLDialogElement>(null);
  useEffect(() => dialog.current?.showModal(), []);
  return (
    <dialog
      ref={dialog}
      aria-labelledby="switch-off-heading"
      onClose={onClose}
      // The answer of a running call must not get lost.
      onCancel={(event) => switchOff.isPending && event.preventDefault()}
      className="m-auto w-[calc(100%-1.5rem)] max-w-md rounded-md bg-white p-5 text-ink backdrop:bg-ink/55"
    >
      <div className="grid gap-3 wrap-anywhere">
        <h2 id="switch-off-heading" className="text-lg font-semibold">
          Switch off {person.name}?
        </h2>
        <Problem error={switchOffProblem(switchOff.error)} />
        <p className="font-semibold">
          {person.futureBookings} {person.futureBookings === 1 ? "booking" : "bookings"} will be cancelled.
        </p>
        <p className="text-sm text-soft">
          The person is signed out and can't sign in. Past and already started bookings are kept. This can't be
          undone.
        </p>
        <div className="flex flex-wrap gap-2">
          <Button
            type="button"
            look="confirm"
            disabled={switchOff.isPending}
            onClick={() => switchOff.mutate(person)}
          >
            Switch off account
          </Button>
          <button
            type="button"
            onClick={onClose}
            disabled={switchOff.isPending}
            className="rounded border border-brand bg-white px-4 py-2 font-medium text-brand disabled:opacity-60"
          >
            Keep account
          </button>
        </div>
      </div>
    </dialog>
  );
}
