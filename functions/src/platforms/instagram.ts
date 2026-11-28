// Instagram API with Instagram Login (professional accounts, no Facebook Page needed).
// Docs: https://developers.facebook.com/docs/instagram-platform/content-publishing/
import { GRAPH_VERSION, IG_APP_ID, IG_APP_SECRET, redirectUri } from "../config";
import { getJson, poll, postForm, qs } from "../lib/http";
import { Platform, TokenRecord } from "../types";

const GRAPH = () => `https://graph.instagram.com/${GRAPH_VERSION.value()}`;
const SCOPES = [
  "instagram_business_basic",
  "instagram_business_content_publish",
  "instagram_business_manage_insights",
  "instagram_business_manage_comments",
].join(",");
const DAY = 86_400_000;

export const instagram: Platform = {
  id: "instagram",
  textLimit: 2200,

  authUrl(state) {
    return `https://www.instagram.com/oauth/authorize?${qs({
      client_id: IG_APP_ID.value(),
      redirect_uri: redirectUri(),
      response_type: "code",
      scope: SCOPES,
      state,
      enable_fb_login: 0,
    })}`;
  },

  async exchange(code) {
    const short = await postForm("https://api.instagram.com/oauth/access_token", {
      client_id: IG_APP_ID.value(),
      client_secret: IG_APP_SECRET.value(),
      grant_type: "authorization_code",
      redirect_uri: redirectUri(),
      code: code.replace(/#_$/, ""),
    });
    const shortToken: string = short.access_token ?? short.data?.[0]?.access_token;
    const long = await getJson(
      `https://graph.instagram.com/access_token?${qs({
        grant_type: "ig_exchange_token",
        client_secret: IG_APP_SECRET.value(),
        access_token: shortToken,
      })}`,
    );
    const me = await getJson(
      `${GRAPH()}/me?${qs({ fields: "user_id,username,name,profile_picture_url", access_token: long.access_token })}`,
    );
    return {
      token: {
        accessToken: long.access_token,
        expiresAt: Date.now() + (long.expires_in ?? 60 * 86400) * 1000,
        accountId: String(me.user_id ?? me.id),
      },
      account: { name: me.name || me.username, username: me.username, avatar: me.profile_picture_url },
    };
  },

  async refresh(token: TokenRecord, force = false) {
    // Long-lived tokens last 60 days; refresh when fewer than 10 days remain.
    if (!force && token.expiresAt && token.expiresAt - Date.now() > 10 * DAY) return undefined;
    const r = await getJson(
      `https://graph.instagram.com/refresh_access_token?${qs({ grant_type: "ig_refresh_token", access_token: token.accessToken })}`,
    );
    return { ...token, accessToken: r.access_token, expiresAt: Date.now() + r.expires_in * 1000 };
  },

  async publish({ token, text, videoUrl }) {
    const access_token = token.accessToken;
    const igId = token.accountId;
    const container = await postForm(`${GRAPH()}/${igId}/media`, {
      media_type: "REELS",
      video_url: videoUrl,
      caption: text,
      share_to_feed: "true",
      access_token,
    });

    await poll(
      async () => {
        const s = await getJson(`${GRAPH()}/${container.id}?${qs({ fields: "status_code,status", access_token })}`);
        if (s.status_code === "FINISHED") return true;
        if (s.status_code === "ERROR" || s.status_code === "EXPIRED") {
          throw new Error(`Instagram processing failed: ${s.status ?? s.status_code}`);
        }
        return undefined;
      },
      5000,
      6 * 60_000,
      "Instagram video processing",
    );

    const published = await postForm(`${GRAPH()}/${igId}/media_publish`, { creation_id: container.id, access_token });
    const media = await getJson(`${GRAPH()}/${published.id}?${qs({ fields: "permalink", access_token })}`);
    return { status: "published", remoteId: published.id, url: media.permalink };
  },
};
