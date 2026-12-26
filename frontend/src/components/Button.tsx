import type { ButtonHTMLAttributes } from "react";

const LOOKS = {
  main: "bg-brand text-white hover:bg-brand-dark",
  /** For a step beside the main one. */
  plain: "border border-brand bg-white text-brand",
  /** For what takes something away. */
  danger: "border border-danger bg-white text-danger",
  /** For the yes that takes it away. */
  confirm: "border border-danger bg-danger text-white",
};

export function Button({
  look = "main",
  ...props
}: ButtonHTMLAttributes<HTMLButtonElement> & { look?: keyof typeof LOOKS }) {
  return <button {...props} className={`rounded px-4 py-2 font-medium disabled:opacity-60 ${LOOKS[look]}`} />;
}
