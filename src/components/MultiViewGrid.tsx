import { useEffect, useRef, useState } from 'react';
import Hls from 'hls.js';
import { Maximize2, RotateCw, Volume2, VolumeX } from 'lucide-react';
import { getChannelColor, getChannelInitials } from '../data/defaultPlaylists';
import type { IptvChannel } from '../types/iptv';

export type MultiViewMode = 1 | 2 | 4;

interface MultiViewTileProps {
  channel: IptvChannel;
  slotIndex: number;
  mode: 2 | 4;
  isFocused: boolean;
  isArmed: boolean;
  hasAudio: boolean;
  incognito: boolean;
  volume: number;
  onActivateTile: (slotIndex: number) => void;
}

function MultiViewTile({
  channel,
  slotIndex,
  mode,
  isFocused,
  isArmed,
  hasAudio,
  incognito,
  volume,
  onActivateTile,
}: MultiViewTileProps) {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const hlsRef = useRef<Hls | null>(null);
  const [buffering, setBuffering] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  // Sync mute state immediately when active audio slot changes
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

  const accentRing = incognito ? 'ring-[#818cf8]' : 'ring-[#e50914]';
  const accentBg = incognito ? 'bg-[#818cf8] text-[#0b0b12]' : 'bg-[#e50914] text-white';

  return (
    <div
      role="button"
      tabIndex={0}
      onClick={() => onActivateTile(slotIndex)}
      onKeyDown={(e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          onActivateTile(slotIndex);
        }
      }}
      className={`group relative h-full w-full cursor-pointer overflow-hidden rounded-lg bg-[#09090d] transition-shadow focus:outline-none ${
        isFocused
          ? `ring-2 ring-white ${isArmed ? 'shadow-[0_0_0_3px_rgba(255,255,255,0.2)]' : ''}`
          : isArmed
          ? `ring-2 ${accentRing}`
          : 'ring-1 ring-white/15'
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

      {/* Buffering corner indicator (no arrow) */}
      {buffering && !errorMsg && (
        <div className="pointer-events-none absolute left-2 top-2 flex items-center gap-1.5 rounded-full bg-black/70 px-2 py-1 backdrop-blur-sm">
          <div className="h-3.5 w-3.5 animate-spin rounded-full border-2 border-white/25 border-t-white" />
          <span className="text-[10px] font-medium text-white/90">Buffering…</span>
        </div>
      )}

      {/* Single-tile error state (never disturbs other running screens) */}
      {errorMsg && (
        <div className="absolute inset-0 flex flex-col items-center justify-center gap-2 bg-[#0c0c12]/90 px-3 text-center">
          <p className="text-xs font-semibold text-white">{channel.name}</p>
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

      {/* Top-right compact audio pill */}
      <div className="pointer-events-none absolute right-2 top-2 flex items-center gap-1.5">
        {isArmed && (
          <span className={`rounded-full px-2 py-0.5 text-[9.5px] font-bold ${accentBg}`}>
            OK: Full Screen
          </span>
        )}
        <span
          className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[9.5px] font-bold backdrop-blur-sm ${
            hasAudio ? accentBg : 'bg-black/65 text-white/75'
          }`}
        >
          {hasAudio ? <Volume2 className="h-3 w-3" /> : <VolumeX className="h-3 w-3" />}
          {hasAudio ? 'AUDIO' : 'MUTED'}
        </span>
      </div>

      {/* Bottom slim label strip */}
      <div className="pointer-events-none absolute inset-x-0 bottom-0 flex items-center justify-between gap-2 bg-gradient-to-t from-black/85 via-black/45 to-transparent px-2.5 pb-2 pt-6">
        <div className="flex min-w-0 items-center gap-2">
          <span className={`flex h-5 w-5 shrink-0 items-center justify-center rounded-full text-[10px] font-bold ${isFocused || isArmed ? accentBg : 'bg-white/20 text-white'}`}>
            {slotIndex + 1}
          </span>
          <div
            className="flex h-6 w-6 shrink-0 items-center justify-center overflow-hidden rounded-full text-[9px] font-bold text-white"
            style={{ backgroundColor: getChannelColor(channel.name) }}
          >
            {channel.logoUrl ? (
              <img
                src={channel.logoUrl}
                alt=""
                referrerPolicy="no-referrer"
                className="h-full w-full bg-[#18181c] object-contain p-0.5"
              />
            ) : (
              getChannelInitials(channel.name)
            )}
          </div>
          <span className="truncate text-xs font-semibold text-white drop-shadow">
            {channel.name}
          </span>
        </div>
        <span className="hidden shrink-0 items-center gap-1 text-[10px] text-white/70 sm:inline-flex">
          <Maximize2 className="h-3 w-3" />
          {isFocused ? (isArmed ? '2nd OK' : 'OK') : ''}
        </span>
      </div>
    </div>
  );
}

interface MultiViewGridProps {
  mode: 2 | 4;
  slots: IptvChannel[];
  focusedSlot: number;
  armedSlot: number | null;
  menuOpen: boolean;
  incognito: boolean;
  volume: number;
  onActivateTile: (slotIndex: number) => void;
}

export function MultiViewGrid({
  mode,
  slots,
  focusedSlot,
  armedSlot,
  menuOpen,
  incognito,
  volume,
  onActivateTile,
}: MultiViewGridProps) {
  const visibleSlots = slots.slice(0, mode);
  const gridCols = mode === 2 ? 'grid-cols-2 grid-rows-1' : 'grid-cols-2 grid-rows-2';

  return (
    <div
      className={`grid h-full w-full gap-1.5 bg-[#050508] p-1.5 transition-[padding-bottom] duration-150 ${gridCols} ${
        menuOpen ? (mode === 2 ? 'pb-[190px]' : 'pb-[180px]') : ''
      }`}
    >
      {visibleSlots.map((ch, idx) => (
        <MultiViewTile
          key={`${idx}-${ch.id}`}
          channel={ch}
          slotIndex={idx}
          mode={mode}
          isFocused={idx === focusedSlot}
          isArmed={armedSlot === idx}
          hasAudio={idx === focusedSlot}
          incognito={incognito}
          volume={volume}
          onActivateTile={onActivateTile}
        />
      ))}
    </div>
  );
}
