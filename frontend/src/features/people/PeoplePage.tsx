import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { FormEvent } from "react";
import { ApiError, get, post } from "../../api/client";
import type { Person } from "../../api/types";
import { Button } from "../../components/Button";
import { Field } from "../../components/Field";
import { Problem } from "../../components/Problem";

/** A refusal means that nothing was saved. Any other failure doesn't tell. */
function refusal(error: Error | null): Error | null {
  if (error instanceof ApiError && (error.status === 400 || error.status === 409)) {
    return new Error(`${error.message} No account was made.`);
  }
  return error;
}

function AddPerson() {
  const queries = useQueryClient();
  const add = useMutation({
    mutationFn: (form: HTMLFormElement) =>
      post<Person>("/api/people", Object.fromEntries(new FormData(form))),
    onSuccess: (_person, form) => form.reset(),
    onSettled: () => queries.invalidateQueries({ queryKey: ["people"] }),
    networkMode: "always",
  });
  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    add.mutate(event.currentTarget);
  };
  return (
    // The server says what is wrong, so the browser's own checks are off.
    <form noValidate onSubmit={submit} className="grid gap-3 rounded-md border border-line bg-white p-4">
      <h2 className="text-lg font-semibold">Add a person</h2>
      <Field label="Name" name="name" autoComplete="off" />
      <Field label="Email" name="email" type="email" autoComplete="off" />
      <Field label="First password" name="password" autoComplete="off" />
      <p className="text-sm text-soft">
        At least 8 characters. Give it to the person yourself; the app sends no email.
      </p>
      <Problem error={refusal(add.error)} />
      {add.data && (
        <p role="status" className="rounded-md border border-brand/40 bg-tint px-3 py-2 wrap-anywhere">
          {add.data.name} can now sign in with {add.data.email} and the first password.
        </p>
      )}
      <Button type="submit" disabled={add.isPending}>
        Add person
      </Button>
    </form>
  );
}

export function PeoplePage() {
  const people = useQuery({
    queryKey: ["people"],
    queryFn: () => get<Person[]>("/api/people"),
    retry: false,
    networkMode: "always",
  });
  return (
    <>
      <h1 className="text-2xl font-semibold">People</h1>
      <div className="mt-4 grid items-start gap-5 md:grid-cols-[minmax(0,1fr)_20rem]">
        <div className="rounded-md border border-line bg-white px-4 py-2">
          {people.isPending && <p>Loading…</p>}
          <Problem error={people.error} />
          <ul className="divide-y divide-line">
            {people.data?.map((person) => (
              <li key={person.id} className="py-2 wrap-anywhere">
                <strong>{person.name}</strong>
                {!person.active && <span className="ml-2 text-sm text-danger">Switched off</span>}
                <br />
                <span className="text-sm text-soft">
                  {person.email}
                  {person.role === "manager" && " · Office manager"}
                </span>
              </li>
            ))}
          </ul>
        </div>
        <AddPerson />
      </div>
    </>
  );
}
