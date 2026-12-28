import { useState } from 'react';
import { APK_DOWNLOAD_URL } from '../data/defaultPlaylists';
import { TvActionButton } from './TvControls';

type UpdateUiState = 'idle' | 'checking' | 'up_to_date' | 'update_available' | 'error';

interface RemoteReleaseInfo {
  versionName: string;
  versionCode: number;
  notes: string;
  apkUrl: string;
  apkSizeBytes: number;
}

const INSTALLED_VERSION_NAME = '2.0.0';
const INSTALLED_VERSION_CODE = 1;
const VERSION_JSON_URL = 'https://github.com/sironybd/iptv/releases/download/latest/version.json';
const RELEASE_API_URL = 'https://api.github.com/repos/sironybd/iptv/releases/latest';

function formatBytesMb(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return '';
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

export function TvAppUpdatesCard() {
  const [uiState, setUiState] = useState<UpdateUiState>('idle');
  const [availableInfo, setAvailableInfo] = useState<RemoteReleaseInfo | null>(null);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const checkForUpdate = async () => {
    setUiState('checking');
    setErrorMessage(null);
    setStatusMessage('Checking GitHub Releases for a newer IPTV build…');

    try {
      let info: RemoteReleaseInfo | null = null;

      try {
        const res = await fetch(`${VERSION_JSON_URL}?t=${Date.now()}`, { cache: 'no-store' });
        if (res.ok) {
          const json = (await res.json()) as Partial<RemoteReleaseInfo> & {
            apkSize?: number;
          };
          if (json.versionName) {
            info = {
              versionName: String(json.versionName),
              versionCode: Number(json.versionCode ?? 0),
              notes: String(json.notes ?? ''),
              apkUrl: String(json.apkUrl || APK_DOWNLOAD_URL),
              apkSizeBytes: Number(json.apkSizeBytes ?? json.apkSize ?? 0),
            };
          }
        }
      } catch {
        // Fall through to GitHub Releases API when raw release asset blocks CORS in browser preview
      }

      if (!info) {
        const apiRes = await fetch(RELEASE_API_URL, {
          headers: { Accept: 'application/vnd.github+json' },
          cache: 'no-store',
        });
        if (!apiRes.ok) {
          throw new Error('Could not reach GitHub Releases right now.');
        }
        const release = (await apiRes.json()) as {
          tag_name?: string;
          name?: string;
          body?: string;
          assets?: Array<{
            name?: string;
            size?: number;
            browser_download_url?: string;
          }>;
        };
        const apkAsset =
          release.assets?.find((a) => (a.name ?? '').toLowerCase().endsWith('.apk')) ?? null;
        const parsedName = (release.tag_name || release.name || INSTALLED_VERSION_NAME).replace(
          /^v/i,
          ''
        );
        info = {
          versionName: parsedName,
          versionCode: parsedName !== INSTALLED_VERSION_NAME ? INSTALLED_VERSION_CODE + 1 : INSTALLED_VERSION_CODE,
          notes: (release.body || '').trim(),
          apkUrl: apkAsset?.browser_download_url || APK_DOWNLOAD_URL,
          apkSizeBytes: Number(apkAsset?.size ?? 0),
        };
      }

      setAvailableInfo(info);
      if (info.versionCode > INSTALLED_VERSION_CODE) {
        setUiState('update_available');
        const sizeLabel = info.apkSizeBytes > 0 ? ` (${formatBytesMb(info.apkSizeBytes)})` : '';
        setStatusMessage(
          `New version v${info.versionName} (build ${info.versionCode}) is ready${sizeLabel}.`
        );
      } else {
        setUiState('up_to_date');
        setStatusMessage(
          `You already have the latest version (v${INSTALLED_VERSION_NAME}, build ${INSTALLED_VERSION_CODE}).`
        );
      }
    } catch (err) {
      setUiState('error');
      setStatusMessage(null);
      setErrorMessage(
        err instanceof Error
          ? err.message
          : 'Could not check for updates. On TV, this checks GitHub Releases directly.'
      );
    }
  };

  const badgeText =
    uiState === 'up_to_date'
      ? 'UP TO DATE'
      : uiState === 'update_available'
      ? 'UPDATE'
      : uiState === 'error'
      ? 'ERROR'
      : `v${INSTALLED_VERSION_NAME}`;

  const badgeClass =
    uiState === 'up_to_date'
      ? 'bg-[#15803d]'
      : uiState === 'update_available'
      ? 'bg-[#2563eb]'
      : uiState === 'error'
      ? 'bg-[#dc2626]'
      : 'bg-[#272732]';

  return (
    <section className="space-y-2.5 rounded-2xl border border-white/8 bg-[#141419] p-4 sm:p-5">
      <div className="flex items-center justify-between gap-3">
        <div className="min-w-0 flex-1">
          <h2 className="text-[15px] font-semibold text-[#f5f5f7]">App Updates</h2>
          <p className="mt-0.5 text-[12px] text-[#b4b4be]">
            Installed: IPTV v{INSTALLED_VERSION_NAME} (com.sirony.iptv) · Updates install right over
            this app without losing data.
          </p>
        </div>
        <span
          className={`shrink-0 rounded-full px-2.5 py-1 text-[10px] font-bold uppercase tracking-wide text-white ${badgeClass}`}
        >
          {badgeText}
        </span>
      </div>

      {uiState === 'update_available' && availableInfo?.notes && (
        <p className="line-clamp-3 text-[11.5px] text-[#bae6fd]">{availableInfo.notes}</p>
      )}

      <div className="flex flex-wrap items-center gap-2 pt-0.5">
        {uiState === 'checking' ? (
          <TvActionButton label="Checking…" compact disabled />
        ) : uiState === 'update_available' ? (
          <>
            <a
              href={availableInfo?.apkUrl || APK_DOWNLOAD_URL}
              target="_blank"
              rel="noreferrer"
              className="inline-flex shrink-0 items-center justify-center whitespace-nowrap rounded-full border border-transparent bg-[#e50914] px-3.5 py-[7px] text-[12px] font-bold text-white outline-none transition-all duration-150 ease-out hover:scale-[1.03] hover:border-white hover:bg-[#f5f5f8] hover:text-[#0e0e12] focus-visible:scale-[1.03] focus-visible:border-white focus-visible:bg-[#f5f5f8] focus-visible:text-[#0e0e12]"
            >
              Download APK
            </a>
            <TvActionButton label="Check Again" compact onClick={() => void checkForUpdate()} />
          </>
        ) : (
          <TvActionButton
            label={uiState === 'error' ? 'Try Again' : 'Check for Update'}
            primary
            compact
            onClick={() => void checkForUpdate()}
          />
        )}
      </div>

      {statusMessage && <p className="text-[12px] text-[#4ade80]">{statusMessage}</p>}
      {errorMessage && <p className="text-[12px] text-[#fca5a5]">{errorMessage}</p>}
    </section>
  );
}
