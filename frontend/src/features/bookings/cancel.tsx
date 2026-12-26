import { useMutation, useQueryClient } from "@tanstack/react-query";
import { post } from "../../api/client";
import { Button } from "../../components/Button";
import { Problem } from "../../components/Problem";

/** Cancels a booking, and then loads again what shows bookings, also after a refusal. */
export function useCancel(onStart?: () => void) {
  const queries = useQueryClient();
  return useMutation({
    mutationFn: (id: number) => post<{ message: string }>(`/api/bookings/${id}/cancel`),
    onMutate: () => onStart?.(),
    onSettled: () => {
      void queries.invalidateQueries({ queryKey: ["day"] });
      void queries.invalidateQueries({ queryKey: ["my-bookings"] });
    },
    networkMode: "always",
  });
}

export type Cancel = ReturnType<typeof useCancel>;

export function CancelAnswer({ cancel }: { cancel: Cancel }) {
  return (
    <>
      <Problem error={cancel.error} />
      {cancel.data && (
        <p role="status" className="mt-3 rounded-md border border-brand/40 bg-tint px-3 py-2 wrap-anywhere">
          {cancel.data.message}
        </p>
      )}
    </>
  );
}

/** The cancel button of a booking, or why there is none. */
interface Props {
  id: number;
  title: string;
  started: boolean;
  cancel: Cancel;
}

export function CancelButton({ id, title, started, cancel }: Props) {
  if (started) {
    return <span className="self-center text-sm text-soft">Started, can't be cancelled</span>;
  }
  return (
    <span className="self-center">
      <Button
        type="button"
        look="danger"
        aria-label={`Cancel ${title}`}
        disabled={cancel.isPending}
        onClick={() => cancel.mutate(id)}
      >
        Cancel
      </Button>
    </span>
  );
}
