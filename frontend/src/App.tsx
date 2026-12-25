import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect, useState } from "react";
import { ApiError, get, post } from "./api/client";
import type { Me } from "./api/types";
import { Layout } from "./components/Layout";
import { Problem } from "./components/Problem";
import { SignInPage } from "./features/signin/SignInPage";

export function App() {
  const queries = useQueryClient();
  const [signOutProblem, setSignOutProblem] = useState<Error | null>(null);
  const me = useQuery({
    queryKey: ["me"],
    queryFn: () => get<Me>("/api/me"),
    retry: false,
  });
  // A page that comes back from the browser's memory starts again, and asks who it is.
  useEffect(() => {
    const restored = (event: PageTransitionEvent) => {
      if (event.persisted) {
        window.location.reload();
      }
    };
    window.addEventListener("pageshow", restored);
    return () => window.removeEventListener("pageshow", restored);
  }, []);
  if (me.isPending) {
    return <p className="p-6">Loading…</p>;
  }
  if (me.error instanceof ApiError && me.error.status === 401) {
    const signedOut = new URLSearchParams(window.location.search).has("signed-out");
    const signedIn = () => {
      window.history.replaceState(null, "", "/");
      return queries.resetQueries();
    };
    return <SignInPage signedOut={signedOut} onDone={signedIn} />;
  }
  if (!me.data) {
    return <Problem error={me.error} />;
  }
  const signOut = async () => {
    try {
      await post("/api/sign-out");
    } catch {
      setSignOutProblem(new Error("You may still be signed in. Try again."));
      return;
    }
    // Loads the page anew, so that nothing of this person stays in it.
    window.location.assign("/?signed-out");
  };
  return (
    <Layout me={me.data} onSignOut={signOut}>
      <Problem error={signOutProblem} />
      <h1 className="text-2xl font-semibold">Rooms</h1>
    </Layout>
  );
}
