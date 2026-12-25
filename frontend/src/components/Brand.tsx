/** The product's mark and name. */
export function Brand() {
  return (
    <span className="flex items-center gap-2 text-lg font-bold text-brand">
      <svg width="26" height="26" viewBox="0 0 26 26" aria-hidden="true">
        <rect x="4" y="2" width="18" height="22" rx="2" className="fill-brand" />
        <path d="M8 5l10 2v15l-10-1z" fill="#e8f3ed" />
        <circle cx="15" cy="14" r="1.4" className="fill-brand" />
      </svg>
      Room Booking
    </span>
  );
}
