import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState, type FormEvent } from "react";
import { ApiError, get, post } from "../../api/client";
import type { Person } from "../../api/types";
import { Button } from "../../components/Button";
import { Field } from "../../components/Field";
import { Problem } from "../../components/Problem";
import { passwordProblem, SetPasswordDialog, useSetPassword } from "./setPassword";
import { SwitchOffDialog, switchOffProblem, useSwitchOff } from "./switchOff";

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
  // The number of the account that the manager is asked about.
  const [asked, setAsked] = useState<number>();
  const switchOff = useSwitchOff(() => setAsked(undefined));
  // Switched off in the meantime means that there is nothing left to ask.
  const leaver = people.data?.find((one) => one.id === asked && one.active);
  // The number of the account that gets a new password.
  const [renewed, setRenewed] = useState<number>();
  const setPassword = useSetPassword(() => setRenewed(undefined));
  const forgetful = people.data?.find((one) => one.id === renewed && one.active);
  // Takes away what the last step said, before the next one.
  const clear = () => {
    switchOff.reset();
    setPassword.reset();
  };
  const ask = (id: number) => {
    clear();
    setAsked(id);
  };
  const askPassword = (id: number) => {
    clear();
    setRenewed(id);
  };
  return (
    <>
      <h1 className="text-2xl font-semibold">People</h1>
      {!leaver && <Problem error={switchOffProblem(switchOff.error)} />}
      {!forgetful && <Problem error={passwordProblem(setPassword.error)} />}
      {[switchOff.data, setPassword.data].map(
        (done) =>
          done && (
            <p
              key={done.message}
              role="status"
              className="mt-3 rounded-md border border-brand/40 bg-tint px-3 py-2 wrap-anywhere"
            >
              {done.message}
            </p>
          ),
      )}
      <div className="mt-4 grid items-start gap-5 md:grid-cols-[minmax(0,1fr)_20rem]">
        <div className="rounded-md border border-line bg-white px-4 py-2">
          {people.isPending && <p>Loading…</p>}
          <Problem error={people.error} />
          <ul className="divide-y divide-line">
            {people.data?.map((person) => (
              <li key={person.id} className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1 py-2">
                <span className="min-w-0 flex-1 basis-48 wrap-anywhere">
                  <strong>{person.name}</strong>
                  {!person.active && <span className="ml-2 text-sm text-danger">Switched off</span>}
                  <br />
                  <span className="text-sm text-soft">
                    {person.email}
                    {person.role === "manager" && " · Office manager"}
                  </span>
                </span>
                {person.active && (
                  <span className="flex flex-wrap items-center gap-2">
                    <Button
                      type="button"
                      look="plain"
                      aria-label={`Set password for ${person.name}`}
                      onClick={() => askPassword(person.id)}
                    >
                      Set password
                    </Button>
                    {person.self ? (
                      <span className="text-sm text-soft">You can't switch off your own account</span>
                    ) : (
                      <Button
                        type="button"
                        look="danger"
                        aria-label={`Switch off ${person.name}`}
                        onClick={() => ask(person.id)}
                      >
                        Switch off
                      </Button>
                    )}
                  </span>
                )}
              </li>
            ))}
          </ul>
        </div>
        <AddPerson />
      </div>
      {leaver && <SwitchOffDialog person={leaver} switchOff={switchOff} onClose={() => setAsked(undefined)} />}
      {forgetful && (
        <SetPasswordDialog person={forgetful} setPassword={setPassword} onClose={() => setRenewed(undefined)} />
      )}
    </>
  );
}
