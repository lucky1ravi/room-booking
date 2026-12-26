import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef, type FormEvent } from "react";
import { ApiError, post } from "../../api/client";
import type { Person } from "../../api/types";
import { Button } from "../../components/Button";
import { Field } from "../../components/Field";
import { Problem } from "../../components/Problem";

/** Sets a new password for someone, who is then signed out everywhere. */
export function useSetPassword(onDone: () => void) {
  const queries = useQueryClient();
  return useMutation({
    mutationFn: ({ person, password }: { person: Person; password: string }) =>
      post<{ message: string }>(`/api/people/${person.id}/password`, { password }),
    onSuccess: onDone,
    // After the manager's own password this call finds the session ended, and shows the sign-in page.
    onSettled: () => void queries.invalidateQueries({ queryKey: ["people"] }),
    networkMode: "always",
  });
}

/** Only a refusal tells that nothing changed. After any other failure the password may be new. */
export function passwordProblem(error: Error | null): Error | null {
  if (!error) {
    return null;
  }
  if (error instanceof ApiError && error.status === 400) {
    return new Error(`${error.message} The old password still works.`);
  }
  if (error instanceof ApiError && (error.status === 404 || error.status === 409)) {
    return error;
  }
  return new Error("We can't say that the new password is saved. Check your connection, then save it again.");
}

interface Props {
  person: Person;
  setPassword: ReturnType<typeof useSetPassword>;
  onClose: () => void;
}

export function SetPasswordDialog({ person, setPassword, onClose }: Props) {
  const dialog = useRef<HTMLDialogElement>(null);
  useEffect(() => dialog.current?.showModal(), []);
  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const password = new FormData(event.currentTarget).get("password") as string;
    setPassword.mutate({ person, password });
  };
  return (
    <dialog
      ref={dialog}
      aria-labelledby="set-password-heading"
      onClose={onClose}
      // The answer of a running call must not get lost.
      onCancel={(event) => setPassword.isPending && event.preventDefault()}
      className="m-auto w-[calc(100%-1.5rem)] max-w-md rounded-md bg-white p-5 text-ink backdrop:bg-ink/55"
    >
      {/* The server says what is wrong, so the browser's own checks are off. */}
      <form noValidate onSubmit={submit} className="grid gap-3 wrap-anywhere">
        <h2 id="set-password-heading" className="text-lg font-semibold">
          New password for {person.name}
        </h2>
        <Problem error={passwordProblem(setPassword.error)} />
        <Field label="New password" name="password" autoComplete="off" />
        <p className="text-sm text-soft">
          {person.self
            ? "At least 8 characters. You are signed out everywhere, and sign in again with the new password."
            : "At least 8 characters. The person is signed out everywhere. Give them the password yourself."}
        </p>
        <div className="flex flex-wrap gap-2">
          <Button type="submit" disabled={setPassword.isPending}>
            Save password
          </Button>
          <button
            type="button"
            onClick={onClose}
            disabled={setPassword.isPending}
            className="rounded border border-brand bg-white px-4 py-2 font-medium text-brand disabled:opacity-60"
          >
            Close
          </button>
        </div>
      </form>
    </dialog>
  );
}
