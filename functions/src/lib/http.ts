/** Small fetch helpers that turn non-2xx responses into readable errors. */

export class HttpError extends Error {
  constructor(public status: number, public body: string, url: string) {
    super(`HTTP ${status} from ${new URL(url).host}: ${body.slice(0, 500)}`);
  }
}

async function handle<T>(res: Response, url: string): Promise<T> {
  const text = await res.text();
  if (!res.ok) throw new HttpError(res.status, text, url);
  return (text ? JSON.parse(text) : {}) as T;
}

export async function getJson<T = any>(url: string, headers: Record<string, string> = {}): Promise<T> {
  const res = await fetch(url, { headers });
  return handle<T>(res, url);
}

export async function postForm<T = any>(
  url: string,
  form: Record<string, string>,
  headers: Record<string, string> = {},
): Promise<T> {
  const res = await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded", ...headers },
    body: new URLSearchParams(form).toString(),
  });
  return handle<T>(res, url);
}

export async function postJson<T = any>(url: string, body: unknown, headers: Record<string, string> = {}): Promise<T> {
  const res = await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json; charset=UTF-8", ...headers },
    body: JSON.stringify(body),
  });
  return handle<T>(res, url);
}

export async function rawRequest<T = any>(url: string, init: RequestInit): Promise<T> {
  const res = await fetch(url, init);
  return handle<T>(res, url);
}

export function qs(params: Record<string, string | number | boolean | undefined>): string {
  const p = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) if (v !== undefined) p.set(k, String(v));
  return p.toString();
}

export const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));

/** Polls `check` until it returns a value other than undefined, or throws on timeout. */
export async function poll<T>(check: () => Promise<T | undefined>, everyMs: number, timeoutMs: number, what: string): Promise<T> {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    const v = await check();
    if (v !== undefined) return v;
    await sleep(everyMs);
  }
  throw new Error(`Timed out waiting for ${what}`);
}
