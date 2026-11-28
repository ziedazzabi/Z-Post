// YouTube Data API v3 (uploads become Shorts when vertical and short).
// Note: uploads from an unverified Google Cloud project are forced to private until Google verifies the project.
import { Readable } from "node:stream";
import { google } from "googleapis";
import { GOOGLE_CLIENT_ID, GOOGLE_CLIENT_SECRET, redirectUri } from "../config";
import { Platform } from "../types";

const SCOPES = [
  "https://www.googleapis.com/auth/youtube.upload",
  "https://www.googleapis.com/auth/youtube.readonly",
  "https://www.googleapis.com/auth/yt-analytics.readonly",
];

function client() {
  return new google.auth.OAuth2(GOOGLE_CLIENT_ID.value(), GOOGLE_CLIENT_SECRET.value(), redirectUri());
}

function youtubeTitle(explicit: string | undefined, caption: string): string {
  const base = (explicit?.trim() || caption.split("\n").find((l) => l.trim()) || "Short").trim();
  const withTag = base.includes("#Shorts") ? base : `${base} #Shorts`;
  return withTag.length <= 100 ? withTag : `${base.slice(0, 100 - 9).trim()} #Shorts`;
}

export const youtube: Platform = {
  id: "youtube",
  textLimit: 5000,

  authUrl(state) {
    return client().generateAuthUrl({
      access_type: "offline",
      prompt: "consent",
      include_granted_scopes: true,
      scope: SCOPES,
      state,
    });
  },

  async exchange(code) {
    const oauth = client();
    const { tokens } = await oauth.getToken(code);
    if (!tokens.refresh_token) throw new Error("Google لم يُرجع refresh_token — أزل صلاحية التطبيق من حساب جوجل وأعد الربط");
    oauth.setCredentials(tokens);
    const yt = google.youtube({ version: "v3", auth: oauth });
    const ch = await yt.channels.list({ part: ["snippet"], mine: true });
    const c = ch.data.items?.[0];
    if (!c?.id) throw new Error("لا توجد قناة يوتيوب على هذا الحساب");
    return {
      token: {
        accessToken: tokens.access_token ?? "",
        refreshToken: tokens.refresh_token,
        expiresAt: tokens.expiry_date ?? undefined,
        accountId: c.id,
      },
      account: {
        name: c.snippet?.title ?? "YouTube",
        username: c.snippet?.customUrl ?? undefined,
        avatar: c.snippet?.thumbnails?.default?.url ?? undefined,
      },
    };
  },

  async publish({ token, text, post, loadVideo }) {
    const oauth = client();
    oauth.setCredentials({
      access_token: token.accessToken,
      refresh_token: token.refreshToken,
      expiry_date: token.expiresAt,
    });
    const yt = google.youtube({ version: "v3", auth: oauth });
    const video = await loadVideo();
    const description = text.includes("#Shorts") ? text : `${text}\n\n#Shorts`;

    const res = await yt.videos.insert({
      part: ["snippet", "status"],
      notifySubscribers: true,
      requestBody: {
        snippet: {
          title: youtubeTitle(post.youtubeTitle, post.caption),
          description: description.slice(0, 5000),
          tags: (post.hashtags ?? []).map((h) => h.replace(/^#/, "")).slice(0, 30),
          categoryId: "17", // Sports
        },
        status: {
          privacyStatus: "public",
          selfDeclaredMadeForKids: false,
          containsSyntheticMedia: post.aiGenerated ?? true,
        },
      },
      media: { mimeType: "video/mp4", body: Readable.from(video) },
    });
    const id = res.data.id!;
    const forcedPrivate = res.data.status?.privacyStatus === "private";
    return {
      status: "published",
      remoteId: id,
      url: `https://youtube.com/shorts/${id}`,
      note: forcedPrivate ? "رُفع خاصاً: مشروع Google غير موثّق بعد" : undefined,
    };
  },
};
