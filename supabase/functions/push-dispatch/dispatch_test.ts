import { strict as assert } from "node:assert";
import {
  createHandler,
  type Dependencies,
  type DeviceRow,
  type MessageRow,
  type PushStore,
} from "./dispatch.ts";

const secret = "test-shared-secret-".repeat(4);
const message: MessageRow = {
  id: "90000000-0000-4000-8000-000000000001",
  conversation_id: "90000000-0000-4000-8000-000000000002",
  sender_id: "90000000-0000-4000-8000-000000000003",
};
const device: DeviceRow = { id: "device-1", fcm_token: "token-1" };
const event = {
  type: "INSERT",
  schema: "public",
  table: "messages",
  record: { id: message.id },
};

class FakeStore implements PushStore {
  row: MessageRow | null = message;
  entries: DeviceRow[] = [device];
  removed: DeviceRow[] = [];
  lookups = 0;
  recipients: string[] = [];

  async message(id: string) {
    this.lookups++;
    assert.equal(id, message.id);
    return this.row;
  }
  async devices(conversation: string, sender: string) {
    this.recipients = [conversation, sender];
    return this.entries;
  }
  async remove(value: DeviceRow) {
    this.removed.push(value);
  }
}

function fixture(status = 200, body: unknown = { name: "sent" }) {
  const store = new FakeStore();
  const calls: { url: string; init: RequestInit }[] = [];
  const tokens = { count: 0 };
  const deps: Dependencies = {
    secret,
    projectId: "test-project",
    store,
    accessToken: () => {
      tokens.count++;
      return Promise.resolve("test-oauth");
    },
    fetch: (input, init) => {
      calls.push({ url: String(input), init: init ?? {} });
      return Promise.resolve(Response.json(body, { status }));
    },
  };
  return { store, calls, tokens, deps };
}

function request(body: unknown = event, key: string | null = secret) {
  const headers = new Headers({ "Content-Type": "application/json" });
  if (key !== null) headers.set("x-webhook-secret", key);
  return new Request("http://localhost/push-dispatch", {
    method: "POST",
    headers,
    body: JSON.stringify(body),
  });
}

function fcmError(code: string) {
  return {
    error: {
      details: [{
        "@type": "type.googleapis.com/google.firebase.fcm.v1.FcmError",
        errorCode: code,
      }],
    },
  };
}

Deno.test("rejects methods other than POST", async () => {
  const f = fixture();
  const response = await createHandler(f.deps)(new Request("http://localhost"));
  assert.equal(response.status, 405);
  assert.equal(f.store.lookups, 0);
});

for (const key of [null, "wrong-secret"]) {
  Deno.test("rejects webhook secret: " + String(key), async () => {
    const f = fixture();
    const response = await createHandler(f.deps)(request(event, key));
    assert.equal(response.status, 401);
    assert.equal(f.store.lookups, 0);
    assert.equal(f.calls.length, 0);
  });
}

Deno.test("rejects malformed JSON", async () => {
  const f = fixture();
  const response = await createHandler(f.deps)(
    new Request("http://localhost", {
      method: "POST",
      headers: { "x-webhook-secret": secret },
      body: "{",
    }),
  );
  assert.equal(response.status, 400);
  assert.equal(f.store.lookups, 0);
});

for (
  const [name, body] of [
    ["event type", { ...event, type: "UPDATE" }],
    ["schema", { ...event, schema: "private" }],
    ["table", { ...event, table: "profiles" }],
    ["UUID", { ...event, record: { id: "bad-id" } }],
  ] as const
) {
  Deno.test("rejects invalid " + name, async () => {
    const f = fixture();
    const response = await createHandler(f.deps)(request(body));
    assert.equal(response.status, 400);
    assert.equal(f.store.lookups, 0);
  });
}

Deno.test("skips a message that no longer exists", async () => {
  const f = fixture();
  f.store.row = null;
  const response = await createHandler(f.deps)(request());
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), { skipped: "message_not_found" });
  assert.equal(f.tokens.count, 0);
  assert.equal(f.calls.length, 0);
});

Deno.test("skips OAuth and FCM when recipients have no devices", async () => {
  const f = fixture();
  f.store.entries = [];
  const response = await createHandler(f.deps)(request());
  assert.deepEqual(await response.json(), { sent: 0, removed: 0, failed: 0 });
  assert.equal(f.tokens.count, 0);
  assert.equal(f.calls.length, 0);
});

Deno.test("sends high-priority data containing only stored message IDs", async () => {
  const f = fixture();
  const response = await createHandler(f.deps)(request({
    ...event,
    record: { id: message.id, conversation_id: "spoofed", sender_id: "spoofed", text: "private" },
  }));
  assert.equal(response.status, 200);
  assert.deepEqual(f.store.recipients, [message.conversation_id, message.sender_id]);
  assert.equal(f.calls.length, 1);
  assert.equal(
    f.calls[0].url,
    "https://fcm.googleapis.com/v1/projects/test-project/messages:send",
  );
  assert.equal(new Headers(f.calls[0].init.headers).get("Authorization"), "Bearer test-oauth");
  assert.deepEqual(JSON.parse(String(f.calls[0].init.body)), {
    message: {
      token: device.fcm_token,
      data: {
        type: "message_created",
        conversationId: message.conversation_id,
        messageId: message.id,
      },
      android: { priority: "HIGH" },
    },
  });
  assert.deepEqual(await response.json(), { sent: 1, removed: 0, failed: 0 });
  assert.equal(f.store.removed.length, 0);
});

Deno.test("removes exactly the old row and token after UNREGISTERED", async () => {
  const f = fixture(404, fcmError("UNREGISTERED"));
  const response = await createHandler(f.deps)(request());
  assert.equal(response.status, 200);
  assert.deepEqual(f.store.removed, [device]);
  assert.deepEqual(await response.json(), { sent: 0, removed: 1, failed: 0 });
});

for (
  const [status, body] of [
    [404, { error: { status: "NOT_FOUND" } }],
    [400, fcmError("INVALID_ARGUMENT")],
    [403, fcmError("SENDER_ID_MISMATCH")],
    [503, { error: { status: "UNAVAILABLE" } }],
  ] as const
) {
  Deno.test("retains devices for FCM failure " + status, async () => {
    const f = fixture(status, body);
    const response = await createHandler(f.deps)(request());
    assert.equal(response.status, 502);
    assert.equal(f.store.removed.length, 0);
    assert.deepEqual(await response.json(), { sent: 0, removed: 0, failed: 1 });
  });
}

Deno.test("a failed recipient does not block another recipient", async () => {
  const f = fixture();
  f.store.entries = [device, { id: "device-2", fcm_token: "token-2" }];
  let attempts = 0;
  f.deps.fetch = () => {
    attempts++;
    return Promise.resolve(Response.json({}, { status: attempts === 1 ? 503 : 200 }));
  };
  const response = await createHandler(f.deps)(request());
  assert.equal(attempts, 2);
  assert.deepEqual(await response.json(), { sent: 1, removed: 0, failed: 1 });
});

Deno.test("network failure retains the device", async () => {
  const f = fixture();
  f.deps.fetch = () => Promise.reject(new Error("network failed"));
  const response = await createHandler(f.deps)(request());
  assert.equal(response.status, 502);
  assert.equal(f.store.removed.length, 0);
});

Deno.test("database failure returns a sanitized response", async () => {
  const f = fixture();
  f.store.message = () => Promise.reject(new Error("sensitive database details"));
  const response = await createHandler(f.deps)(request());
  assert.equal(response.status, 503);
  assert.deepEqual(await response.json(), { error: "dispatch_failed" });
  assert.equal(f.calls.length, 0);
});

Deno.test("OAuth failure returns no credential contents", async () => {
  const f = fixture();
  f.deps.accessToken = () => Promise.reject(new Error("private-key-contents"));
  const original = console.error;
  const logs: unknown[][] = [];
  console.error = (...args) => {
    logs.push(args);
  };
  try {
    const response = await createHandler(f.deps)(request());
    assert.equal(response.status, 503);
    assert.deepEqual(await response.json(), { error: "dispatch_failed" });
    assert.equal(f.store.removed.length, 0);
    assert.equal(JSON.stringify(logs).includes("private-key-contents"), false);
  } finally {
    console.error = original;
  }
});
