import { useEffect, useState, useCallback } from "react";
import { Client } from "@stomp/stompjs";
import { Link } from "react-router-dom";
import { api, date, type MfeProps } from "./contract";
import { mergeInbox } from "./mergeInbox";
interface Notification {
  id: string;
  taskId: string;
  type: "TASK_ASSIGNED" | "TASK_COMPLETED";
  message: string;
  createdAt: string;
  readAt: string | null;
}
export default function Notifications({ session, onUnauthorized, onTasksChanged }: MfeProps & { onTasksChanged: () => void }) {
  const [items, setItems] = useState<Notification[]>([]),
    [open, setOpen] = useState(false),
    [error, setError] = useState(""),
    [live, setLive] = useState(false),
    [toast, setToast] = useState("");
  const reconcile = useCallback(async () => {
    try {
      const fetched = await api<Notification[]>(
        session,
        onUnauthorized,
        "/api/notifications",
      );
      setItems((current) => mergeInbox(current, fetched));
      setError("");
    } catch (e) {
      setError((e as Error).message);
    }
  }, [session, onUnauthorized]);
  useEffect(() => {
    void reconcile();
    const client = new Client({
      brokerURL: `${location.protocol === "https:" ? "wss" : "ws"}://${location.host}/ws`,
      connectHeaders: { Authorization: `Bearer ${session.token}` },
      reconnectDelay: 3000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      beforeConnect: async () => {
        if (Date.now() >= session.expiresAt * 1000) {
          await client.deactivate();
          onUnauthorized();
        }
      },
      onConnect: () => {
        setLive(true);
        client.subscribe(
          "/user/queue/notifications",
          (frame: { body: string }) => {
            try {
              const incoming = JSON.parse(frame.body) as Notification;
              setItems((old) => [
                incoming,
                ...old.filter((n) => n.id !== incoming.id),
              ]);
              setToast(incoming.message);
              if (incoming.type === "TASK_ASSIGNED" || incoming.type === "TASK_COMPLETED") onTasksChanged();
            } catch {
              setError("Could not load a notification. Refresh notifications.");
            }
          },
        );
        void reconcile();
        onTasksChanged();
      },
      onWebSocketClose: () => setLive(false),
      onStompError: () =>
        setError("Live updates are unavailable. Refresh notifications to check for changes."),
    });
    client.activate();
    return () => {
      void client.deactivate();
    };
  }, [session, onUnauthorized, reconcile, onTasksChanged]);
  useEffect(() => {
    if (!toast) return;
    const timer = setTimeout(() => setToast(""), 5000);
    return () => clearTimeout(timer);
  }, [toast]);
  const read = async (id?: string) => {
    try {
      await api(
        session,
        onUnauthorized,
        id ? `/api/notifications/${id}/read` : "/api/notifications/read-all",
        { method: "PATCH" },
      );
      await reconcile();
    } catch (e) {
      setError((e as Error).message);
    }
  };
  const unread = items.filter((n) => !n.readAt).length;
  return (
    <div className="notification-center">
      <button
        className="secondary"
        aria-expanded={open}
        aria-controls="inbox"
        onClick={() => {
          setOpen(!open);
          if (!open) void reconcile();
        }}
      >
        Notifications {unread > 0 && <span className="count">{unread}</span>}
      </button>
      {toast && (
        <div className="toast" role="status">
          {toast}
        </div>
      )}
      {open && (
        <aside id="inbox" className="inbox" aria-label="Personal notifications">
          <div className="page-heading">
            <h2>Notifications</h2>
            <button className="text-button" onClick={() => setOpen(false)}>
              Close
            </button>
          </div>
          <p className="muted">
            {live ? "Live updates connected" : "Connecting…"}
          </p>
          <div className="actions">
            <button className="text-button" onClick={() => void reconcile()}>
              Refresh
            </button>
            <button
              className="text-button"
              disabled={!unread}
              onClick={() => void read()}
            >
              Mark all read
            </button>
          </div>
          {error && (
            <p className="error" role="alert">
              {error}
            </p>
          )}
          {items.length === 0 ? (
            <p>No notifications yet.</p>
          ) : (
            <ul>
              {items.map((n) => (
                <li key={n.id} className={n.readAt ? "" : "unread"}>
                  <p>{n.message}</p>
                  <time>{date(n.createdAt)}</time>
                  <div className="actions">
                    <Link
                      to={`/tasks?task=${n.taskId}`}
                      onClick={() => setOpen(false)}
                    >
                      View task
                    </Link>
                    {!n.readAt && (
                      <button
                        className="text-button"
                        onClick={() => void read(n.id)}
                      >
                        Mark read
                      </button>
                    )}
                  </div>
                </li>
              ))}
            </ul>
          )}
        </aside>
      )}
    </div>
  );
}
