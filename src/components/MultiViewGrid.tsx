import { useEffect, useRef, useState } from 'react';
import Hls, { type ErrorData } from 'hls.js';
import { Pause, RotateCw } from 'lucide-react';
import {
  formatTimeRange,
  getChannelColor,
  getChannelEpgSnapshot,
  getChannelInitials,
  getDisplayCategory,
} from '../data/defaultPlaylists';
import type { EpgMap, IptvChannel } from '../types/iptv';

export type MultiViewMode = 1 | 2;

type HlsHandlerPair = {
  onParsed: () => void;
  onError: (event: string, data: ErrorData) => void;
};

const hlsHandlerRegistry = new WeakMap<Hls, HlsHandlerPair>();

export function bindManagedHlsListeners(
  hls: Hls,
  onParsed: () => void,
  onError: (event: string, data: ErrorData) => void
) {
  const prev = hlsHandlerRegistry.get(hls);
  if (prev) {
    hls.off(Hls.Events.MANIFEST_PARSED, prev.onParsed);
    hls.off(Hls.Events.ERROR, prev.onError);
  }
  hlsHandlerRegistry.set(hls, { onParsed, onError });
  hls.on(Hls.Events.MANIFEST_PARSED, onParsed);
  hls.on(Hls.Events.ERROR, onError);
}

export function clearManagedHlsListeners(hls: Hls | null | undefined) {
  if (!hls) return;
  const prev = hlsHandlerRegistry.get(hls);
  if (prev) {
    hls.off(Hls.Events.MANIFEST_PARSED, prev.onParsed);
    hls.off(Hls.Events.ERROR, prev.onError);
    hlsHandlerRegistry.delete(hls);
  }
}

export type DualSlotClaimFn = (expectedId: string, expectedUrl: string) => Hls | null;

interface DualViewColumnProps {
  channel: IptvChannel;
  effectiveCategory: string;
  epgMap: EpgMap;
  nowTick: number;
  slotIndex: number;
  isFocused: boolean;
  hasAudio: boolean;
  isPaused: boolean;
  compactDetails: boolean;
  showDetails: boolean;
  incognito: boolean;
  volume: number;
  style: React.CSSProperties;
  consumeAdoptedHls?: (slotIndex: number, channelId: string, streamUrl: string) => Hls | null;
  registerSlotHandoff?: (slotIndex: number, claimFn: DualSlotClaimFn | null) => void;
  onTap: (slotIndex: number) => void;
}

function DualViewColumn({
  channel,
  effectiveCategory,
  epgMap,
  nowTick,
  slotIndex,
  isFocused,
  hasAudio,
  isPaused,
  compactDetails,
  showDetails,
  incognito,
  volume,
  style,
  consumeAdoptedHls,
  registerSlotHandoff,
  onTap,
}: DualViewColumnProps) {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const hlsRef = useRef<Hls | null>(null);
  const adoptedOutRef = useRef(false);
  const channelRef = useRef(channel);
  channelRef.current = channel;
  const isPausedRef = useRef(isPaused);
  isPausedRef.current = isPaused;
  const consumeAdoptedHlsRef = useRef(consumeAdoptedHls);
  consumeAdoptedHlsRef.current = consumeAdoptedHls;
  const registerSlotHandoffRef = useRef(registerSlotHandoff);
  registerSlotHandoffRef.current = registerSlotHandoff;
  const [buffering, setBuffering] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  // Allow Single-Screen mode to reclaim this live Hls instance cleanly with zero re-buffering
  useEffect(() => {
    const reg = registerSlotHandoffRef.current;
    const claimFn: DualSlotClaimFn = (expectedId, expectedUrl) => {
      const hls = hlsRef.current;
      if (!hls) return null;
      if (channelRef.current.id !== expectedId || channelRef.current.streamUrl !== expectedUrl) {
        return null;
      }
      adoptedOutRef.current = true;
      clearManagedHlsListeners(hls);
      try {
        hls.detachMedia();
      } catch {
        // Ignore detach errors
      }
      hlsRef.current = null;
      return hls;
    };
    reg?.(slotIndex, claimFn);
    return () => {
      registerSlotHandoffRef.current?.(slotIndex, null);
    };
  }, [slotIndex]);

  // Instant mute/unmute without reloading the stream
  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;
    video.muted = !hasAudio;
    video.volume = hasAudio ? volume : 0;
  }, [hasAudio, volume]);

  // Per-slot Play / Pause synced directly with OK / Space / Step 1 icon button
  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;
    if (isPaused) {
      video.pause();
    } else if (video.readyState >= 2 || hlsRef.current) {
      video.play().catch(() => {});
    }
  }, [isPaused]);

  // Persistent HLS lifecycle — adopts live Hls on 1->2 when matching and only restarts if channel changes
  useEffect(() => {
    const video = videoRef.current;
    if (!video) return;
    adoptedOutRef.current = false;

    const cleanup = () => {
      if (hlsRef.current) {
        clearManagedHlsListeners(hlsRef.current);
        if (!adoptedOutRef.current) {
          try {
            hlsRef.current.destroy();
          } catch {
            // Ignore teardown errors
          }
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
    setErrorMsg(null);
    video.muted = !hasAudio;
    video.volume = hasAudio ? volume : 0;

    const src = channel.streamUrl;
    const isMixedContent =
      typeof window !== 'undefined' &&
      window.location.protocol === 'https:' &&
      src.toLowerCase().startsWith('http://');
    const looksLikeHls = /\.m3u8(\?|$)/i.test(src) || src.includes('/hls/') || src.includes('index.m3u8');

    const attachErrorAndParsed = (hls: Hls) => {
      bindManagedHlsListeners(
        hls,
        () => {
          setBuffering(false);
          if (!isPausedRef.current) video.play().catch(() => {});
        },
        (_evt, data) => {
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
        }
      );
    };

    const adoptedHls =
      reloadKey === 0 ? consumeAdoptedHlsRef.current?.(slotIndex, channel.id, src) ?? null : null;

    if (adoptedHls) {
      hlsRef.current = adoptedHls;
      setBuffering(false);
      attachErrorAndParsed(adoptedHls);
      adoptedHls.attachMedia(video);
      if (!isPausedRef.current) {
        video.play().catch(() => {});
      }
      return cleanup;
    }

    setBuffering(true);

    const startNative = () => {
      video.src = src;
      if (!isPausedRef.current) {
        video.play().catch(() => setBuffering(false));
      } else {
        setBuffering(false);
      }
    };

    if (Hls.isSupported() && (looksLikeHls || !/\.(mp4|mkv|webm|ts)(\?|$)/i.test(src))) {
      const hls = new Hls({
        enableWorker: true,
        lowLatencyMode: false,
        capLevelToPlayerSize: true,
        backBufferLength: 4,
        maxBufferLength: 10,
        maxMaxBufferLength: 16,
      });
      hlsRef.current = hls;
      attachErrorAndParsed(hls);
      hls.loadSource(src);
      hls.attachMedia(video);
    } else if (video.canPlayType('application/vnd.apple.mpegurl') || !looksLikeHls) {
      startNative();
    } else {
      setBuffering(false);
      setErrorMsg('Unsupported format');
    }

    return cleanup;
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [channel.id, channel.streamUrl, reloadKey]);

  const epg = getChannelEpgSnapshot(channel, epgMap, nowTick);
  const accentText = incognito ? 'text-[#818cf8]' : 'text-[#e50914]';
  const accentBg = incognito ? 'bg-[#818cf8]' : 'bg-[#e50914]';

  return (
    <div style={style} className="absolute top-0 flex h-full flex-col gap-2.5 overflow-hidden">
      {/* Spotless 16:9 video frame — NO 1/2 badges, NO Audio pill inside video */}
      <div
        role="button"
        tabIndex={0}
        onClick={() => onTap(slotIndex)}
        onKeyDown={(e) => {
          if (e.key === ' ' || e.key === 'Enter') {
            e.preventDefault();
            onTap(slotIndex);
          }
        }}
        className={`relative aspect-video max-h-full w-full shrink cursor-pointer overflow-hidden rounded-[10px] bg-[#0a0a10] focus:outline-none ${
          isFocused ? 'ring-2 ring-white' : 'ring-1 ring-white/15'
        }`}
      >
        <video
          ref={videoRef}
          playsInline
          autoPlay={!isPaused}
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

        {/* Quiet centered pause icon only when this screen is paused */}
        {isPaused && !errorMsg && (
          <div className="pointer-events-none absolute inset-0 flex items-center justify-center">
            <div
              className={`flex items-center justify-center rounded-full bg-black/65 ring-1 ring-white/25 ${
                compactDetails ? 'h-9 w-9' : 'h-12 w-12'
              }`}
            >
              <Pause className={`${compactDetails ? 'h-4 w-4' : 'h-5 w-5'} fill-white text-white`} />
            </div>
          </div>
        )}

        {/* Minimal corner buffering spinner only (no arrow, no text) */}
        {buffering && !isPaused && !errorMsg && (
          <div className="pointer-events-none absolute left-2.5 top-2.5 flex h-6 w-6 items-center justify-center rounded-full bg-black/65">
            <div className="h-3.5 w-3.5 animate-spin rounded-full border-2 border-white/25 border-t-white" />
          </div>
        )}

        {/* Single-tile error state (never disturbs the other running screen) */}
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

      {/* Per-screen details block directly beneath this matching video */}
      {showDetails && (
        <div className="flex min-w-0 flex-col gap-1.5 px-0.5">
          <div className="flex items-center gap-2.5">
            <div
              className={`flex shrink-0 items-center justify-center overflow-hidden rounded-full font-bold text-white ring-1 ring-white/15 ${
                compactDetails ? 'h-7 w-7 text-[10px]' : 'h-9 w-9 text-xs'
              }`}
              style={{ backgroundColor: getChannelColor(channel.name) }}
            >
              {channel.logoUrl ? (
                <img
                  src={channel.logoUrl}
                  alt={channel.name}
                  referrerPolicy="no-referrer"
                  className="h-full w-full bg-[#18181c] object-contain p-1"
                />
              ) : (
                getChannelInitials(channel.name)
              )}
            </div>
            <div className="min-w-0 flex-1">
              <p
                className={`font-display truncate font-bold ${
                  compactDetails ? 'text-xs' : 'text-[15px]'
                } ${isFocused ? 'text-white' : 'text-[#f5f5f8]/85'}`}
              >
                {channel.name}
              </p>
              <p className={`truncate text-[#a8a8b8] ${compactDetails ? 'text-[10.5px]' : 'text-xs'}`}>
                {effectiveCategory}
                {hasAudio && (
                  <>
                    <span> · </span>
                    <span className={`font-semibold ${accentText}`}>Audio</span>
                  </>
                )}
                {isPaused && (
                  <>
                    <span> · </span>
                    <span className="font-semibold text-white/85">Paused</span>
                  </>
                )}
              </p>
            </div>
          </div>

          {epg && (
            <div className="flex flex-col gap-1">
              <div className={`flex items-center justify-between gap-2 ${compactDetails ? 'text-[10.5px]' : 'text-xs'}`}>
                <span className={`truncate ${isFocused ? 'text-[#f5f5f8]/90' : 'text-[#f5f5f8]/70'}`}>
                  {epg.now.title}
                </span>
                {!compactDetails && (
                  <span className="shrink-0 tabular-nums text-[#a8a8b8]">
                    {formatTimeRange(epg.now.startMs, epg.now.stopMs)}
                  </span>
                )}
              </div>
              <div className="h-[3px] w-full overflow-hidden rounded-full bg-white/15">
                <div
                  className={`h-full ${hasAudio ? accentBg : 'bg-white/45'}`}
                  style={{ width: `${Math.max(0, Math.min(100, epg.progressPct))}%` }}
                />
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}

interface DualViewStageProps {
  slots: IptvChannel[];
  focusedSlot: number;
  pausedSlots: [boolean, boolean];
  menuOpen: boolean;
  categoryMap: Map<string, string>;
  brandByChannelId: Map<string, string>;
  epgMap: EpgMap;
  nowTick: number;
  incognito: boolean;
  volume: number;
  splitActivePct?: number;
  consumeAdoptedHls?: (slotIndex: number, channelId: string, streamUrl: string) => Hls | null;
  registerSlotHandoff?: (slotIndex: number, claimFn: DualSlotClaimFn | null) => void;
  onTapTile: (slotIndex: number) => void;
}

export function DualViewStage({
  slots,
  focusedSlot,
  pausedSlots,
  menuOpen,
  categoryMap,
  brandByChannelId,
  epgMap,
  nowTick,
  incognito,
  volume,
  splitActivePct = 70,
  consumeAdoptedHls,
  registerSlotHandoff,
  onTapTile,
}: DualViewStageProps) {
  const safeSlots = slots.length >= 2 ? slots.slice(0, 2) : slots.length === 1 ? [slots[0], slots[0]] : [];
  if (safeSlots.length < 2) return null;

  const leftActive = focusedSlot === 0;
  const activePct = Math.min(90, Math.max(50, Math.round(splitActivePct)));
  const passivePct = 100 - activePct;

  return (
    <div className="h-full w-full bg-[#050508] px-4 py-3">
      {/* Persistent container keeps Slot 0 & Slot 1 mounted so flipping
          active/passive split in place causes ZERO buffering or reload! */}
      <div className="relative h-full w-full">
        {[0, 1].map((slotIdx) => {
          const isActive = slotIdx === focusedSlot;
          const posStyle: React.CSSProperties = leftActive
            ? slotIdx === 0
              ? { left: '0%', width: `calc(${activePct}% - 6px)` }
              : { left: `calc(${activePct}% + 6px)`, width: `calc(${passivePct}% - 6px)` }
            : slotIdx === 0
            ? { left: '0%', width: `calc(${passivePct}% - 6px)` }
            : { left: `calc(${passivePct}% + 6px)`, width: `calc(${activePct}% - 6px)` };

          const ch = safeSlots[slotIdx];
          return (
            <DualViewColumn
              key={slotIdx}
              channel={ch}
              effectiveCategory={getDisplayCategory(ch, categoryMap, brandByChannelId)}
              epgMap={epgMap}
              nowTick={nowTick}
              slotIndex={slotIdx}
              isFocused={isActive}
              hasAudio={isActive}
              isPaused={pausedSlots[slotIdx] ?? false}
              compactDetails={!isActive}
              showDetails={!menuOpen}
              incognito={incognito}
              volume={volume}
              style={posStyle}
              consumeAdoptedHls={consumeAdoptedHls}
              registerSlotHandoff={registerSlotHandoff}
              onTap={onTapTile}
            />
          );
        })}
      </div>
    </div>
  );
}
