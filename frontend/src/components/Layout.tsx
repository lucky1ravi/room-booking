import type { ReactNode } from "react";
import type { Me } from "../api/types";
import { Brand } from "./Brand";
import { ErrorBoundary } from "./ErrorBoundary";

interface Props {
  me: Me;
  onSignOut: () => void;
  children: ReactNode;
}

export function Layout({ me, onSignOut, children }: Props) {
  return (
    <>
      <header className="border-b border-line bg-white">
        <div className="mx-auto flex max-w-5xl flex-wrap items-center gap-x-5 gap-y-2 px-4 py-2">
          <Brand />
          <nav aria-label="Main" className="flex flex-1 gap-1">
            <a href="/" aria-current="page" className="rounded-md bg-tint px-3 py-2 font-semibold text-brand">
              Rooms
            </a>
          </nav>
          <span className="flex flex-wrap items-center gap-2 text-sm text-soft">
            <span>
              {me.name}
              {me.role === "manager" && " (office manager)"}
            </span>
            <button type="button" onClick={onSignOut} className="underline">
              Sign out
            </button>
          </span>
        </div>
      </header>
      <main className="mx-auto max-w-5xl px-4 py-5">
        <ErrorBoundary>{children}</ErrorBoundary>
      </main>
    </>
  );
}
