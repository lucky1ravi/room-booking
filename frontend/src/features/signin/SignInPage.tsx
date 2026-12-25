import { useMutation } from "@tanstack/react-query";
import type { FormEvent } from "react";
import { postForm } from "../../api/client";
import { Brand } from "../../components/Brand";
import { Button } from "../../components/Button";
import { Field } from "../../components/Field";
import { Problem } from "../../components/Problem";

interface Props {
  signedOut: boolean;
  onDone: () => void;
}

export function SignInPage({ signedOut, onDone }: Props) {
  const signIn = useMutation({
    mutationFn: (form: URLSearchParams) => postForm("/api/sign-in", form),
    onSuccess: onDone,
  });
  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    signIn.mutate(
      new URLSearchParams({
        email: String(form.get("email")),
        password: String(form.get("password")),
      }),
    );
  };
  return (
    <main className="mx-auto mt-10 max-w-sm px-4">
      <Brand />
      <form onSubmit={submit} className="mt-4 grid gap-3 rounded-md border border-line bg-white p-4">
        <h1 className="text-2xl font-semibold">Sign in</h1>
        {signedOut && signIn.isIdle && (
          <p role="status" className="rounded-md border border-brand/40 bg-tint px-3 py-2">
            You are signed out.
          </p>
        )}
        <Problem error={signIn.error} />
        <Field label="Email" name="email" type="email" autoComplete="username" required />
        <Field
          label="Password"
          name="password"
          type="password"
          autoComplete="current-password"
          required
        />
        <Button type="submit" disabled={signIn.isPending}>
          Sign in
        </Button>
      </form>
      <p className="mt-3 text-sm text-soft">
        No account yet? The office manager adds you and gives you your first password.
      </p>
    </main>
  );
}
