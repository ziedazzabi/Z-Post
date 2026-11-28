// TikTok Content Posting API.
// "inbox" mode sends the video to the creator's TikTok inbox as a draft (usable before the app audit).
// "direct" mode posts publicly, which needs the Content Posting audit; before it, TikTok forces SELF_ONLY.
// Docs: https://developers.tiktok.com/doc/content-posting-api-get-started
import { redirectUri, TIKTOK_CLIENT_KEY, TIKTOK_CLIENT_SECRET, TIKTOK_MODE } from "../config";
import { getJson, poll, postForm, postJson, qs, rawRequest } from "../lib/http";
import { Platform, TokenRecord } from "../types";

const API = "https://open.tiktokapis.com/v2";
const SCOPES = ["user.info.basic", "video.upload", "video.publish", "video.list"].join(",");
const MB = 1024 * 1024;

function tokenFrom(r: any, accountId: string): TokenRecord {
  return {
    accessToken: r.access_token,
    refreshToken: r.refresh_token,
    expiresAt: Date.now() + r.expires_in * 1000,
    accountId,
  };
}

/** TikTok chunk rules: a file up to 64 MB goes in one chunk (chunk_size = video_size);
 *  larger files use 10 MB chunks and the last chunk takes the remainder. */
export function chunkPlan(size: number) {
  if (size <= 64 * MB) return { chunkSize: size, count: 1 };
  const chunkSize = 10 * MB;
  return { chunkSize, count: Math.floor(size / chunkSize) };
}

export const tiktok: Platform = {
  id: "tiktok",
  textLimit: 2200,

  authUrl(state) {
    return `https://www.tiktok.com/v2/auth/authorize/?${qs({
      client_key: TIKTOK_CLIENT_KEY.value(),
      scope: SCOPES,
      response_type: "code",
      redirect_uri: redirectUri(),
      state,
    })}`;
  },

  async exchange(code) {
    const r = await postForm(`${API}/oauth/token/`, {
      client_key: TIKTOK_CLIENT_KEY.value(),
      client_secret: TIKTOK_CLIENT_SECRET.value(),
      code,
      grant_type: "authorization_code",
      redirect_uri: redirectUri(),
    });
    if (r.error) throw new Error(`TikTok: ${r.error_description ?? r.error}`);
    const me = await getJson(`${API}/user/info/?fields=open_id,display_name,avatar_url`, {
      Authorization: `Bearer ${r.access_token}`,
    });
    const u = me.data?.user ?? {};
    return {
      token: tokenFrom(r, r.open_id),
      account: { name: u.display_name ?? "TikTok", avatar: u.avatar_url },
    };
  },

  async refresh(token, force = false) {
    // Access tokens last 24 h; refresh when under 1 h remains.
    if (!force && token.expiresAt && token.expiresAt - Date.now() > 3_600_000) return undefined;
    const r = await postForm(`${API}/oauth/token/`, {
      client_key: TIKTOK_CLIENT_KEY.value(),
      client_secret: TIKTOK_CLIENT_SECRET.value(),
      grant_type: "refresh_token",
      refresh_token: token.refreshToken ?? "",
    });
    if (r.error) throw new Error(`TikTok refresh: ${r.error_description ?? r.error}`);
    return tokenFrom(r, token.accountId);
  },

  async publish({ token, text, post, loadVideo }) {
    const auth = { Authorization: `Bearer ${token.accessToken}` };
    const video = await loadVideo();
    const { chunkSize, count } = chunkPlan(video.length);
    const source_info = { source: "FILE_UPLOAD", video_size: video.length, chunk_size: chunkSize, total_chunk_count: count };
    const direct = TIKTOK_MODE.value() === "direct";

    let init: any;
    if (direct) {
      const creator = await postJson(`${API}/post/publish/creator_info/query/`, {}, auth);
      const options: string[] = creator.data?.privacy_level_options ?? [];
      const privacy = options.includes("PUBLIC_TO_EVERYONE") ? "PUBLIC_TO_EVERYONE" : "SELF_ONLY";
      init = await postJson(
        `${API}/post/publish/video/init/`,
        {
          post_info: {
            title: text,
            privacy_level: privacy,
            disable_comment: false,
            disable_duet: false,
            disable_stitch: false,
            is_aigc: post.aiGenerated ?? true,
          },
          source_info,
        },
        auth,
      );
    } else {
      init = await postJson(`${API}/post/publish/inbox/video/init/`, { source_info }, auth);
    }
    if (init.error?.code && init.error.code !== "ok") throw new Error(`TikTok init: ${init.error.message ?? init.error.code}`);
    const { publish_id, upload_url } = init.data;

    for (let i = 0; i < count; i++) {
      const start = i * chunkSize;
      const end = i === count - 1 ? video.length : start + chunkSize; // last chunk takes the remainder
      const chunk = video.subarray(start, end);
      await rawRequest(upload_url, {
        method: "PUT",
        headers: {
          "Content-Type": "video/mp4",
          "Content-Length": String(chunk.length),
          "Content-Range": `bytes ${start}-${end - 1}/${video.length}`,
        },
        body: new Uint8Array(chunk),
      }); // TikTok answers 206 for partial chunks and 201 for the last one

    }

    const final = await poll(
      async () => {
        const s = await postJson(`${API}/post/publish/status/fetch/`, { publish_id }, auth);
        const st: string = s.data?.status;
        if (st === "FAILED") throw new Error(`TikTok: ${s.data?.fail_reason ?? "failed"}`);
        if (st === "PUBLISH_COMPLETE" || st === "SEND_TO_USER_INBOX") return st;
        return undefined;
      },
      5000,
      5 * 60_000,
      "TikTok upload",
    );

    if (final === "SEND_TO_USER_INBOX") {
      return { status: "draft", remoteId: publish_id, note: "أُرسل إلى صندوق تيك توك — افتح التطبيق واضغط نشر" };
    }
    return { status: "published", remoteId: publish_id };
  },
};
