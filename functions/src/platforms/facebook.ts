// Facebook Page Reels via the Graph API.
// Docs: https://developers.facebook.com/docs/video-api/guides/reels-publishing
import { FB_APP_ID, FB_APP_SECRET, GRAPH_VERSION, redirectUri } from "../config";
import { getJson, poll, postForm, qs, rawRequest } from "../lib/http";
import { Platform } from "../types";

const GRAPH = () => `https://graph.facebook.com/${GRAPH_VERSION.value()}`;
const SCOPES = ["pages_show_list", "pages_manage_posts", "pages_read_engagement", "read_insights", "business_management"].join(",");

export const facebook: Platform = {
  id: "facebook",
  textLimit: 2200,

  authUrl(state) {
    return `https://www.facebook.com/${GRAPH_VERSION.value()}/dialog/oauth?${qs({
      client_id: FB_APP_ID.value(),
      redirect_uri: redirectUri(),
      state,
      scope: SCOPES,
      response_type: "code",
    })}`;
  },

  async exchange(code) {
    const short = await getJson(
      `${GRAPH()}/oauth/access_token?${qs({
        client_id: FB_APP_ID.value(),
        client_secret: FB_APP_SECRET.value(),
        redirect_uri: redirectUri(),
        code,
      })}`,
    );
    const long = await getJson(
      `${GRAPH()}/oauth/access_token?${qs({
        grant_type: "fb_exchange_token",
        client_id: FB_APP_ID.value(),
        client_secret: FB_APP_SECRET.value(),
        fb_exchange_token: short.access_token,
      })}`,
    );
    // A Page token obtained from a long-lived user token does not expire.
    const pages = await getJson(
      `${GRAPH()}/me/accounts?${qs({ fields: "id,name,access_token,picture{url}", access_token: long.access_token })}`,
    );
    const page = pages.data?.[0];
    if (!page) throw new Error("لم يتم العثور على صفحة فيسبوك مرتبطة بهذا الحساب");
    return {
      token: {
        accessToken: page.access_token,
        accountId: page.id,
        extra: { pages: JSON.stringify(pages.data.map((p: any) => ({ id: p.id, name: p.name }))) },
      },
      account: { name: page.name, avatar: page.picture?.data?.url },
    };
  },

  async publish({ token, text, videoUrl }) {
    const access_token = token.accessToken;
    const pageId = token.accountId;
    const start = await postForm(`${GRAPH()}/${pageId}/video_reels`, { upload_phase: "start", access_token });
    const videoId: string = start.video_id;

    // Hosted-file upload: Facebook pulls the video from our URL.
    await rawRequest(`https://rupload.facebook.com/video-upload/${GRAPH_VERSION.value()}/${videoId}`, {
      method: "POST",
      headers: { Authorization: `OAuth ${access_token}`, file_url: videoUrl },
    });

    await postForm(`${GRAPH()}/${pageId}/video_reels`, {
      upload_phase: "finish",
      video_id: videoId,
      video_state: "PUBLISHED",
      description: text,
      access_token,
    });

    await poll(
      async () => {
        const s = await getJson(`${GRAPH()}/${videoId}?${qs({ fields: "status", access_token })}`);
        const st = s.status ?? {};
        if (st.video_status === "error") throw new Error(`Facebook processing failed: ${JSON.stringify(st)}`);
        if (st.publishing_phase?.status === "complete" || st.video_status === "ready") return true;
        return undefined;
      },
      6000,
      6 * 60_000,
      "Facebook reel processing",
    );

    return { status: "published", remoteId: videoId, url: `https://www.facebook.com/reel/${videoId}` };
  },
};
