import { PlatformId, PostDoc } from "../types";

const len = (s: string) => Array.from(s).length;
const cut = (s: string, n: number) => (len(s) <= n ? s : Array.from(s).slice(0, n - 1).join("").trimEnd() + "…");

/** Caption for one platform: its own override (or the shared caption) + hashtags, fitted to the platform's limit. */
export function composeText(post: PostDoc, platform: PlatformId, limit: number): string {
  const base = (post.captions?.[platform] ?? post.caption ?? "").trim();
  const tags = (post.hashtags ?? [])
    .map((t) => t.trim())
    .filter(Boolean)
    .map((t) => (t.startsWith("#") ? t : `#${t}`))
    .filter((t) => !base.includes(t));

  // X and Threads are short: keep at most 3 hashtags there.
  const usedTags = platform === "x" || platform === "threads" ? tags.slice(0, 3) : tags;
  let full = usedTags.length ? `${base}\n\n${usedTags.join(" ")}` : base;

  while (len(full) > limit && usedTags.length) {
    usedTags.pop();
    full = usedTags.length ? `${base}\n\n${usedTags.join(" ")}` : base;
  }
  return cut(full, limit);
}
