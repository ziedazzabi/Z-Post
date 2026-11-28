import { Platform, PlatformId } from "../types";
import { facebook } from "./facebook";
import { instagram } from "./instagram";
import { threads } from "./threads";
import { tiktok } from "./tiktok";
import { x } from "./x";
import { youtube } from "./youtube";

export const platforms: Record<PlatformId, Platform> = { instagram, facebook, threads, youtube, tiktok, x };

export function getPlatform(id: string): Platform {
  const p = (platforms as Record<string, Platform>)[id];
  if (!p) throw new Error(`Unknown platform: ${id}`);
  return p;
}
