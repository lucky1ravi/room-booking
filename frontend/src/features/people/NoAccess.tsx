export function NoAccess() {
  return (
    <div className="rounded-md border border-line bg-white p-4">
      <h1 className="text-2xl font-semibold">Only the office manager can use this page</h1>
      <p className="my-2">Adding people and adding rooms are refused for staff. Nothing was changed.</p>
      <a href="/" className="font-medium text-brand underline">
        Back to rooms
      </a>
    </div>
  );
}
