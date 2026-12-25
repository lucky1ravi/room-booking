/** All calls to the server go through here. */

export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
  ) {
    super(message);
  }
}

/** The server puts this value in a cookie, and wants it back with every change. */
function antiForgeryToken(): string {
  const found = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/);
  return found?.[1] ? decodeURIComponent(found[1]) : "";
}

async function call(path: string, init: RequestInit): Promise<unknown> {
  let response: Response;
  let text: string;
  try {
    response = await fetch(path, {
      credentials: "same-origin",
      signal: AbortSignal.timeout(10_000),
      ...init,
    });
    text = await response.text();
  } catch {
    throw new ApiError(0, "The connection was lost. Try again.");
  }
  const body: unknown = text ? JSON.parse(text) : null;
  // The session ended: load the page anew, which drops all data and shows the sign-in page.
  if (response.status === 401 && path !== "/api/me" && path !== "/api/sign-in") {
    window.location.assign("/");
  }
  if (!response.ok) {
    const detail = (body as { detail?: string } | null)?.detail;
    throw new ApiError(response.status, detail ?? "That didn't work. Try again.");
  }
  return body;
}

export async function get<T>(path: string): Promise<T> {
  return (await call(path, {})) as T;
}

export async function post<T>(path: string, data?: unknown): Promise<T> {
  return (await call(path, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "X-XSRF-TOKEN": antiForgeryToken(),
    },
    body: data === undefined ? undefined : JSON.stringify(data),
  })) as T;
}

/** The sign-in call takes a form, not JSON. */
export async function postForm(path: string, form: URLSearchParams): Promise<void> {
  await call(path, {
    method: "POST",
    headers: { "X-XSRF-TOKEN": antiForgeryToken() },
    body: form,
  });
}
