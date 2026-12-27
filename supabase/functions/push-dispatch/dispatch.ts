import { Buffer } from "node:buffer";
import { timingSafeEqual } from "node:crypto";

export interface MessageRow {
  id: string;
  conversation_id: string;
  sender_id: string;
  cipher_suite: string;
  payload: string;
  created_at: string;
}

export interface DeviceRow {
  id: string;
  fcm_token: string;
}

export interface PushStore {
  message(id: string): Promise<MessageRow | null>;
  devices(conversationId: string, senderId: string): Promise<DeviceRow[]>;
  remove(device: DeviceRow): Promise<void>;
}

export interface Dependencies {
  secret: string;
  projectId: string;
  store: PushStore;
  accessToken(): Promise<string>;
  fetch: typeof fetch;
}

const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

function record(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function messageId(value: unknown): string | null {
  if (
    !record(value) || value.type !== "INSERT" ||
    value.schema !== "public" || value.table !== "messages" ||
    !record(value.record) || typeof value.record.id !== "string"
  ) return null;
  return uuid.test(value.record.id) ? value.record.id : null;
}

function authorized(actual: string | null, expected: string): boolean {
  if (!actual) return false;
  const encoder = new TextEncoder();
  const a = encoder.encode(actual);
  const b = encoder.encode(expected);
  return a.length === b.length && timingSafeEqual(a, b);
}

function unregistered(value: unknown): boolean {
  if (!record(value) || !record(value.error)) return false;
  const details = value.error.details;
  return Array.isArray(details) && details.some((item) =>
    record(item) &&
    item["@type"] === "type.googleapis.com/google.firebase.fcm.v1.FcmError" &&
    item.errorCode === "UNREGISTERED"
  );
}

function json(body: Record<string, unknown>, status = 200): Response {
  return Response.json(body, { status, headers: { "Cache-Control": "no-store" } });
}

const PUSH_DATA_BUDGET = 4_000;
const MAX_ENVELOPE_HEX_LENGTH = 6_000;
const hexBytes = /^(?:[0-9a-f]{2})+$/i;

/** Includes the stored A1 envelope when the serialized data fits the FCM budget. */
function pushData(message: MessageRow): Record<string, string> {
  const routing = {
    type: "message_created",
    conversationId: message.conversation_id,
    messageId: message.id,
  };

  if (message.cipher_suite !== "a1-v1" || !message.payload.startsWith("\\x")) {
    return routing;
  }

  const hex = message.payload.slice(2);
  if (hex.length > MAX_ENVELOPE_HEX_LENGTH || !hexBytes.test(hex)) {
    return routing;
  }

  const encrypted = {
    ...routing,
    envelope: Buffer.from(hex, "hex").toString("base64"),
    createdAt: message.created_at,
  };

  const size = new TextEncoder().encode(JSON.stringify(encrypted)).byteLength;
  return size <= PUSH_DATA_BUDGET ? encrypted : routing;
}

export function createHandler(deps: Dependencies) {
  if (deps.secret.length < 32) throw new Error("Webhook secret is too short");

  return async (request: Request): Promise<Response> => {
    if (request.method !== "POST") {
      return new Response(null, { status: 405, headers: { Allow: "POST" } });
    }
    if (!authorized(request.headers.get("x-webhook-secret"), deps.secret)) {
      return json({ error: "unauthorized" }, 401);
    }

    let event: unknown;
    try {
      event = await request.json();
    } catch {
      return json({ error: "invalid_json" }, 400);
    }
    const id = messageId(event);
    if (!id) return json({ error: "invalid_event" }, 400);

    let stage = "message_lookup";
    try {
      const message = await deps.store.message(id);
      if (!message) return json({ skipped: "message_not_found" });

      stage = "device_lookup";
      const devices = await deps.store.devices(message.conversation_id, message.sender_id);
      if (devices.length === 0) return json({ sent: 0, removed: 0, failed: 0 });

      stage = "firebase_auth";
      const token = await deps.accessToken();
      let sent = 0;
      let removed = 0;
      let failed = 0;

      const data = pushData(message);

      for (const device of devices) {
        try {
          const response = await deps.fetch(
            "https://fcm.googleapis.com/v1/projects/" +
              encodeURIComponent(deps.projectId) + "/messages:send",
            {
              method: "POST",
              headers: {
                Authorization: "Bearer " + token,
                "Content-Type": "application/json",
              },
              body: JSON.stringify({
                message: {
                  token: device.fcm_token,
                  data: data,
                  android: { priority: "HIGH" },
                },
              }),
              signal: AbortSignal.timeout(10_000),
            },
          );
          const result: unknown = await response.json().catch(() => null);
          if (response.ok) {
            sent++;
          } else if (response.status === 404 && unregistered(result)) {
            await deps.store.remove(device);
            removed++;
          } else {
            console.warn("FCM send rejected", { status: response.status });
            failed++;
          }
        } catch {
          failed++;
        }
      }

      console.info("push-dispatch", { sent, removed, failed });
      return json({ sent, removed, failed }, failed > 0 ? 502 : 200);
    } catch {
      console.error("push-dispatch failed", { stage });
      return json({ error: "dispatch_failed" }, 503);
    }
  };
}
