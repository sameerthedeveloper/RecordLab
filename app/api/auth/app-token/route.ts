import { NextResponse } from "next/server";
import { createCustomToken } from "@/lib/server/customToken";
import { verifyUser } from "@/lib/server/userAuth";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

/**
 * Signs the iPhone app's in-app web page in as the same person, without a second login (Google refuses to run
 * inside an embedded web view). The app sends its Firebase ID token; the reply is a one-hour custom token the
 * page exchanges for a session. The app passes it in the URL fragment, which never reaches a server log.
 */
export async function POST(request: Request) {
  const user = await verifyUser(request);
  if (!user) return NextResponse.json({ error: "sign_in" }, { status: 401 });
  try {
    const token = createCustomToken(user.uid);
    if (!token) return NextResponse.json({ error: "not_configured" }, { status: 501 });
    return NextResponse.json({ token }, { headers: { "Cache-Control": "no-store" } });
  } catch (e) {
    console.error("Custom token failed:", e instanceof Error ? e.message : e);
    return NextResponse.json({ error: "failed" }, { status: 500 });
  }
}
