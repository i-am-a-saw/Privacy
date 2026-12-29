import { Webhook } from "npm:standardwebhooks@1.0.0";

type SmsHook = {
  user?: { phone?: string };
  sms?: { phone?: string; otp?: string };
};

/** Verifies the Supabase Auth webhook and submits its sign-in code to SMSPILOT. */
Deno.serve(async (request) => {
  if (request.method !== "POST") {
    return Response.json({}, { status: 405 });
  }

  const secret = Deno.env.get("SEND_SMS_HOOK_SECRET");
  const apiKey = Deno.env.get("SMSPILOT_API_KEY");
  if (!secret || !apiKey) {
    return Response.json({}, { status: 500 });
  }

  let event: SmsHook;
  try {
    const webhook = new Webhook(secret.replace(/^v1,whsec_/, ""));
    event = webhook.verify(
      await request.text(),
      Object.fromEntries(request.headers),
    ) as SmsHook;
  } catch {
    return Response.json({}, { status: 401 });
  }

  const number = (event.sms?.phone ?? event.user?.phone)?.replace(/^\+/, "");
  const otp = event.sms?.otp;
  if (!number || !/^79\d{9}$/.test(number) || !otp || !/^\d{6}$/.test(otp)) {
    return Response.json({
      error: { http_code: 400, message: "Invalid SMS number or code." },
    }, { status: 400 });
  }

  const body = new URLSearchParams({
    apikey: apiKey,
    to: number,
    from: "Privacy",
    send: `${otp} is your code for Privacy`,
    format: "json",
  });

  try {
    const response = await fetch("https://smspilot.ru/api.php", {
      method: "POST",
      body,
      signal: AbortSignal.timeout(3500),
    });
    const result = await response.json();
    const message = result.send?.[0];
    const status = Number(message?.status ?? -1);

    if (
      response.ok && !result.error && !message?.error && message?.server_id &&
      status === 0
    ) {
      return Response.json({});
    }

    console.warn("SMSPILOT rejected request", {
      httpStatus: response.status,
      providerCode: Number(result.error?.code ?? message?.error ?? -1),
      status,
    });
  } catch {
    console.warn("SMSPILOT response unavailable");
  }

  return Response.json({
    error: { http_code: 502, message: "SMS delivery request failed." },
  }, { status: 502 });
});
