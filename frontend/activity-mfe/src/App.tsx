import { useState, useEffect, useCallback, useRef } from "react";
import { useSearchParams } from "react-router-dom";
import { api, date, label, type MfeProps } from "./contract";
interface Activity {
  eventId: string;
  taskId: string;
  actor: string;
  type: string;
  title: string;
  timestamp: string;
  details: string;
}
export default function Activity({ session, onUnauthorized }: MfeProps) {
  const [params] = useSearchParams();
  const [taskId, setTaskId] = useState(params.get("taskId") || ""),
    [type, setType] = useState(""),
    [from, setFrom] = useState(""),
    [to, setTo] = useState("");
  const [rows, setRows] = useState<Activity[]>([]),
    [error, setError] = useState(""),
    [loading, setLoading] = useState(true);
  const loadSequence = useRef(0);
  const load = useCallback(async () => {
    const sequence = ++loadSequence.current;
    setLoading(true);
    setError("");
    try {
      const query = new URLSearchParams();
      if (taskId) query.set("taskId", taskId);
      if (type) query.set("type", type);
      if (from) query.set("from", new Date(from).toISOString());
      if (to) query.set("to", new Date(to).toISOString());
      const result = await api<Activity[]>(
          session,
          onUnauthorized,
          `/api/activity?${query}`,
        );
      if (sequence === loadSequence.current) setRows(result);
    } catch (e) {
      if (sequence === loadSequence.current) setError((e as Error).message);
    } finally {
      if (sequence === loadSequence.current) setLoading(false);
    }
  }, [session, onUnauthorized, taskId, type, from, to]);
  useEffect(() => {
    void load();
  }, [load]);
  if (session.role !== "MANAGER")
    return <p role="alert">Manager access required.</p>;
  return (
    <section>
      <div className="page-heading">
        <div>
          <h1>Activity history</h1>
          <p className="muted">
            Includes deleted tasks.
          </p>
        </div>
        <button
          className="secondary"
          onClick={() => void load()}
          disabled={loading}
        >
          Refresh
        </button>
      </div>
      <div className="filters">
        <label>
          Task ID
          <input
            value={taskId}
            onChange={(e) => setTaskId(e.target.value)}
            placeholder="All tasks"
          />
        </label>
        <label>
          Action
          <select value={type} onChange={(e) => setType(e.target.value)}>
            <option value="">All actions</option>
            {[
              "CREATED",
              "UPDATED",
              "ASSIGNED",
              "STARTED",
              "COMPLETED",
              "DELETED",
            ].map((t) => (
              <option value={`TASK_${t}`} key={t}>
                {label(t)}
              </option>
            ))}
          </select>
        </label>
        <label>
          From
          <input
            type="datetime-local"
            value={from}
            onChange={(e) => setFrom(e.target.value)}
          />
        </label>
        <label>
          To
          <input
            type="datetime-local"
            value={to}
            onChange={(e) => setTo(e.target.value)}
          />
        </label>
      </div>
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
      {loading ? (
        <p role="status">Loading activity…</p>
      ) : rows.length === 0 ? (
        <div className="empty">No activity matches these filters.</div>
      ) : (
        <ol className="timeline">
          {rows.map((r) => (
            <li key={r.eventId}>
              <div className="timeline-dot" />
              <div>
                <strong>{r.title}</strong>
                <p>
                  {r.actor} · {label(r.type.replace("TASK_", ""))}
                </p>
                <time dateTime={r.timestamp}>{date(r.timestamp)}</time>
                <details>
                  <summary>Task snapshot</summary>
                  <pre>{JSON.stringify(JSON.parse(r.details), null, 2)}</pre>
                </details>
              </div>
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}
