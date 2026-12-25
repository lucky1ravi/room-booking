import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";
import { App } from "../../App";

/** Answers in order, and remembers the calls. */
function server(...answers: [number, unknown][]) {
  const fetch = vi.fn((path: string, _init?: RequestInit) => {
    // The rooms page behind the sign-in asks for its day; that is not what is tested here.
    const day = { today: "2026-12-25", lastDay: "2027-01-08", now: "10:15", rooms: [] };
    const [status, body] = path.startsWith("/api/days/") ? [200, day] : (answers.shift() ?? [500, {}]);
    return Promise.resolve(new Response(JSON.stringify(body), { status }));
  });
  vi.stubGlobal("fetch", fetch);
  return fetch;
}

function open() {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <App />
    </QueryClientProvider>,
  );
}

async function signIn() {
  open();
  const user = userEvent.setup();
  await user.type(await screen.findByLabelText("Email"), "asha@example.com");
  await user.type(screen.getByLabelText("Password"), "a long test password");
  await user.click(screen.getByRole("button", { name: "Sign in" }));
  return user;
}

const ME = { name: "Asha Rao", role: "manager" };

describe("signing in", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    window.history.replaceState(null, "", "/");
  });

  it("sends a form and then shows the signed-in page", async () => {
    const fetch = server([401, {}], [200, null], [200, ME]);
    await signIn();
    expect(await screen.findByText("Asha Rao (office manager)")).toBeDefined();
    expect(screen.getByRole("navigation", { name: "Main" })).toBeDefined();
    expect(String(fetch.mock.calls[1]?.[1]?.body)).toBe(
      "email=asha%40example.com&password=a+long+test+password",
    );
  });

  it("says when the email or password is wrong", async () => {
    server([401, {}], [401, { detail: "Email or password is wrong" }]);
    await signIn();
    expect((await screen.findByRole("alert")).textContent).toBe("Email or password is wrong");
  });

  it("says who to ask for an account", async () => {
    server([401, {}]);
    open();
    expect(await screen.findByText(/No account yet\? The office manager adds you/)).toBeDefined();
    expect(screen.queryByRole("status")).toBeNull();
  });

  it("loads the page anew after signing out, and says so", async () => {
    const assign = vi.fn();
    server([401, {}], [200, null], [200, ME], [200, null]);
    const user = await signIn();
    vi.stubGlobal("location", { search: "", assign });
    await user.click(await screen.findByRole("button", { name: "Sign out" }));
    expect(assign).toHaveBeenCalledWith("/?signed-out");
  });

  it("confirms the sign-out until the next sign-in", async () => {
    window.history.replaceState(null, "", "/?signed-out");
    server([401, {}], [200, null], [200, ME]);
    open();
    expect((await screen.findByRole("status")).textContent).toBe("You are signed out.");
    const user = userEvent.setup();
    await user.type(screen.getByLabelText("Email"), "asha@example.com");
    await user.type(screen.getByLabelText("Password"), "a long test password");
    await user.click(screen.getByRole("button", { name: "Sign in" }));
    expect(await screen.findByText("Asha Rao (office manager)")).toBeDefined();
    expect(window.location.search).toBe("");
  });

  it("warns when signing out fails", async () => {
    server([401, {}], [200, null], [200, ME], [500, {}]);
    const user = await signIn();
    await user.click(await screen.findByRole("button", { name: "Sign out" }));
    expect((await screen.findByRole("alert")).textContent).toBe(
      "You may still be signed in. Try again.",
    );
  });
});
