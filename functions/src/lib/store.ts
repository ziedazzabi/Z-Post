import { randomUUID } from "node:crypto";
import { getFirestore } from "firebase-admin/firestore";
import { getStorage } from "firebase-admin/storage";
import { getPlatform } from "../platforms";
import { PlatformId, TokenRecord } from "../types";

export const db = () => getFirestore();

export const tokenRef = (uid: string, platform: PlatformId | string) =>
  db().doc(`tokens/${uid}/platformTokens/${platform}`);
export const accountRef = (uid: string, platform: PlatformId | string) =>
  db().doc(`users/${uid}/accounts/${platform}`);

/** Loads the token for a platform, refreshing and saving it when it is close to expiry. */
export async function getValidToken(uid: string, platform: PlatformId): Promise<TokenRecord> {
  const snap = await tokenRef(uid, platform).get();
  if (!snap.exists) throw new Error("الحساب غير مربوط — اربطه من شاشة الحسابات");
  let token = snap.data() as TokenRecord;
  const p = getPlatform(platform);
  if (p.refresh) {
    const fresh = await p.refresh(token);
    if (fresh) {
      token = fresh;
      await tokenRef(uid, platform).set(fresh);
      await accountRef(uid, platform).set({ tokenExpiresAt: fresh.expiresAt ?? null }, { merge: true });
    }
  }
  return token;
}

/** Firebase-style public download URL (token protected), so Meta can pull the video without signed-URL IAM setup. */
export async function videoDownloadUrl(storagePath: string): Promise<string> {
  const bucket = getStorage().bucket();
  const file = bucket.file(storagePath);
  const [meta] = await file.getMetadata();
  let token = String(meta.metadata?.firebaseStorageDownloadTokens ?? "").split(",")[0];
  if (!token) {
    token = randomUUID();
    await file.setMetadata({ metadata: { firebaseStorageDownloadTokens: token } });
  }
  return `https://firebasestorage.googleapis.com/v0/b/${bucket.name}/o/${encodeURIComponent(storagePath)}?alt=media&token=${token}`;
}

export async function loadVideo(storagePath: string): Promise<Buffer> {
  const [buf] = await getStorage().bucket().file(storagePath).download();
  return buf;
}
