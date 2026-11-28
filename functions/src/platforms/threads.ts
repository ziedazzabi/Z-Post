// Threads API. Docs: https://developers.facebook.com/docs/threads/posts
import { redirectUri, THREADS_APP_ID, THREADS_APP_SECRET } from "../config";
import { getJson, poll, postForm, qs } from "../lib/http";
import { Platform, TokenRecord } from "../types";

const GRAPH = "https://graph.threads.net/v1.0";
const SCOPES = ["threads_basic", "threads_content_publish", "threads_manage_insights"].join(",");
const DAY = 86_400_000;

export const threads: Platform = {
  id: "threads",
  textLimit: 500,

  authUrl(state) {
    return `https://threads.net/oauth/authorize?${qs({
      client_id: THREADS_APP_ID.value(),
      redirect_uri: redirectUri(),
      scope: SCOPES,
      response_type: "code",
      state,
    })}`;
  },

  async exchange(code) {
    const short = await postForm("https://graph.threads.net/oauth/access_token", {
      client_id: THREADS_APP_ID.value(),
      client_secret: THREADS_APP_SECRET.value(),
      grant_type: "authorization_code",
      redirect_uri: redirectUri(),
      code: code.replace(/#_$/, ""),
    });
    const long = await getJson(
      `https://graph.threads.net/access_token?${qs({
        grant_type: "th_exchange_token",
        client_secret: THREADS_APP_SECRET.value(),
        access_token: short.access_token,
      })}`,
    );
    const me = await getJson(
      `${GRAPH}/me?${qs({ fields: "id,username,name,threads_profile_picture_url", access_token: long.access_token })}`,
    );
    return {
      token: {
        accessToken: long.access_token,
        expiresAt: Date.now() + (long.expires_in ?? 60 * 86400) * 1000,
        accountId: String(me.id),
      },
      account: { name: me.name || me.username, username: me.username, avatar: me.threads_profile_picture_url },
    };
  },

  async refresh(token: TokenRecord, force = false) {
    if (!force && token.expiresAt && token.expiresAt - Date.now() > 10 * DAY) return undefined;
    const r = await getJson(
      `https://graph.threads.net/refresh_access_token?${qs({ grant_type: "th_refresh_token", access_token: token.accessToken })}`,
    );
    return { ...token, accessToken: r.access_token, expiresAt: Date.now() + r.expires_in * 1000 };
  },

  async publish({ token, text, videoUrl }) {
    const access_token = token.accessToken;
    const userId = token.accountId;
    const container = await postForm(`${GRAPH}/${userId}/threads`, {
      media_type: "VIDEO",
      video_url: videoUrl,
      text,
      access_token,
    });
    await poll(
      async () => {
        const s = await getJson(`${GRAPH}/${container.id}?${qs({ fields: "status,error_message", access_token })}`);
        if (s.status === "FINISHED") return true;
        if (s.status === "ERROR" || s.status === "EXPIRED") throw new Error(`Threads processing failed: ${s.error_message ?? s.status}`);
        return undefined;
      },
      5000,
      6 * 60_000,
      "Threads video processing",
    );
    const published = await postForm(`${GRAPH}/${userId}/threads_publish`, { creation_id: container.id, access_token });
    const media = await getJson(`${GRAPH}/${published.id}?${qs({ fields: "permalink", access_token })}`);
    return { status: "published", remoteId: published.id, url: media.permalink };
  },
};
