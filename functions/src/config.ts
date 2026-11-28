import { defineSecret, defineString } from "firebase-functions/params";

/** Region for every function. europe-west1 is close to the UAE and supports all the features used here. */
export const REGION = "europe-west1";

/** Meta Graph API version (Instagram, Facebook). Bump when Meta retires it. */
export const GRAPH_VERSION = defineString("GRAPH_VERSION", { default: "v24.0" });

/** "inbox" = TikTok draft the user finishes in the TikTok app (works before audit).
 *  "direct" = public post (needs the TikTok Content Posting audit). */
export const TIKTOK_MODE = defineString("TIKTOK_MODE", { default: "inbox" });

export const IG_APP_ID = defineSecret("IG_APP_ID");
export const IG_APP_SECRET = defineSecret("IG_APP_SECRET");
export const FB_APP_ID = defineSecret("FB_APP_ID");
export const FB_APP_SECRET = defineSecret("FB_APP_SECRET");
export const THREADS_APP_ID = defineSecret("THREADS_APP_ID");
export const THREADS_APP_SECRET = defineSecret("THREADS_APP_SECRET");
export const GOOGLE_CLIENT_ID = defineSecret("GOOGLE_CLIENT_ID");
export const GOOGLE_CLIENT_SECRET = defineSecret("GOOGLE_CLIENT_SECRET");
export const TIKTOK_CLIENT_KEY = defineSecret("TIKTOK_CLIENT_KEY");
export const TIKTOK_CLIENT_SECRET = defineSecret("TIKTOK_CLIENT_SECRET");
export const X_CLIENT_ID = defineSecret("X_CLIENT_ID");
export const X_CLIENT_SECRET = defineSecret("X_CLIENT_SECRET");

export const ALL_SECRETS = [
  IG_APP_ID, IG_APP_SECRET, FB_APP_ID, FB_APP_SECRET, THREADS_APP_ID, THREADS_APP_SECRET,
  GOOGLE_CLIENT_ID, GOOGLE_CLIENT_SECRET, TIKTOK_CLIENT_KEY, TIKTOK_CLIENT_SECRET, X_CLIENT_ID, X_CLIENT_SECRET,
];

/** The single OAuth redirect URI to register with every platform. */
export function redirectUri(): string {
  const project = process.env.GCLOUD_PROJECT ?? JSON.parse(process.env.FIREBASE_CONFIG ?? "{}").projectId;
  return `https://${REGION}-${project}.cloudfunctions.net/authCallback`;
}

/** Deep link the browser returns to after connecting an account. */
export const APP_RETURN_URL = "zpost://connected";
