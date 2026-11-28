export type PlatformId = "instagram" | "facebook" | "threads" | "youtube" | "tiktok" | "x";

export const PLATFORM_IDS: PlatformId[] = ["instagram", "youtube", "tiktok", "x", "facebook", "threads"];

/** Stored server-side only, at tokens/{uid}/p/{platform}. Never readable by the app. */
export interface TokenRecord {
  accessToken: string;
  refreshToken?: string;
  /** ms since epoch */
  expiresAt?: number;
  /** platform account id used in API paths (IG user id, page id, open_id, ...) */
  accountId: string;
  extra?: Record<string, string>;
}

/** Public info shown in the app, at users/{uid}/accounts/{platform}. */
export interface AccountInfo {
  name: string;
  username?: string;
  avatar?: string;
}

export interface ConnectResult {
  token: TokenRecord;
  account: AccountInfo;
}

/** What the app writes at users/{uid}/posts/{postId}. */
export interface PostDoc {
  storagePath: string;
  caption: string;
  captions?: Partial<Record<PlatformId, string>>;
  youtubeTitle?: string;
  hashtags?: string[];
  aiGenerated?: boolean;
  platforms: PlatformId[];
  createdAt?: FirebaseFirestore.Timestamp;
}

export interface PublishInput {
  uid: string;
  postId: string;
  post: PostDoc;
  /** final text for this platform (caption + hashtags, already trimmed to its limit) */
  text: string;
  /** public, token-protected download URL of the video (for platforms that pull by URL) */
  videoUrl: string;
  /** loads the video bytes (for platforms that need an upload) */
  loadVideo: () => Promise<Buffer>;
  token: TokenRecord;
}

export interface PublishResult {
  status: "published" | "draft";
  url?: string;
  remoteId?: string;
  note?: string;
}

export interface Platform {
  id: PlatformId;
  /** max caption length */
  textLimit: number;
  authUrl(state: string, codeChallenge: string): string;
  exchange(code: string, codeVerifier: string): Promise<ConnectResult>;
  /** returns a fresh token record when the current one is near expiry; otherwise undefined */
  refresh?(token: TokenRecord, force?: boolean): Promise<TokenRecord | undefined>;
  publish(input: PublishInput): Promise<PublishResult>;
}
