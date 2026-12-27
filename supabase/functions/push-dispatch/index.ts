import { createClient } from "@supabase/supabase-js";
import { JWT } from "google-auth-library";
import { createHandler, type PushStore } from "./dispatch.ts";

function required(name: string): string {
  const value = Deno.env.get(name);
  if (!value) throw new Error("Missing environment variable: " + name);
  return value;
}

function readServiceAccount(): { project_id: string; client_email: string; private_key: string } {
  try {
    const value = JSON.parse(required("FIREBASE_SERVICE_ACCOUNT"));
    if (
      typeof value.project_id === "string" && value.project_id &&
      typeof value.client_email === "string" && value.client_email &&
      typeof value.private_key === "string" && value.private_key
    ) return value;
  } catch {
    // Report configuration errors without printing credential contents.
  }
  throw new Error("Invalid FIREBASE_SERVICE_ACCOUNT");
}

const account = readServiceAccount();
const client = createClient(required("SUPABASE_URL"), required("SUPABASE_SERVICE_ROLE_KEY"), {
  auth: { persistSession: false, autoRefreshToken: false },
});

const store: PushStore = {
  async message(id) {
    const { data, error } = await client.from("messages")
      .select("id,conversation_id,sender_id,cipher_suite,payload,created_at").eq("id", id)
      .maybeSingle();
    if (error) throw new Error("Message lookup failed");
    return data;
  },
  async devices(conversationId, senderId) {
    const { data: members, error: memberError } = await client.from("conversation_members")
      .select("user_id").eq("conversation_id", conversationId).neq("user_id", senderId);
    if (memberError) throw new Error("Recipient lookup failed");
    const owners = (members ?? []).map((member) => member.user_id);
    if (owners.length === 0) return [];

    const { data, error } = await client.from("devices")
      .select("id,fcm_token").in("user_id", owners);
    if (error) throw new Error("Device lookup failed");
    return data ?? [];
  },
  async remove(device) {
    const { error } = await client.from("devices").delete()
      .eq("id", device.id).eq("fcm_token", device.fcm_token);
    if (error) throw new Error("Device cleanup failed");
  },
};

const auth = new JWT({
  email: account.client_email,
  key: account.private_key,
  scopes: ["https://www.googleapis.com/auth/firebase.messaging"],
});

export default {
  fetch: createHandler({
    secret: required("PUSH_WEBHOOK_SECRET"),
    projectId: account.project_id,
    store,
    accessToken: async () => {
      const result = await auth.getAccessToken();
      if (!result.token) throw new Error("No Firebase access token");
      return result.token;
    },
    fetch,
  }),
};
