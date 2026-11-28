// X API v2: OAuth 2.0 with PKCE, chunked media upload, then a post with the video.
// X bills per request (pay-per-use credits) — set a spending limit in the X Developer Console.
import { redirectUri, X_CLIENT_ID, X_CLIENT_SECRET } from "../config";
import { getJson, poll, postForm, postJson, qs, rawRequest } from "../lib/http";
import { Platform, TokenRecord } from "../types";

const API = "https://api.x.com/2";
const SCOPES = ["tweet.read", "tweet.write", "users.read", "media.write", "offline.access"].join(" ");
const CHUNK = 4 * 1024 * 1024;

const basic = () => `Basic ${Buffer.from(`${X_CLIENT_ID.value()}:${X_CLIENT_SECRET.value()}`).toString("base64")}`;

function tokenFrom(r: any, accountId: string, extra?: Record<string, string>): TokenRecord {
  return {
    accessToken: r.access_token,
    refreshToken: r.refresh_token,
    expiresAt: Date.now() + (r.expires_in ?? 7200) * 1000,
    accountId,
    extra,
  };
}

export const x: Platform = {
  id: "x",
  textLimit: 280,

  authUrl(state, codeChallenge) {
    return `https://x.com/i/oauth2/authorize?${qs({
      response_type: "code",
      client_id: X_CLIENT_ID.value(),
      redirect_uri: redirectUri(),
      scope: SCOPES,
      state,
      code_challenge: codeChallenge,
      code_challenge_method: "S256",
    })}`;
  },

  async exchange(code, codeVerifier) {
    const r = await postForm(
      `${API}/oauth2/token`,
      {
        code,
        grant_type: "authorization_code",
        redirect_uri: redirectUri(),
        code_verifier: codeVerifier,
        client_id: X_CLIENT_ID.value(),
      },
      { Authorization: basic() },
    );
    const me = await getJson(`${API}/users/me?user.fields=profile_image_url,username,name`, {
      Authorization: `Bearer ${r.access_token}`,
    });
    return {
      token: tokenFrom(r, me.data.id, { username: me.data.username }),
      account: { name: me.data.name, username: me.data.username, avatar: me.data.profile_image_url },
    };
  },

  async refresh(token, force = false) {
    if (!force && token.expiresAt && token.expiresAt - Date.now() > 5 * 60_000) return undefined;
    const r = await postForm(
      `${API}/oauth2/token`,
      { grant_type: "refresh_token", refresh_token: token.refreshToken ?? "", client_id: X_CLIENT_ID.value() },
      { Authorization: basic() },
    );
    return tokenFrom(r, token.accountId, token.extra);
  },

  async publish({ token, text, loadVideo }) {
    const auth = { Authorization: `Bearer ${token.accessToken}` };
    const video = await loadVideo();

    const init = await postJson(
      `${API}/media/upload/initialize`,
      { media_type: "video/mp4", total_bytes: video.length, media_category: "tweet_video" },
      auth,
    );
    const mediaId: string = init.data.id;

    for (let i = 0, seg = 0; i < video.length; i += CHUNK, seg++) {
      const form = new FormData();
      form.append("segment_index", String(seg));
      form.append("media", new Blob([new Uint8Array(video.subarray(i, i + CHUNK))], { type: "video/mp4" }), "chunk.mp4");
      await rawRequest(`${API}/media/upload/${mediaId}/append`, { method: "POST", headers: auth, body: form });
    }

    const fin = await rawRequest(`${API}/media/upload/${mediaId}/finalize`, { method: "POST", headers: auth });
    let info = fin.data?.processing_info;
    if (info && info.state !== "succeeded") {
      await poll(
        async () => {
          const s = await getJson(`${API}/media/upload?${qs({ command: "STATUS", media_id: mediaId })}`, auth);
          info = s.data?.processing_info;
          if (!info || info.state === "succeeded") return true;
          if (info.state === "failed") throw new Error(`X media processing failed: ${JSON.stringify(info.error ?? info)}`);
          return undefined;
        },
        Math.max(3, info.check_after_secs ?? 5) * 1000,
        5 * 60_000,
        "X media processing",
      );
    }

    const tweet = await postJson(`${API}/tweets`, { text, media: { media_ids: [mediaId] } }, auth);
    const id: string = tweet.data.id;
    const user = token.extra?.username ?? "i";
    return { status: "published", remoteId: id, url: `https://x.com/${user}/status/${id}` };
  },
};
