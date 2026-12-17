import { useEffect, useState, useCallback, useRef } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { api, date, label, type MfeProps } from "./contract";
import { useDialogKeyboard } from "./useDialogKeyboard";
const categories = [
  "RESTOCKING",
  "EXPIRY_CHECK",
  "PRICE_UPDATE",
  "CLEANING",
  "INVENTORY_CHECK",
  "OTHER",
];
const priorities = ["LOW", "MEDIUM", "HIGH"];
const statuses = ["TODO", "IN_PROGRESS", "COMPLETED"];
interface Task {
  id: string;
  title: string;
  description: string;
  category: string;
  priority: string;
  status: string;
  assignedTo: string | null;
  assigneeName: string | null;
  createdBy: string;
  createdAt: string;
  dueDate: string | null;
  completedAt: string | null;
  version: number;
}
interface Employee {
  id: string;
  displayName: string;
}
interface Draft {
  title: string;
  description: string;
  category: string;
  priority: string;
  assignedTo: string;
  dueDate: string;
}
const empty: Draft = {
  title: "",
  description: "",
  category: "RESTOCKING",
  priority: "MEDIUM",
  assignedTo: "",
  dueDate: "",
};
export default function Tasks({ session, onUnauthorized, taskRefreshVersion = 0 }: MfeProps) {
  const manager = session.role === "MANAGER";
  const [tasks, setTasks] = useState<Task[]>([]),
    [all, setAll] = useState<Task[]>([]),
    [employees, setEmployees] = useState<Employee[]>([]);
  const [params, setParams] = useSearchParams();
  const [filters, setFilters] = useState({
    status: "",
    priority: "",
    category: "",
    assignedTo: "",
  });
  const [error, setError] = useState(""),
    [loading, setLoading] = useState(true),
    [busy, setBusy] = useState(false);
  const [editor, setEditor] = useState<Task | "new" | null>(null),
    [draft, setDraft] = useState<Draft>(empty);
  const [detail, setDetail] = useState<Task | null>(null);
  const loadSequence = useRef(0);
  const editing = useRef(false);
  editing.current = editor !== null;
  const closeDialog = useCallback(() => {
    setEditor(null);
    setDetail(null);
    setParams({});
  }, [setParams]);
  useDialogKeyboard(!!detail || !!editor, closeDialog);
  const request = useCallback(
    <T,>(path: string, init?: RequestInit) =>
      api<T>(session, onUnauthorized, path, init),
    [session, onUnauthorized],
  );
  const load = useCallback(async () => {
    const sequence = ++loadSequence.current;
    setLoading(true);
    setError("");
    try {
      const query = new URLSearchParams(
        Object.entries(filters).filter(([, v]) => v),
      ).toString();
      const [list, total] = await Promise.all([
        request<Task[]>(`/api/tasks?${query}`),
        request<Task[]>("/api/tasks"),
      ]);
      const id = params.get("task");
      const selected = id ? await request<Task>(`/api/tasks/${id}`) : null;
      if (sequence !== loadSequence.current) return;
      setTasks(list);
      setAll(total);
      if (!editing.current) setDetail(selected);
    } catch (e) {
      if (sequence === loadSequence.current) setError((e as Error).message);
    } finally {
      if (sequence === loadSequence.current) setLoading(false);
    }
  }, [filters, params, request]);
  useEffect(() => {
    void load();
  }, [load, taskRefreshVersion]);
  useEffect(() => {
    if (manager)
      request<Employee[]>("/api/employees")
        .then(setEmployees)
        .catch((e) => setError(e.message));
  }, [manager, request]);
  const edit = (task: Task | "new") => {
    setEditor(task);
    setDetail(null);
    setError("");
    setDraft(
      task === "new"
        ? empty
        : {
            title: task.title,
            description: task.description,
            category: task.category,
            priority: task.priority,
            assignedTo: task.assignedTo || "",
            dueDate: task.dueDate
              ? new Date(
                  new Date(task.dueDate).getTime() -
                    new Date(task.dueDate).getTimezoneOffset() * 60000,
                )
                  .toISOString()
                  .slice(0, 16)
              : "",
          },
    );
  };
  const mutate = async (action: () => Promise<unknown>) => {
    setBusy(true);
    setError("");
    try {
      await action();
      setEditor(null);
      await load();
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setBusy(false);
    }
  };
  const save = (event: React.FormEvent) => {
    event.preventDefault();
    if (!editor) return;
    void mutate(() =>
      request(editor === "new" ? "/api/tasks" : `/api/tasks/${editor.id}`, {
        method: editor === "new" ? "POST" : "PUT",
        body: JSON.stringify({
          ...draft,
          assignedTo: draft.assignedTo || null,
          dueDate: draft.dueDate ? new Date(draft.dueDate).toISOString() : null,
          version: editor === "new" ? null : editor.version,
        }),
      }),
    );
  };
  const exportCsv = async () => {
    setBusy(true);
    setError("");
    try {
      const query = new URLSearchParams(
        Object.entries(filters).filter(([, v]) => v),
      ).toString();
      const res = await fetch(`/api/tasks/report?${query}`, {
        headers: { Authorization: `Bearer ${session.token}` },
      });
      if (res.status === 401) onUnauthorized();
      if (!res.ok) {
        const error = await res.json().catch(() => ({}));
        throw new Error(error.message || "CSV export failed. Try again later.");
      }
      const url = URL.createObjectURL(await res.blob());
      const a = document.createElement("a");
      a.href = url;
      a.download = "retailflow-tasks.csv";
      a.click();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setBusy(false);
    }
  };
  const actions = (t: Task) => (
    <div className="actions">
      {manager && t.status !== "COMPLETED" && (
        <button className="secondary" disabled={busy} onClick={() => edit(t)}>
          Edit
        </button>
      )}
      {manager && t.status === "TODO" && (
        <button
          className="danger"
          disabled={busy}
          onClick={() => {
            if (window.confirm(`Delete “${t.title}”? This cannot be undone.`))
              void mutate(async () => {
                await request(`/api/tasks/${t.id}?version=${t.version}`, {
                  method: "DELETE",
                });
                if (detail?.id === t.id) setParams({});
              });
          }}
        >
          Delete
        </button>
      )}
      {!manager && t.status !== "COMPLETED" && (
        <button
          disabled={busy}
          onClick={() =>
            void mutate(() =>
              request(`/api/tasks/${t.id}/status`, {
                method: "PATCH",
                body: JSON.stringify({
                  status: t.status === "TODO" ? "IN_PROGRESS" : "COMPLETED",
                  version: t.version,
                }),
              }),
            )
          }
        >
          {t.status === "TODO" ? "Start task" : "Complete task"}
        </button>
      )}
    </div>
  );
  return (
    <section aria-labelledby="tasks-heading">
      <div className="page-heading">
        <div>
          <h1 id="tasks-heading">{manager ? "Tasks" : "My tasks"}</h1>
        </div>
        <div className="actions">
          <button
            className="secondary"
            disabled={loading}
            onClick={() => void load()}
          >
            Refresh
          </button>
          {manager && (
            <>
              <button
                className="secondary"
                disabled={busy}
                onClick={() => void exportCsv()}
              >
                Export CSV
              </button>
              <button onClick={() => edit("new")}>Create task</button>
            </>
          )}
        </div>
      </div>
      <div className="stats">
        {statuses.map((s) => (
          <article className="stat" key={s}>
            <span>{label(s)}</span>
            <strong>{all.filter((t) => t.status === s).length}</strong>
          </article>
        ))}
      </div>
      <div className="filters">
        {(["status", "priority", "category", "assignedTo"] as const)
          .filter((k) => manager || k !== "assignedTo")
          .map((k) => (
            <label key={k}>
              {k === "assignedTo" ? "Assignee" : label(k)}
              <select
                value={filters[k]}
                onChange={(e) =>
                  setFilters({ ...filters, [k]: e.target.value })
                }
              >
                <option value="">
                  {{status: "All statuses", priority: "All priorities", category: "All categories", assignedTo: "All employees"}[k]}
                </option>
                {k === "assignedTo"
                  ? employees.map((e) => (
                      <option key={e.id} value={e.id}>
                        {e.displayName}
                      </option>
                    ))
                  : (k === "status"
                      ? statuses
                      : k === "priority"
                        ? priorities
                        : categories
                    ).map((v) => <option key={v} value={v}>{label(v)}</option>)}
              </select>
            </label>
          ))}
      </div>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {loading ? (
        <p role="status">Loading tasks…</p>
      ) : tasks.length === 0 ? (
        <div className="empty">No tasks match these filters.</div>
      ) : (
        <div className="task-list">
          {tasks.map((t) => (
            <article className="task-card" key={t.id}>
              <div className="card-main">
                <div className="tags">
                  <span className={`badge ${t.status}`}>{label(t.status)}</span>
                  <span className={`priority ${t.priority}`}>
                    {label(t.priority)} priority
                  </span>
                </div>
                <button
                  className="title-button"
                  onClick={() => setParams({ task: t.id })}
                >
                  {t.title}
                </button>
                <p className="muted">
                  {label(t.category)} · {t.assigneeName || "Unassigned"}
                </p>
                <p className="due">Due: {date(t.dueDate)}</p>
              </div>
              {actions(t)}
            </article>
          ))}
        </div>
      )}
      {detail && (
        <div className="modal-backdrop">
          <section
            role="dialog"
            aria-modal="true"
            aria-labelledby="detail-title"
            className="modal"
          >
            <div className="page-heading">
              <h2 id="detail-title">{detail.title}</h2>
              <button
                autoFocus
                className="secondary"
                onClick={() => setParams({})}
              >
                Close
              </button>
            </div>
            <p className="description">
              {detail.description || "No description."}
            </p>
            <dl>
              <dt>Status</dt>
              <dd>{label(detail.status)}</dd>
              <dt>Category / priority</dt>
              <dd>
                {label(detail.category)} / {label(detail.priority)}
              </dd>
              <dt>Assigned to</dt>
              <dd>{detail.assigneeName || "Unassigned"}</dd>
              <dt>Created</dt>
              <dd>{date(detail.createdAt)}</dd>
              <dt>Due</dt>
              <dd>{date(detail.dueDate)}</dd>
              {detail.completedAt && (
                <>
                  <dt>Completed</dt>
                  <dd>{date(detail.completedAt)}</dd>
                </>
              )}
            </dl>
            {manager && (
              <Link to={`/activity?taskId=${detail.id}`}>
                View task activity
              </Link>
            )}
            {actions(detail)}
          </section>
        </div>
      )}
      {editor && (
        <div className="modal-backdrop">
          <section
            role="dialog"
            aria-modal="true"
            aria-labelledby="editor-title"
            className="modal"
          >
            <h2 id="editor-title">
              {editor === "new" ? "Create task" : "Edit task"}
            </h2>
            <form onSubmit={save}>
              <label>
                Title
                <input
                  autoFocus
                  required
                  maxLength={160}
                  value={draft.title}
                  onChange={(e) =>
                    setDraft({ ...draft, title: e.target.value })
                  }
                />
              </label>
              <label>
                Description
                <textarea
                  maxLength={4000}
                  value={draft.description}
                  onChange={(e) =>
                    setDraft({ ...draft, description: e.target.value })
                  }
                />
              </label>
              <div className="form-grid">
                <label>
                  Category
                  <select
                    value={draft.category}
                    onChange={(e) =>
                      setDraft({ ...draft, category: e.target.value })
                    }
                  >
                    {categories.map((v) => (
                      <option key={v} value={v}>{label(v)}</option>
                    ))}
                  </select>
                </label>
                <label>
                  Priority
                  <select
                    value={draft.priority}
                    onChange={(e) =>
                      setDraft({ ...draft, priority: e.target.value })
                    }
                  >
                    {priorities.map((v) => (
                      <option key={v} value={v}>{label(v)}</option>
                    ))}
                  </select>
                </label>
                <label>
                  Assignee
                  <select
                    disabled={editor !== "new" && editor.status !== "TODO"}
                    value={draft.assignedTo}
                    onChange={(e) =>
                      setDraft({ ...draft, assignedTo: e.target.value })
                    }
                  >
                    <option value="">Unassigned</option>
                    {employees.map((e) => (
                      <option key={e.id} value={e.id}>
                        {e.displayName}
                      </option>
                    ))}
                  </select>
                </label>
                <label>
                  Due date (local time)
                  <input
                    type="datetime-local"
                    value={draft.dueDate}
                    onChange={(e) =>
                      setDraft({ ...draft, dueDate: e.target.value })
                    }
                  />
                </label>
              </div>
              {error && (
                <p className="error" role="alert">
                  {error}
                </p>
              )}
              <div className="actions">
                <button
                  type="button"
                  className="secondary"
                  disabled={busy}
                  onClick={() => setEditor(null)}
                >
                  Cancel
                </button>
                <button disabled={busy}>
                  {busy ? "Saving…" : "Save task"}
                </button>
              </div>
            </form>
          </section>
        </div>
      )}
    </section>
  );
}
