export const REPO = 'unceaser/Simba';
export const REPO_URL = `https://github.com/${REPO}`;

export interface Release {
  version: string;
  /** Direct link to the APK (or the release page if there is no APK). */
  url: string;
  /** APK size in bytes, 0 if unknown. */
  size: number;
  /** ISO date of publication. */
  date: string;
  /** Release page with the notes. */
  page: string;
}

/** Used when GitHub can't be reached at build time; the page refreshes it in the browser. */
const FALLBACK: Release = {
  version: '1.5.7',
  url: `${REPO_URL}/releases/latest`,
  size: 12_816_927,
  date: '2026-12-07T00:00:00Z',
  page: `${REPO_URL}/releases/latest`,
};

let cached: Promise<Release> | undefined;

/** Latest GitHub release, fetched once per build. */
export function latestRelease(): Promise<Release> {
  cached ??= (async () => {
    try {
      const headers: Record<string, string> = { Accept: 'application/vnd.github+json' };
      const token = process.env.GITHUB_TOKEN;
      if (token) headers.Authorization = `Bearer ${token}`;
      const res = await fetch(`https://api.github.com/repos/${REPO}/releases/latest`, { headers });
      if (!res.ok) throw new Error(`GitHub API ${res.status}`);
      const json = (await res.json()) as {
        tag_name: string;
        html_url: string;
        published_at: string;
        assets?: { name: string; size: number; browser_download_url: string }[];
      };
      const apk = json.assets?.find((a) => a.name.toLowerCase().endsWith('.apk'));
      return {
        version: json.tag_name.replace(/^v/i, ''),
        url: apk?.browser_download_url ?? json.html_url,
        size: apk?.size ?? 0,
        date: json.published_at,
        page: json.html_url,
      };
    } catch (e) {
      console.warn(`[release] using the fallback: ${(e as Error).message}`);
      return FALLBACK;
    }
  })();
  return cached;
}

export { formatDate, formatReleased, formatSize } from './format';
