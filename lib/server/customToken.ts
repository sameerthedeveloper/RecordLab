import { createSign } from "node:crypto";
import { credentials } from "./firebaseAdmin";

const b64 = (v: string | Buffer) => Buffer.from(v).toString("base64url");

/**
 * A Firebase custom token for `uid`, signed with the service account (RS256) exactly as the Admin SDK does it.
 * The client exchanges it with signInWithCustomToken. Valid for one hour. Null when the service account is missing.
 */
export function createCustomToken(uid: string): string | null {
  const c = credentials();
  if (!c) return null;
  const now = Math.floor(Date.now() / 1000);
  const head = b64(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const body = b64(
    JSON.stringify({
      iss: c.clientEmail,
      sub: c.clientEmail,
      aud: "https://identitytoolkit.googleapis.com/google.identity.identitytoolkit.v1.IdentityToolkit",
      iat: now,
      exp: now + 3600,
      uid,
    })
  );
  const sig = createSign("RSA-SHA256").update(`${head}.${body}`).sign(c.privateKey);
  return `${head}.${body}.${b64(sig)}`;
}
