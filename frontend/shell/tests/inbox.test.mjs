import { test } from "node:test";
import assert from "node:assert/strict";
import { mergeInbox } from "../src/mergeInbox.ts";

test("a late REST snapshot preserves concurrent push and updates read state without duplicates", () => {
  const old = { id: "old", createdAt: "2026-11-30T12:00:00Z", readAt: null };
  const pushed = { id: "new", createdAt: "2026-11-30T12:01:00Z", readAt: null };
  const fetched = { ...old, readAt: "2026-11-30T12:02:00Z" };
  assert.deepEqual(mergeInbox([pushed, old], [fetched]), [pushed, fetched]);
  assert.deepEqual(mergeInbox([pushed, old], [pushed, fetched]), [
    pushed,
    fetched,
  ]);
});
