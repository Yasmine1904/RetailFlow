export interface Session {
  token: string;
  expiresAt: number;
  userId: string;
  username: string;
  displayName: string;
  role: "MANAGER" | "EMPLOYEE";
}
export interface MfeProps {
  session: Session;
  onUnauthorized: () => void;
  taskRefreshVersion?: number;
}
export async function api<T>(
  session: Session,
  onUnauthorized: () => void,
  path: string,
  init: RequestInit = {},
): Promise<T> {
  const response = await fetch(path, {
    ...init,
    headers: {
      "Content-Type": "application/json",
      ...init.headers,
      Authorization: `Bearer ${session.token}`,
    },
  });
  if (response.status === 401) onUnauthorized();
  if (!response.ok) {
    const error = await response.json().catch(() => ({}));
    throw new Error(error.message || `Request failed (${response.status})`);
  }
  return response.status === 204 ? (undefined as T) : response.json();
}
export const label = (value: string) =>
  value === "TODO" ? "To do" : value
    .toLowerCase()
    .replaceAll("_", " ")
    .replace(/^./, (c) => c.toUpperCase());
export const date = (value: string | null) =>
  value
    ? new Intl.DateTimeFormat("en-GB", {
        dateStyle: "medium",
        timeStyle: "short",
      }).format(new Date(value))
    : "No due date";
