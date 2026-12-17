import { test } from "node:test";
import assert from "node:assert/strict";
import { api } from "../src/contract.ts";
const session = { token: "private-demo-token" };
test("bearer header, JSON result, and logout on 401", async () => {
  const original = globalThis.fetch;
  try {
    globalThis.fetch = async (path, init) => {
      assert.equal(path, "/api/tasks");
      assert.equal(init.headers.Authorization, "Bearer private-demo-token");
      return new Response('[{"id":"1"}]', { status: 200 });
    };
    assert.deepEqual(
      await api(session, () => assert.fail("unexpected logout"), "/api/tasks"),
      [{ id: "1" }],
    );
    let logouts = 0;
    globalThis.fetch = async () =>
      new Response('{"message":"Unauthorized"}', { status: 401 });
    await assert.rejects(
      () => api(session, () => logouts++, "/api/tasks"),
      /Unauthorized/,
    );
    assert.equal(logouts, 1);
    globalThis.fetch = async () => new Response(null, { status: 204 });
    assert.equal(
      await api(session, () => {}, "/read", { method: "PATCH" }),
      undefined,
    );
    globalThis.fetch = async () =>
      new Response("gateway unavailable", { status: 503 });
    await assert.rejects(() => api(session, () => {}, "/api/tasks"), /503/);
  } finally {
    globalThis.fetch = original;
  }
});
