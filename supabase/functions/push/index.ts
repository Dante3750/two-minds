// Two Minds instant notifications.
// The database queues "what happened" in push_outbox and pokes this function; we claim what's waiting
// and hand each item to Firebase Cloud Messaging as a data message. The phone writes the words itself,
// in its own language, and applies the player's notification settings.
//
// Needs one secret (Supabase > Edge Functions > Secrets): FIREBASE_SERVICE_ACCOUNT = the whole JSON key file
// from Firebase > Project settings > Service accounts > Generate new private key.
// "Verify JWT" is off for this function: calling it only sends what is already waiting in the outbox.
import { createClient } from "jsr:@supabase/supabase-js@2";

type Row = { id: number; kind: string; data: Record<string, unknown>; tokens: string[] };
type ServiceAccount = { client_email: string; private_key: string; project_id: string };

let cached: { token: string; until: number } | null = null;

function b64url(bytes: Uint8Array | string): string {
  const s = typeof bytes === "string" ? btoa(bytes) : btoa(String.fromCharCode(...bytes));
  return s.replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

// A Google OAuth token for FCM, signed with the service account's key (RS256), cached for ~50 minutes.
async function accessToken(sa: ServiceAccount): Promise<string> {
  if (cached && cached.until > Date.now()) return cached.token;
  const now = Math.floor(Date.now() / 1000);
  const head = b64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claim = b64url(JSON.stringify({
    iss: sa.client_email, scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token", iat: now, exp: now + 3600,
  }));
  const pem = sa.private_key.replace(/-----[^-]+-----/g, "").replace(/\s+/g, "");
  const der = Uint8Array.from(atob(pem), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const sig = new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(`${head}.${claim}`)));
  const res = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: `${head}.${claim}.${b64url(sig)}` }),
  });
  if (!res.ok) throw new Error(`oauth ${res.status}`);
  const j = await res.json();
  cached = { token: j.access_token, until: Date.now() + 50 * 60 * 1000 };
  return cached.token;
}

Deno.serve(async () => {
  const raw = Deno.env.get("FIREBASE_SERVICE_ACCOUNT");
  if (!raw) return new Response("missing FIREBASE_SERVICE_ACCOUNT", { status: 500 });
  const sa = JSON.parse(raw) as ServiceAccount;
  const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, { auth: { persistSession: false } });

  const { data, error } = await db.rpc("claim_push");
  if (error) return new Response(error.message, { status: 500 });
  const rows = (data ?? []) as Row[];
  if (rows.length === 0) return new Response("0");

  const token = await accessToken(sa);
  const url = `https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`;
  let sent = 0, dropped = 0;
  await Promise.all(rows.flatMap((row) => row.tokens.map(async (to) => {
    // FCM data values must be strings
    const d: Record<string, string> = { kind: row.kind };
    for (const [k, v] of Object.entries(row.data ?? {})) if (v !== null && v !== undefined) d[k] = String(v);
    const res = await fetch(url, {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({ message: { token: to, data: d, android: { priority: "high", ttl: "3600s" } } }),
    });
    if (res.ok) { sent++; return; }
    const body = await res.text();
    // the app was uninstalled or the address changed: forget this phone
    if (res.status === 404 || body.includes("UNREGISTERED")) {
      dropped++;
      await db.rpc("drop_push_token", { p_token: to });
    } else console.error("fcm", res.status, body.slice(0, 300));
  })));
  return new Response(JSON.stringify({ items: rows.length, sent, dropped }), { headers: { "Content-Type": "application/json" } });
});
