export interface InboxEntry {
  id: string;
  createdAt: string;
}

// Preserve pushes received while an older REST snapshot was in flight.
// REST overrides existing IDs so read-state changes remain authoritative.
export function mergeInbox<T extends InboxEntry>(
  current: T[],
  fetched: T[],
): T[] {
  const byId = new Map(current.map((item) => [item.id, item]));
  fetched.forEach((item) => byId.set(item.id, item));
  return [...byId.values()].sort(
    (a, b) =>
      b.createdAt.localeCompare(a.createdAt) || a.id.localeCompare(b.id),
  );
}
