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
  const pages = [
    ["/", "Rooms"],
    ["/my-bookings", "My bookings"],
  ];
  if (me.role === "manager") {
    pages.push(["/rooms", "Manage rooms"], ["/people", "People"]);
  }
  const path = window.location.pathname;
  const shown = pages.some(([address]) => address === path) ? path : "/";
  return (
    <>
      <header className="border-b border-line bg-white">
        <div className="mx-auto flex max-w-5xl flex-wrap items-center gap-x-5 gap-y-2 px-4 py-2">
          <Brand />
          {/* On narrow screens the menu has its own full-width row, after the brand and the name. */}
          <nav
            aria-label="Main"
            className="flex flex-1 flex-wrap gap-1 max-[761px]:order-1 max-[761px]:-mx-2 max-[761px]:flex-[0_0_calc(100%+16px)] max-[761px]:flex-nowrap max-[761px]:justify-between max-[761px]:gap-0"
          >
            {pages.map(([address, name]) => {
              const current = address === shown;
              return (
                <a
                  key={address}
                  href={address}
                  aria-current={current ? "page" : undefined}
                  className={`rounded-md px-3 py-2 max-[761px]:min-w-0 max-[761px]:flex-auto max-[761px]:px-0.5 max-[761px]:text-center max-[761px]:text-sm max-[761px]:whitespace-nowrap ${current ? "bg-tint font-semibold text-brand" : ""}`}
                >
                  {name}
                </a>
              );
            })}
          </nav>
          <span className="flex min-w-0 flex-wrap items-center gap-2 text-sm text-soft">
            {/* A long name without spaces breaks, so that the screen doesn't scroll sideways. */}
            <span className="min-w-0 wrap-anywhere">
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
