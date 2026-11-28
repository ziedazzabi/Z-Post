import { createHash, randomBytes } from "node:crypto";
import { initializeApp } from "firebase-admin/app";
import { FieldValue } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import * as logger from "firebase-functions/logger";
import { onDocumentCreated, onDocumentWritten } from "firebase-functions/v2/firestore";
import { HttpsError, onCall, onRequest } from "firebase-functions/v2/https";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { ALL_SECRETS, APP_RETURN_URL, REGION } from "./config";
import { composeText } from "./lib/text";
import { accountRef, db, getValidToken, loadVideo, tokenRef, videoDownloadUrl } from "./lib/store";
import { getPlatform, platforms } from "./platforms";
import { PLATFORM_IDS, PlatformId, PostDoc, TokenRecord } from "./types";

initializeApp();

const base64url = (b: Buffer) => b.toString("base64").replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const TERMINAL = new Set(["published", "draft", "failed", "skipped"]);

// ───────────────────────── Connecting accounts ─────────────────────────

/** App → returns the platform's sign-in URL. The app opens it in a browser tab. */
export const createAuthLink = onCall({ region: REGION, secrets: ALL_SECRETS }, async (req) => {
  if (!req.auth) throw new HttpsError("unauthenticated", "سجّل الدخول أولاً");
  const platform = String(req.data?.platform ?? "");
  if (!PLATFORM_IDS.includes(platform as PlatformId)) throw new HttpsError("invalid-argument", "منصة غير معروفة");

  const state = base64url(randomBytes(24));
  const codeVerifier = base64url(randomBytes(48));
  const codeChallenge = base64url(createHash("sha256").update(codeVerifier).digest());
  await db().doc(`oauthStates/${state}`).set({
    uid: req.auth.uid,
    platform,
    codeVerifier,
    createdAt: FieldValue.serverTimestamp(),
  });
  return { url: getPlatform(platform).authUrl(state, codeChallenge) };
});

/** Platform → redirects here after sign-in. Register this URL with every platform. */
export const authCallback = onRequest({ region: REGION, secrets: ALL_SECRETS }, async (req, res) => {
  const state = String(req.query.state ?? "");
  const code = String(req.query.code ?? "");
  const back = (ok: boolean, platform: string, msg = "") => {
    const url = `${APP_RETURN_URL}?${new URLSearchParams({ platform, ok: ok ? "1" : "0", msg })}`;
    res
      .status(200)
      .set("Content-Type", "text/html; charset=utf-8")
      .send(
        `<!doctype html><html dir="rtl" lang="ar"><meta name="viewport" content="width=device-width,initial-scale=1">` +
          `<body style="font-family:sans-serif;text-align:center;padding:48px">` +
          `<h2>${ok ? "تم ربط الحساب ✅" : "تعذّر ربط الحساب"}</h2><p>${escapeHtml(msg)}</p>` +
          `<p><a href="${url}" style="font-size:18px">العودة إلى Z-Post</a></p>` +
          `<script>location.href=${JSON.stringify(url)}</script></body></html>`,
      );
  };

  const stateRef = db().doc(`oauthStates/${state}`);
  const snap = state ? await stateRef.get() : undefined;
  if (!snap?.exists) return back(false, "", "انتهت صلاحية الطلب، حاول مرة أخرى");
  const { uid, platform, codeVerifier } = snap.data() as { uid: string; platform: PlatformId; codeVerifier: string };
  await stateRef.delete();

  if (req.query.error || !code) {
    return back(false, platform, String(req.query.error_description ?? req.query.error ?? "أُلغي الربط"));
  }
  try {
    const { token, account } = await getPlatform(platform).exchange(code, codeVerifier);
    await tokenRef(uid, platform).set(token);
    await accountRef(uid, platform).set({
      ...stripUndefined(account),
      connected: true,
      connectedAt: FieldValue.serverTimestamp(),
      tokenExpiresAt: token.expiresAt ?? null,
    });
    return back(true, platform, account.name);
  } catch (e) {
    logger.error("authCallback failed", { platform, error: String(e) });
    return back(false, platform, String((e as Error).message ?? e).slice(0, 200));
  }
});

export const disconnectAccount = onCall({ region: REGION }, async (req) => {
  if (!req.auth) throw new HttpsError("unauthenticated", "سجّل الدخول أولاً");
  const platform = String(req.data?.platform ?? "");
  await Promise.all([tokenRef(req.auth.uid, platform).delete(), accountRef(req.auth.uid, platform).delete()]);
  return { ok: true };
});

// ───────────────────────── Publishing ─────────────────────────

/** A new post fans out into one target document per platform. */
export const onPostCreated = onDocumentCreated({ region: REGION, document: "users/{uid}/posts/{postId}" }, async (event) => {
  const post = event.data?.data() as PostDoc | undefined;
  if (!post) return;
  const batch = db().batch();
  for (const p of post.platforms ?? []) {
    if (!PLATFORM_IDS.includes(p)) continue;
    batch.set(event.data!.ref.collection("targets").doc(p), {
      platform: p,
      status: "queued",
      attempts: 0,
      updatedAt: FieldValue.serverTimestamp(),
    });
  }
  batch.update(event.data!.ref, { status: "processing" });
  await batch.commit();
});

/** Publishes one platform whenever its target becomes "queued" (new post, or the app pressed retry). */
export const onTargetQueued = onDocumentWritten(
  {
    region: REGION,
    document: "users/{uid}/posts/{postId}/targets/{platform}",
    memory: "2GiB",
    timeoutSeconds: 540,
    secrets: ALL_SECRETS,
  },
  async (event) => {
    const after = event.data?.after;
    if (!after?.exists || after.data()?.status !== "queued") return;
    const { uid, postId, platform } = event.params as { uid: string; postId: string; platform: PlatformId };

    // Claim the job exactly once (triggers can fire more than once).
    const claimed = await db().runTransaction(async (tx) => {
      const cur = await tx.get(after.ref);
      if (cur.data()?.status !== "queued") return false;
      tx.update(after.ref, {
        status: "processing",
        attempts: FieldValue.increment(1),
        error: FieldValue.delete(),
        startedAt: FieldValue.serverTimestamp(),
      });
      return true;
    });
    if (!claimed) return;

    const postRef = db().doc(`users/${uid}/posts/${postId}`);
    try {
      const post = (await postRef.get()).data() as PostDoc;
      const p = platforms[platform];
      const token: TokenRecord = await getValidToken(uid, platform);
      const result = await p.publish({
        uid,
        postId,
        post,
        token,
        text: composeText(post, platform, p.textLimit),
        videoUrl: await videoDownloadUrl(post.storagePath),
        loadVideo: () => loadVideo(post.storagePath),
      });
      await after.ref.update({
        ...stripUndefined({ ...result }),
        finishedAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });
    } catch (e) {
      logger.error("publish failed", { uid, postId, platform, error: String(e) });
      await after.ref.update({
        status: "failed",
        error: String((e as Error).message ?? e).slice(0, 600),
        updatedAt: FieldValue.serverTimestamp(),
      });
    }
    await finishPostIfDone(uid, postId);
  },
);

async function finishPostIfDone(uid: string, postId: string) {
  const postRef = db().doc(`users/${uid}/posts/${postId}`);
  const targets = await postRef.collection("targets").get();
  const statuses = targets.docs.map((d) => String(d.data().status));
  if (!statuses.every((s) => TERMINAL.has(s))) return;

  const ok = statuses.filter((s) => s === "published" || s === "draft").length;
  const status = ok === statuses.length ? "done" : ok === 0 ? "failed" : "partial";
  const already = (await postRef.get()).data()?.notifiedStatus;
  await postRef.update({ status, finishedAt: FieldValue.serverTimestamp(), notifiedStatus: status });
  if (already === status) return;

  const title = status === "done" ? "تم النشر ✅" : status === "partial" ? "نُشر جزئياً ⚠️" : "فشل النشر ❌";
  await notify(uid, title, `نُشر على ${ok} من ${statuses.length} منصات`, { postId });
}

async function notify(uid: string, title: string, body: string, data: Record<string, string>) {
  const devices = await db().collection(`users/${uid}/devices`).get();
  const tokens = devices.docs.map((d) => d.id);
  if (!tokens.length) return;
  const res = await getMessaging().sendEachForMulticast({ tokens, notification: { title, body }, data });
  // Clean up tokens of uninstalled apps.
  await Promise.all(
    res.responses.map((r, i) =>
      !r.success && /registration-token-not-registered|invalid-argument/.test(r.error?.code ?? "")
        ? devices.docs[i].ref.delete()
        : null,
    ),
  );
}

// ───────────────────────── Maintenance ─────────────────────────

/** Keeps 60-day Instagram and Threads tokens alive. */
export const refreshTokens = onSchedule(
  { region: REGION, schedule: "every 24 hours", secrets: ALL_SECRETS, timeZone: "Asia/Dubai" },
  async () => {
    const snaps = await db().collectionGroup("platformTokens").get();
    for (const s of snaps.docs) {
      const platform = s.id as PlatformId;
      const uid = s.ref.parent.parent!.id;
      const p = platforms[platform];
      if (!p?.refresh || (platform !== "instagram" && platform !== "threads")) continue;
      try {
        const fresh = await p.refresh(s.data() as TokenRecord);
        if (fresh) {
          await s.ref.set(fresh);
          await accountRef(uid, platform).set({ tokenExpiresAt: fresh.expiresAt ?? null }, { merge: true });
        }
      } catch (e) {
        logger.warn("token refresh failed", { uid, platform, error: String(e) });
        await accountRef(uid, platform).set({ needsReconnect: true }, { merge: true });
      }
    }
    // Drop abandoned sign-in attempts older than a day.
    const old = await db()
      .collection("oauthStates")
      .where("createdAt", "<", new Date(Date.now() - 86_400_000))
      .get();
    await Promise.all(old.docs.map((d) => d.ref.delete()));
  },
);

function stripUndefined<T extends object>(o: T): T {
  return Object.fromEntries(Object.entries(o).filter(([, v]) => v !== undefined)) as T;
}

function escapeHtml(s: string) {
  return s.replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]!);
}
