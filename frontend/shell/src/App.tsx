import {
  Component,
  lazy,
  Suspense,
  useCallback,
  useEffect,
  useState,
  type ReactNode,
} from "react";
import { Navigate, NavLink, Route, Routes } from "react-router-dom";
import { type Session } from "./contract";
import Notifications from "./Notifications";
const Tasks = lazy(() => import("tasks/App"));
const Activity = lazy(() => import("activity/App"));
class RemoteBoundary extends Component<
  { children: ReactNode },
  { error: boolean }
> {
  state = { error: false };
  static getDerivedStateFromError() {
    return { error: true };
  }
  render() {
    return this.state.error ? (
      <div className="error" role="alert">
        This page could not be loaded.{" "}
        <button onClick={() => location.reload()}>Reload</button>
      </div>
    ) : (
      this.props.children
    );
  }
}
export default function App() {
  const [session, setSession] = useState<Session | null>(null),
    [username, setUsername] = useState(""),
    [password, setPassword] = useState(""),
    [error, setError] = useState(""),
    [busy, setBusy] = useState(false);
  const [taskRefreshVersion, setTaskRefreshVersion] = useState(0);
  const refreshTasks = useCallback(() => setTaskRefreshVersion((value) => value + 1), []);
  const logout = useCallback(() => {
    setSession(null);
    setPassword("");
    setTaskRefreshVersion(0);
  }, []);
  useEffect(() => {
    if (!session) return;
    const timer = setTimeout(
      logout,
      Math.max(0, session.expiresAt * 1000 - Date.now()),
    );
    return () => clearTimeout(timer);
  }, [session, logout]);
  const login = async (event: React.FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      const res = await fetch("/api/auth/login", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ username, password }),
      });
      if (!res.ok)
        throw new Error(
          res.status === 401
            ? "Incorrect username or password."
            : "Sign in is currently unavailable.",
        );
      setSession(await res.json());
      setPassword("");
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setBusy(false);
    }
  };
  if (!session)
    return (
      <main className="login-layout">
        <div className="login-story">
          <a className="brand" href="/">
            Retail<span>Flow</span>
          </a>
          <div>
            <h1>Employee tasks</h1>
            <p>Managers assign tasks. Employees update their progress.</p>
          </div>
          <small>Local demo</small>
        </div>
        <section className="login-card">
          <h2>Sign in</h2>
          <form onSubmit={login}>
            <label>
              Username
              <input
                autoFocus
                autoComplete="username"
                required
                maxLength={80}
                value={username}
                onChange={(e) => setUsername(e.target.value)}
              />
            </label>
            <label>
              Password
              <input
                type="password"
                autoComplete="current-password"
                required
                maxLength={100}
                value={password}
                onChange={(e) => setPassword(e.target.value)}
              />
            </label>
            {error && (
              <p className="error" role="alert">
                {error}
              </p>
            )}
            <button disabled={busy}>{busy ? "Signing in…" : "Sign in"}</button>
          </form>
          <div className="demo-note">
            <strong>Local demo accounts</strong>
            <p>
              Manager: alex
              <br />
              Employees: maria, andrei, elena
              <br />
              Password for all: Demo123!
            </p>
          </div>
        </section>
      </main>
    );
  return (
    <div className="app">
      <header>
        <NavLink to="/tasks" className="brand">
          Retail<span>Flow</span>
        </NavLink>
        <nav aria-label="Main navigation">
          <NavLink to="/tasks">Tasks</NavLink>
          {session.role === "MANAGER" && (
            <NavLink to="/activity">Activity</NavLink>
          )}
        </nav>
        <div className="header-end">
          <Notifications session={session} onUnauthorized={logout} onTasksChanged={refreshTasks} />
          <div className="identity">
            <strong>{session.displayName}</strong>
            <small>
              {session.role === "MANAGER" ? "Store manager" : "Employee"}
            </small>
          </div>
          <button className="text-button" onClick={logout}>
            Sign out
          </button>
        </div>
      </header>
      <main className="workspace">
        <RemoteBoundary>
          <Suspense fallback={<p role="status">Loading page…</p>}>
            <Routes>
              <Route
                path="/tasks/*"
                element={<Tasks session={session} onUnauthorized={logout} taskRefreshVersion={taskRefreshVersion} />}
              />
              <Route
                path="/activity"
                element={
                  session.role === "MANAGER" ? (
                    <Activity session={session} onUnauthorized={logout} />
                  ) : (
                    <Navigate to="/tasks" replace />
                  )
                }
              />
              <Route path="*" element={<Navigate to="/tasks" replace />} />
            </Routes>
          </Suspense>
        </RemoteBoundary>
      </main>
      <footer>
        RetailFlow
        <span>Times are shown in your time zone.</span>
      </footer>
    </div>
  );
}
