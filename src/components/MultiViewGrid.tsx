import { useEffect, useRef, useState } from 'react';
import Hls from 'hls.js';
import { RotateCw, Volume2 } from 'lucide-react';
import {
  formatTimeRange,
  getChannelColor,
  getChannelEpgSnapshot,
  getChannelInitials,
} from '../data/defaultPlaylists';
import type { EpgMap, IptvChannel } from '../types/iptv';

export type MultiViewMode = 1 | 2 | 3;

interface MultiViewTileProps {
  channel: IptvChannel;
  slotIndex: number;
  mode: 2 | 3;
  isFocused: boolean;
  hasAudio: boolean;
  incognito: boolean;
  volume: number;
  onSelectOrZoom: (slotIndex: number) => void;
}

function MultiViewTile({
  channel,
  slotIndex,
  mode,
  isFocused,
  hasAudio,
  incognito,
  volume,
  onSelectOrZoom,
}: MultiViewTileProps) {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const hlsRef = useRef<Hls | null>(null);
  const [buffering, setBuffering] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  // Audio strictly follows the focused tile
  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;
    video.muted = !hasAudio;
    video.volume = hasAudio ? volume : 0;
  }, [hasAudio, volume]);

  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;

    const cleanup = () => {
      if (hlsRef.current) {
        try {
          hlsRef.current.destroy();
        } catch {
          // Ignore teardown errors
        }
        hlsRef.current = null;
      }
      try {
        video.pause();
        video.removeAttribute('src');
        video.load();
      } catch {
        // Ignore teardown errors
      }
    };

    cleanup();
    setBuffering(true);
    setErrorMsg(null);
    video.muted = !hasAudio;
    video.volume = hasAudio ? volume : 0;

    const src = channel.streamUrl;
    const isMixedContent =
      typeof window !== 'undefined' &&
      window.location.protocol === 'https:' &&
      src.toLowerCase().startsWith('http://');
    const looksLikeHls = /\.m3u8(\?|$)/i.test(src) || src.includes('/hls/') || src.includes('index.m3u8');

    const startNative = () => {
      video.src = src;
      video.play().catch(() => setBuffering(false));
    };

    if (Hls.isSupported() && (looksLikeHls || !/\.(mp4|mkv|webm|ts)(\?|$)/i.test(src))) {
      const hls = new Hls({
        enableWorker: true,
        lowLatencyMode: false,
        capLevelToPlayerSize: true,
        backBufferLength: 4,
        maxBufferLength: mode === 2 ? 10 : 8,
        maxMaxBufferLength: mode === 2 ? 16 : 12,
      });
      hlsRef.current = hls;
      hls.loadSource(src);
      hls.attachMedia(video);

      hls.on(Hls.Events.MANIFEST_PARSED, () => {
        setBuffering(false);
        video.play().catch(() => {});
      });

      hls.on(Hls.Events.ERROR, (_evt, data) => {
        if (!data.fatal) return;
        if (data.type === Hls.ErrorTypes.NETWORK_ERROR) {
          cleanup();
          setBuffering(false);
          setErrorMsg(
            isMixedContent
              ? 'HTTP stream blocked on HTTPS preview'
              : 'Stream offline or blocked'
          );
        } else if (data.type === Hls.ErrorTypes.MEDIA_ERROR) {
          hls.recoverMediaError();
        } else {
          cleanup();
          setBuffering(false);
          setErrorMsg('Cannot play in browser');
        }
      });
    } else if (video.canPlayType('application/vnd.apple.mpegurl') || !looksLikeHls) {
      startNative();
    } else {
      setBuffering(false);
      setErrorMsg('Unsupported format');
    }

    return cleanup;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [channel.id, channel.streamUrl, mode, reloadKey]);

  const accentBg = incognito ? 'bg-[#818cf8] text-[#0b0b12]' : 'bg-[#e50914] text-white';

  return (
    <div
      role="button"
      tabIndex={0}
      onClick={() => onSelectOrZoom(slotIndex)}
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          onSelectOrZoom(slotIndex);
        }
      }}
      className={`relative aspect-video w-full cursor-pointer overflow-hidden rounded-[10px] bg-[#0a0a10] transition-shadow focus:outline-none ${
        isFocused ? 'ring-2 ring-white' : 'ring-1 ring-white/15'
      }`}
    >
      <video
        ref={videoRef}
        playsInline
        autoPlay
        muted={!hasAudio}
        onPlaying={() => {
          setBuffering(false);
          setErrorMsg(null);
        }}
        onWaiting={() => setBuffering(true)}
        onCanPlay={() => setBuffering(false)}
        onError={() => {
          setBuffering(false);
          setErrorMsg('Stream unavailable');
        }}
        className="h-full w-full object-contain"
      />

      {/* Minimal top-left screen number */}
      <span
        className={`pointer-events-none absolute left-2 top-2 flex h-5.5 w-5.5 items-center justify-center rounded-full text-[10.5px] font-bold ${
          isFocused ? accentBg : 'bg-black/68 text-white'
        }`}
      >
        {slotIndex + 1}
      </span>

      {/* Minimal corner buffering spinner (no arrow) */}
      {buffering && !errorMsg && (
        <div className="pointer-events-none absolute left-9 top-2 flex h-5.5 w-5.5 items-center justify-center rounded-full bg-black/72">
          <div className="h-3 w-3 animate-spin rounded-full border-2 border-white/25 border-t-white" />
        </div>
      )}

      {/* Minimal top-right audio indicator */}
      {hasAudio && (
        <span
          className={`pointer-events-none absolute right-2 top-2 inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[9.5px] font-bold ${accentBg}`}
        >
          <Volume2 className="h-2.5 w-2.5" />
          Audio
        </span>
      )}

      {/* Single-tile error state (never disturbs other running screens) */}
      {errorMsg && (
        <div className="absolute inset-0 flex flex-col items-center justify-center gap-2 bg-[#0c0c12]/90 px-3 text-center">
          <p className="truncate text-xs font-semibold text-white">{channel.name}</p>
          <p className="text-[11px] text-white/70">{errorMsg}</p>
          <button
            type="button"
            onClick={(e) => {
              e.stopPropagation();
              setReloadKey((k) => k + 1);
            }}
            className="mt-1 inline-flex items-center gap-1.5 rounded-full bg-white/15 px-3 py-1 text-[11px] font-semibold text-white hover:bg-white/25"
          >
            <RotateCw className="h-3 w-3" />
            Retry
          </button>
        </div>
      )}
    </div>
  );
}

interface MultiViewStageRowProps {
  mode: 2 | 3;
  slots: IptvChannel[];
  focusedSlot: number;
  incognito: boolean;
  volume: number;
  onSelectOrZoom: (slotIndex: number) => void;
}

export function MultiViewStageRow({
  mode,
  slots,
  focusedSlot,
  incognito,
  volume,
  onSelectOrZoom,
}: MultiViewStageRowProps) {
  const visibleSlots = slots.slice(0, mode);
  const colsClass = mode === 2 ? 'grid-cols-2' : 'grid-cols-3';

  return (
    <div className="flex h-full w-full items-center justify-center border-b border-white/10 bg-[#050508] px-4 py-3">
      <div className={`grid w-full items-center gap-2.5 ${colsClass}`}>
        {visibleSlots.map((ch, idx) => (
          <MultiViewTile
            key={`${idx}-${ch.id}`}
            channel={ch}
            slotIndex={idx}
            mode={mode}
            isFocused={idx === focusedSlot}
            hasAudio={idx === focusedSlot}
            incognito={incognito}
            volume={volume}
            onSelectOrZoom={onSelectOrZoom}
          />
        ))}
      </div>
    </div>
  );
}

interface MultiViewIdleDetailsPanelProps {
  mode: 2 | 3;
  slots: IptvChannel[];
  focusedSlot: number;
  effectiveCategory: string;
  epgMap: EpgMap;
  nowTick: number;
  incognito: boolean;
  onFocusSlot: (slotIndex: number) => void;
}

export function MultiViewIdleDetailsPanel({
  mode,
  slots,
  focusedSlot,
  effectiveCategory,
  epgMap,
  nowTick,
  incognito,
  onFocusSlot,
}: MultiViewIdleDetailsPanelProps) {
  const visibleSlots = slots.slice(0, mode);
  const activeChannel = visibleSlots[focusedSlot] ?? visibleSlots[0];
  if (!activeChannel) return null;

  const epg = getChannelEpgSnapshot(activeChannel, epgMap, nowTick);
  const accentBg = incognito ? 'bg-[#818cf8]' : 'bg-[#e50914]';
  const canvasBg = incognito ? 'bg-[#0b0b12]' : 'bg-[#0e0e12]';

  return (
    <div className={`flex h-full w-full flex-col justify-between px-6 py-4 ${canvasBg}`}>
      {/* Active screen hero details */}
      <div className="flex flex-col gap-3">
        <div className="flex items-center gap-3.5">
          <div
            className="flex h-11 w-11 shrink-0 items-center justify-center overflow-hidden rounded-full text-sm font-bold text-white ring-1 ring-white/15"
            style={{ backgroundColor: getChannelColor(activeChannel.name) }}
          >
            {activeChannel.logoUrl ? (
              <img
                src={activeChannel.logoUrl}
                alt={activeChannel.name}
                referrerPolicy="no-referrer"
                className="h-full w-full bg-[#18181c] object-contain p-1.5"
              />
            ) : (
              getChannelInitials(activeChannel.name)
            )}
          </div>
          <div className="min-w-0 flex-1">
            <h2 className="font-display truncate text-lg font-bold text-[#f5f5f8]">
              Screen {focusedSlot + 1} · {activeChannel.name}
            </h2>
            <p className="truncate text-xs text-[#a8a8b8]">
              {activeChannel.playlistName} · {effectiveCategory} · Audio Active
            </p>
          </div>
        </div>

        {epg && (
          <div className="flex flex-col gap-1.5">
            <div className="flex items-center justify-between gap-3 text-xs">
              <span className="truncate font-semibold text-[#f5f5f8]/90">{epg.now.title}</span>
              <span className="shrink-0 tabular-nums text-[#a8a8b8]">
                {formatTimeRange(epg.now.startMs, epg.now.stopMs)}
              </span>
            </div>
            <div className="h-1 w-full overflow-hidden rounded-full bg-white/15">
              <div
                className={`h-full transition-[width] duration-300 ${accentBg}`}
                style={{ width: `${Math.max(0, Math.min(100, epg.progressPct))}%` }}
              />
            </div>
          </div>
        )}
      </div>

      {/* Calm unboxed roster & remote hints */}
      <div className="flex flex-col gap-2">
        <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs">
          {visibleSlots.map((ch, idx) => {
            const active = idx === focusedSlot;
            return (
              <button
                key={`${idx}-${ch.id}`}
                type="button"
                onClick={() => onFocusSlot(idx)}
                className={`max-w-[30%] truncate text-left transition-colors ${
                  active ? 'font-semibold text-white' : 'text-[#a8a8b8]/80 hover:text-white'
                }`}
              >
                {idx + 1}. {ch.name}
                {active ? ' (Audio)' : ''}
              </button>
            );
          })}
        </div>
        <p className="text-[11px] text-[#a8a8b8]/70">
          Left / Right Switch Screen · Down Menu · OK Full Screen · Click active tile to zoom · Esc Exit
        </p>
      </div>
    </div>
  );
}
