import { useEffect, useMemo, useRef, useState } from 'react';
import Hls from 'hls.js';
import {
  ArrowLeft,
  Check,
  Columns2,
  Copy,
  ExternalLink,
  EyeOff,
  Maximize,
  Minimize,
  Pause,
  Play,
  RotateCw,
  SkipBack,
  SkipForward,
  SlidersHorizontal,
  Square,
  Star,
  Tv,
  Volume2,
  VolumeX,
  X,
} from 'lucide-react';
import {
  DualViewStage,
  bindManagedHlsListeners,
  clearManagedHlsListeners,
  type DualSlotClaimFn,
  type MultiViewMode,
} from './MultiViewGrid';
import {
  MAX_RECENT_DISPLAY,
  type BrandGroup,
  buildDisplayCategories,
  formatTimeRange,
  getChannelColor,
  getChannelEpgSnapshot,
  getChannelInitials,
  getChannelServers,
  getChannelUpcomingEpg,
  getDisplayCategory,
} from '../data/defaultPlaylists';
import type {
  EpgMap,
  IptvChannel,
  PlaybackResolutionMode,
  PlayerStep2Mode,
  PlayerStepMode,
  PlayerStripNavMode,
} from '../types/iptv';

function stepModeTitle(mode: PlayerStepMode | 'menu'): string {
  switch (mode) {
    case 'menu':
      return 'Menu';
    case 'recent':
      return 'Recent';
    case 'frequent':
      return 'Frequent';
    case 'favorite':
      return 'Favorites';
    case 'category':
      return 'Category';
    case 'all':
      return 'All';
    default:
      return 'Off';
  }
}

function formatResChipLabel(mode: PlaybackResolutionMode): string {
  switch (mode) {
    case '480':
      return '480p';
    case '720':
      return '720p';
    case '1080':
      return '1080p';
    default:
      return 'Auto';
  }
}

function applyHlsResolutionCap(hls: Hls | null, cap: '480' | '720' | '1080') {
  if (!hls || !hls.levels || hls.levels.length === 0) return;
  const maxHeight = cap === '480' ? 480 : cap === '720' ? 720 : 1080;

  // Check whether levels are ordered non-decreasingly by height (autoLevelCapping assumes ascending indices)
  let prevH = -1;
  let isAscending = true;
  let bestAllowedIdx = -1;
  let bestAllowedHeight = -1;
  let lowestIdx = 0;
  let lowestHeight = Number.POSITIVE_INFINITY;
  let maxStreamHeight = 0;

  hls.levels.forEach((lvl, idx) => {
    const h = lvl.height ?? 0;
    if (h > 0) {
      if (h < prevH) isAscending = false;
      prevH = h;
      if (h > maxStreamHeight) maxStreamHeight = h;
      if (h < lowestHeight) {
        lowestHeight = h;
        lowestIdx = idx;
      }
      if (h <= maxHeight && h >= bestAllowedHeight) {
        bestAllowedHeight = h;
        bestAllowedIdx = idx;
      }
    }
  });

  const targetIdx = bestAllowedIdx >= 0 ? bestAllowedIdx : lowestIdx;
  if (cap === '1080' && (maxStreamHeight === 0 || maxStreamHeight <= 1080)) {
    // Allow full ABR when stream peaks at <= 1080p
    hls.autoLevelCapping = -1;
    hls.nextLevel = -1;
    return;
  }

  if (isAscending) {
    hls.autoLevelCapping = targetIdx;
    if (hls.currentLevel >= 0 && (hls.levels[hls.currentLevel]?.height ?? 0) > maxHeight) {
      hls.nextLevel = targetIdx;
    } else {
      hls.nextLevel = -1;
    }
  } else {
    // Descending/unsorted variant order: pin explicit best level <= cap
    hls.autoLevelCapping = -1;
    hls.nextLevel = targetIdx;
    if (hls.currentLevel >= 0 && (hls.levels[hls.currentLevel]?.height ?? 0) > maxHeight) {
      hls.loadLevel = targetIdx;
    }
  }
}

interface WatchViewProps {
  channel: IptvChannel;
  queue: IptvChannel[];
  brandGroups?: BrandGroup[];
  recentIds?: string[];
  watchCounts?: Record<string, number>;
  favorites: Set<string>;
  step2Mode?: PlayerStep2Mode;
  step3Mode?: PlayerStepMode;
  step4Mode?: PlayerStepMode;
  controlsTimeoutSeconds?: number;
  stripNavMode?: PlayerStripNavMode;
  dualViewSplitPct?: number;
  showRemoteHints?: boolean;
  remoteHintsOpacity?: number;
  playbackResolutionMode?: PlaybackResolutionMode;
  onSelectPlaybackResolutionMode?: (mode: PlaybackResolutionMode) => void;
  bufferStartMs?: number;
  bufferMaxSec?: number;
  autoBufferBoost?: boolean;
  serverTimeoutSeconds?: number;
  autoAudioLeveling?: boolean;
  errorSkipSeconds?: number;
  showSkipNowButton?: boolean;
  showStayHereButton?: boolean;
  epgMap: EpgMap;
  syncOffsets?: Record<string, number>;
  onSetSyncOffset?: (channelId: string, offsetMs: number) => void;
  savedMultiViewSlots?: string[];
  onSaveMultiViewSlots?: (slotIds: string[]) => void;
  nowTick: number;
  incognito?: boolean;
  onBack: () => void;
  onSelectChannel: (channel: IptvChannel) => void;
  onToggleFavorite: (channelId: string) => void;
  onHideChannel?: (channelId: string) => void;
  onRecordChannelFailure?: (channelId: string) => void;
}

export function WatchView({
  channel,
  queue,
  brandGroups = [],
  recentIds = [],
  watchCounts = {},
  favorites,
  step2Mode = 'recent',
  step3Mode = 'category',
  step4Mode = 'all',
  controlsTimeoutSeconds = 10,
  stripNavMode = 'instant',
  dualViewSplitPct = 70,
  showRemoteHints = true,
  remoteHintsOpacity = 45,
  playbackResolutionMode = 'auto',
  onSelectPlaybackResolutionMode,
  bufferStartMs = 1200,
  bufferMaxSec = 18,
  autoBufferBoost = true,
  serverTimeoutSeconds = 4,
  autoAudioLeveling = true,
  errorSkipSeconds = 3,
  showSkipNowButton = true,
  showStayHereButton = true,
  epgMap,
  syncOffsets = {},
  onSetSyncOffset,
  savedMultiViewSlots = [],
  onSaveMultiViewSlots,
  nowTick,
  incognito = false,
  onBack,
  onSelectChannel,
  onToggleFavorite,
  onHideChannel,
  onRecordChannelFailure,
}: WatchViewProps) {
  const slotVideo0Ref = useRef<HTMLVideoElement | null>(null);
  const slotVideo1Ref = useRef<HTMLVideoElement | null>(null);
  const slotHls0Ref = useRef<Hls | null>(null);
  const slotHls1Ref = useRef<Hls | null>(null);
  const playerBoxRef = useRef<HTMLDivElement | null>(null);
  const stripScrollRef = useRef<HTMLDivElement | null>(null);
  const stripScrollRafRef = useRef<number | null>(null);
  const activeSlotRef = useRef<0 | 1>(0);
  const [activeSlot, setActiveSlot] = useState<0 | 1>(0);
  const loadedChannelIdsRef = useRef<[string, string]>(['', '']);
  const skipEffectForChannelIdRef = useRef<string | null>(null);
  const pendingAdoptToDualRef = useRef<{
    slotIndex: number;
    channelId: string;
    streamUrl: string;
    hls: Hls;
  } | null>(null);
  const pendingAdoptToSingleRef = useRef<{
    channelId: string;
    streamUrl: string;
    hls: Hls;
  } | null>(null);
  const dualSlotClaimRef = useRef<[DualSlotClaimFn | null, DualSlotClaimFn | null]>([null, null]);
  const preloadTokenRef = useRef(0);
  const preloadTimeoutRef = useRef<number | null>(null);
  const hasPlayedOnceRef = useRef(false);
  const mutedRef = useRef(false);
  const volumeRef = useRef(0.9);
  const lastDirRef = useRef<-1 | 1>(1);
  const lastSourceRef = useRef<{
    mode: 'recent' | 'frequent' | 'favorite' | 'category' | 'all';
    category: string;
    step: 0 | 1 | 2 | 3 | 4;
  }>({ mode: 'all', category: channel.category || 'Other', step: 0 });

  const getSlotVideo = (slot: 0 | 1) => (slot === 0 ? slotVideo0Ref.current : slotVideo1Ref.current);
  const getSlotHls = (slot: 0 | 1) => (slot === 0 ? slotHls0Ref.current : slotHls1Ref.current);
  const setSlotHls = (slot: 0 | 1, instance: Hls | null) => {
    if (slot === 0) slotHls0Ref.current = instance;
    else slotHls1Ref.current = instance;
  };
  const getActiveVideo = () => getSlotVideo(activeSlotRef.current);

  const [playing, setPlaying] = useState(false);
  const [muted, setMuted] = useState(false);
  const [volume, setVolume] = useState(0.9);
  const [buffering, setBuffering] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [errorSkipCountdown, setErrorSkipCountdown] = useState<number | null>(null);
  const [autoSkipCancelled, setAutoSkipCancelled] = useState(false);
  const [pendingSwitch, setPendingSwitch] = useState<{
    channel: IptvChannel;
    dir: -1 | 1;
    step: 0 | 1 | 2 | 3 | 4;
    fromTape: boolean;
    mode: 'recent' | 'frequent' | 'favorite' | 'category' | 'all';
    category: string;
    error: string | null;
    countdown: number | null;
  } | null>(null);
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [copied, setCopied] = useState(false);
  const [reloadNonce, setReloadNonce] = useState(0);
  // 0=fullscreen (clean), 1=menu only, 2=recent strip, 3=category strip, 4=all channels strip
  const [downStep, setDownStep] = useState<0 | 1 | 2 | 3 | 4>(0);
  const [lastVisibleStep, setLastVisibleStep] = useState<1 | 2 | 3 | 4>(1);
  const [stepDirection, setStepDirection] = useState<'forward' | 'backward'>('forward');
  const [overlayMounted, setOverlayMounted] = useState(false);
  const prevVisibleStepRef = useRef<0 | 1 | 2 | 3 | 4>(0);
  const lastStripSnapRef = useRef<{
    mode: PlayerStepMode | 'menu';
    channels: IptvChannel[];
    activeStripIdx: number;
    cursorStripIdx: number;
    windowStart: number;
    windowed: IptvChannel[];
    leftPx: number;
    rightPx: number;
    category: string;
  } | null>(null);
  const [browseStripIdx, setBrowseStripIdx] = useState<number>(0);
  const [stripCategory, setStripCategory] = useState<string>(channel.category || 'General');
  const [zapToastVisible, setZapToastVisible] = useState(false);
  const [syncPanelOpen, setSyncPanelOpen] = useState(false);
  const [resPanelOpen, setResPanelOpen] = useState(false);
  const [serverPanelOpen, setServerPanelOpen] = useState(false);
  const [syncStatusMsg, setSyncStatusMsg] = useState<string | null>(null);
  const [activeServerIdx, setActiveServerIdx] = useState(0);
  const [autoPromoted1080, setAutoPromoted1080] = useState(false);
  const [multiViewMode, setMultiViewMode] = useState<MultiViewMode>(1);
  const [multiViewSlots, setMultiViewSlots] = useState<IptvChannel[]>([]);
  const [focusedSlot, setFocusedSlot] = useState(0);
  const [pausedSlots, setPausedSlots] = useState<[boolean, boolean]>([false, false]);
  const [zoomReturn, setZoomReturn] = useState<{
    mode: 2;
    slots: IptvChannel[];
    activeSlot: number;
  } | null>(null);
  const hideTimerRef = useRef<number | null>(null);
  const toastTimerRef = useRef<number | null>(null);
  const syncStatusTimerRef = useRef<number | null>(null);
  const activeTimeoutRef = useRef<number | null>(null);
  const activeServerIdxRef = useRef(0);
  const loadedServerIdxRef = useRef<[number, number]>([0, 0]);
  const lastZapAnchorRef = useRef<{ channelId: string; atMs: number } | null>(null);
  const failedSweepIdsRef = useRef<Set<string>>(new Set());
  const preserveSweepOnNextMountRef = useRef(false);
  const pendingCascadeFailRef = useRef<((msg: string) => void) | null>(null);
  const activeFailHandlerRef = useRef<((msg: string) => void) | null>(null);
  const stallTimestampsRef = useRef<number[]>([]);
  const boostedBufferRef = useRef(false);
  const autoCooldownUntilRef = useRef(0);
  const audioCtxRef = useRef<AudioContext | null>(null);
  const audioGraphMapRef = useRef<
    Map<
      HTMLVideoElement,
      {
        source: MediaElementAudioSourceNode;
        compressor: DynamicsCompressorNode;
        makeup: GainNode;
        delay: DelayNode;
      }
    >
  >(new Map());
  const videoDelayCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const videoDelayFramesRef = useRef<Array<{ canvas: HTMLCanvasElement; ts: number }>>([]);
  const [hasDelayedVideoFrame, setHasDelayedVideoFrame] = useState(false);
  const overlayTimeoutMs = Math.max(1000, controlsTimeoutSeconds * 1000);
  const overlayTimeoutMsRef = useRef<number>(overlayTimeoutMs);
  overlayTimeoutMsRef.current = overlayTimeoutMs;

  const effectiveResCap: '480' | '720' | '1080' =
    playbackResolutionMode === 'auto'
      ? autoPromoted1080
        ? '1080'
        : '720'
      : playbackResolutionMode;
  const effectiveResCapRef = useRef<'480' | '720' | '1080'>(effectiveResCap);
  effectiveResCapRef.current = effectiveResCap;
  const serverTimeoutMs = Math.max(1, Math.min(10, Math.round(serverTimeoutSeconds))) * 1000;
  const serverTimeoutMsRef = useRef<number>(serverTimeoutMs);
  serverTimeoutMsRef.current = serverTimeoutMs;

  const currentSyncMs = Math.max(-2000, Math.min(2000, Math.round(syncOffsets[channel.id] ?? 0)));

  const showSyncToast = (msg: string) => {
    setSyncStatusMsg(msg);
    if (syncStatusTimerRef.current !== null) window.clearTimeout(syncStatusTimerRef.current);
    syncStatusTimerRef.current = window.setTimeout(() => setSyncStatusMsg(null), 2600);
  };

  const rememberZapAnchor = (channelId: string) => {
    lastZapAnchorRef.current = { channelId, atMs: Date.now() };
  };

  const resolveZapAnchorId = () => {
    if (pendingSwitch?.channel) return pendingSwitch.channel.id;
    const saved = lastZapAnchorRef.current;
    if (saved && Date.now() - saved.atMs <= 10000) {
      return saved.channelId;
    }
    return channel.id;
  };

  const applyAudioProcessingToVideo = (
    slot: 0 | 1,
    video: HTMLVideoElement | null,
    delayMs: number,
    levelingEnabled: boolean
  ) => {
    if (!video) return;
    const clampedSec = Math.max(0, Math.min(2, delayMs / 1000));
    const existing = audioGraphMapRef.current.get(video);
    if (!existing && clampedSec <= 0 && !levelingEnabled) return;

    // Never attach MediaElementAudioSourceNode onto cross-origin native streams (non-MSE),
    // because Chromium/Edge outputs zeroes (silences audio) when CORS headers are absent.
    const curSrc = video.currentSrc || video.getAttribute('src') || '';
    const isSameOriginOrBlob =
      curSrc.startsWith('blob:') ||
      (typeof window !== 'undefined' && curSrc.startsWith(window.location.origin));
    const isMseBacked = getSlotHls(slot) !== null;
    if (!existing && !isMseBacked && !isSameOriginOrBlob) {
      if (clampedSec > 0) {
        showSyncToast('Live audio delay needs an HLS stream in browser; works natively on Android TV APK.');
      }
      return;
    }

    try {
      const AudioCtor =
        window.AudioContext ||
        (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
      if (!AudioCtor) return;
      if (!audioCtxRef.current) {
        audioCtxRef.current = new AudioCtor();
      }
      const ctx = audioCtxRef.current;
      if (ctx.state === 'suspended') {
        void ctx.resume().catch(() => {});
      }
      let graph = existing;
      if (!graph) {
        const source = ctx.createMediaElementSource(video);
        const compressor = ctx.createDynamicsCompressor();
        const makeup = ctx.createGain();
        const delay = ctx.createDelay(2.5);
        source.connect(compressor);
        compressor.connect(makeup);
        makeup.connect(delay);
        delay.connect(ctx.destination);
        graph = { source, compressor, makeup, delay };
        audioGraphMapRef.current.set(video, graph);
      }
      const now = ctx.currentTime;
      graph.compressor.threshold.setTargetAtTime(levelingEnabled ? -20 : 0, now, 0.04);
      graph.compressor.knee.setTargetAtTime(levelingEnabled ? 12 : 0, now, 0.04);
      graph.compressor.ratio.setTargetAtTime(levelingEnabled ? 3.5 : 1, now, 0.04);
      graph.compressor.attack.setTargetAtTime(0.008, now, 0.04);
      graph.compressor.release.setTargetAtTime(0.16, now, 0.04);
      graph.makeup.gain.setTargetAtTime(levelingEnabled ? 1.35 : 1.0, now, 0.04);
      graph.delay.delayTime.setTargetAtTime(clampedSec, now, 0.02);
    } catch {
      if (clampedSec > 0) {
        showSyncToast('Audio delay blocked by browser CORS policy on this stream.');
      }
    }
  };

  useEffect(() => {
    const curSlot = activeSlotRef.current;
    const otherSlot: 0 | 1 = curSlot === 0 ? 1 : 0;
    const activeVideo = getSlotVideo(curSlot);
    const standbyVideo = getSlotVideo(otherSlot);
    applyAudioProcessingToVideo(curSlot, activeVideo, currentSyncMs > 0 ? currentSyncMs : 0, autoAudioLeveling);
    applyAudioProcessingToVideo(otherSlot, standbyVideo, 0, false);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [currentSyncMs, activeSlot, channel.id, autoAudioLeveling, buffering, playing]);

  // Clear buffered video delay frames when switching channels or disabling negative delay
  useEffect(() => {
    videoDelayFramesRef.current = [];
    setHasDelayedVideoFrame(false);
    if (currentSyncMs >= 0) {
      const overlay = videoDelayCanvasRef.current;
      if (overlay) {
        const ctx = overlay.getContext('2d');
        ctx?.clearRect(0, 0, overlay.width, overlay.height);
      }
      return;
    }

    const targetDelayMs = Math.min(2000, Math.abs(currentSyncMs));
    let rafId = 0;
    let lastCaptureTs = 0;
    let aborted = false;

    const tick = (now: number) => {
      if (aborted) return;
      const video = getSlotVideo(activeSlotRef.current);
      const overlay = videoDelayCanvasRef.current;
      if (video && overlay && video.readyState >= 2 && video.videoWidth > 0 && video.videoHeight > 0) {
        const maxW = 960;
        const scale = video.videoWidth > maxW ? maxW / video.videoWidth : 1;
        const frameW = Math.max(160, Math.round(video.videoWidth * scale));
        const frameH = Math.max(90, Math.round(video.videoHeight * scale));
        if (overlay.width !== frameW || overlay.height !== frameH) {
          overlay.width = frameW;
          overlay.height = frameH;
        }

        if (!video.paused && now - lastCaptureTs >= 40) {
          lastCaptureTs = now;
          try {
            const snap = document.createElement('canvas');
            snap.width = frameW;
            snap.height = frameH;
            const snapCtx = snap.getContext('2d');
            if (snapCtx) {
              snapCtx.drawImage(video, 0, 0, frameW, frameH);
              videoDelayFramesRef.current.push({ canvas: snap, ts: now });
            }
          } catch {
            aborted = true;
            videoDelayFramesRef.current = [];
            setHasDelayedVideoFrame(false);
            const clearCtx = overlay.getContext('2d');
            clearCtx?.clearRect(0, 0, overlay.width, overlay.height);
            showSyncToast('Video delay unavailable for this protected stream.');
            return;
          }
        }

        const frames = videoDelayFramesRef.current;
        let chosen = frames[0];
        while (frames.length > 1 && now - frames[1].ts >= targetDelayMs) {
          frames.shift();
          chosen = frames[0];
        }
        // Keep queue bounded tightly to targetDelayMs + 600ms
        while (frames.length > 65 || (frames.length > 2 && now - frames[0].ts > targetDelayMs + 600)) {
          frames.shift();
          chosen = frames[0];
        }

        const outCtx = overlay.getContext('2d');
        if (outCtx && chosen) {
          outCtx.clearRect(0, 0, overlay.width, overlay.height);
          outCtx.drawImage(chosen.canvas, 0, 0, overlay.width, overlay.height);
          setHasDelayedVideoFrame(true);
        }
      }
      rafId = window.requestAnimationFrame(tick);
    };

    rafId = window.requestAnimationFrame(tick);
    return () => {
      aborted = true;
      window.cancelAnimationFrame(rafId);
      videoDelayFramesRef.current = [];
      setHasDelayedVideoFrame(false);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [currentSyncMs, activeSlot, channel.id]);

  useEffect(() => {
    if (downStep !== 1) {
      setSyncPanelOpen(false);
      setResPanelOpen(false);
      setServerPanelOpen(false);
    }
  }, [downStep]);

  // Apply Track/Level capping live when user picks Auto / 480p / 720p / 1080p
  useEffect(() => {
    if (multiViewMode !== 1) return;
    applyHlsResolutionCap(getSlotHls(activeSlotRef.current), effectiveResCap);
  }, [effectiveResCap, activeSlot, multiViewMode]);

  // Smart Auto: start <=720p and step up to 1080p after 7s of healthy steady playback
  useEffect(() => {
    if (playbackResolutionMode !== 'auto') {
      setAutoPromoted1080(false);
      return;
    }
    if (multiViewMode !== 1 || autoPromoted1080 || buffering || !playing || errorMsg) {
      return;
    }
    const startedAt = Date.now();
    const minWaitCheck = window.setInterval(() => {
      if (Date.now() - startedAt < 7000) return;
      const video = getActiveVideo();
      if (!video || video.paused || Date.now() < autoCooldownUntilRef.current) return;
      let bufferedAhead = 0;
      try {
        if (video.buffered && video.buffered.length > 0) {
          bufferedAhead = video.buffered.end(video.buffered.length - 1) - video.currentTime;
        }
      } catch {
        // Ignore buffered read failures
      }
      const requiredAheadSec = Math.min(4.5, Math.max(2.5, bufferMaxSec / 4));
      if (bufferedAhead >= requiredAheadSec) {
        setAutoPromoted1080(true);
        applyHlsResolutionCap(getSlotHls(activeSlotRef.current), '1080');
        window.clearInterval(minWaitCheck);
      }
    }, 1000);
    return () => window.clearInterval(minWaitCheck);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [channel.id, playbackResolutionMode, autoPromoted1080, buffering, playing, errorMsg, multiViewMode]);

  const buildAutoFilledSlots = (primary: IptvChannel, needed: number): IptvChannel[] => {
    const result: IptvChannel[] = [primary];
    const seen = new Set<string>([primary.id]);
    const byId = new Map(queue.map((c) => [c.id, c]));
    const tryAdd = (ch: IptvChannel | undefined) => {
      if (!ch || seen.has(ch.id) || result.length >= needed) return;
      seen.add(ch.id);
      result.push(ch);
    };
    for (const id of savedMultiViewSlots) tryAdd(byId.get(id));
    for (const id of recentIds) tryAdd(byId.get(id));
    for (const ch of queue) tryAdd(ch);
    while (result.length < needed) result.push(primary);
    return result;
  };

  const toggleActiveSlotPause = () => {
    const safeIdx = focusedSlot === 1 ? 1 : 0;
    setPausedSlots((prev) => {
      const next: [boolean, boolean] = [prev[0], prev[1]];
      next[safeIdx] = !next[safeIdx];
      return next;
    });
  };

  const handoffSingleToDual = (targetSlotIdx: number, targetChannel: IptvChannel) => {
    cancelPendingSwitch();
    const curSlot = activeSlotRef.current;
    const curHls = getSlotHls(curSlot);
    const canReuse =
      Boolean(curHls) &&
      !errorMsg &&
      loadedChannelIdsRef.current[curSlot] === targetChannel.id &&
      (curHls!.levels?.length ?? 0) > 0;
    if (pendingAdoptToDualRef.current?.hls && pendingAdoptToDualRef.current.hls !== curHls) {
      clearManagedHlsListeners(pendingAdoptToDualRef.current.hls);
      try {
        pendingAdoptToDualRef.current.hls.destroy();
      } catch {
        // Ignore cleanup errors
      }
      pendingAdoptToDualRef.current = null;
    }
    if (canReuse && curHls) {
      clearManagedHlsListeners(curHls);
      try {
        curHls.detachMedia();
      } catch {
        // Ignore detach errors
      }
      setSlotHls(curSlot, null);
      loadedChannelIdsRef.current[curSlot] = '';
      pendingAdoptToDualRef.current = {
        slotIndex: targetSlotIdx,
        channelId: targetChannel.id,
        streamUrl: targetChannel.streamUrl,
        hls: curHls,
      };
    } else {
      pendingAdoptToDualRef.current = null;
    }
    teardownSlot(0);
    teardownSlot(1);
  };

  const claimDualSlotForSingle = (slotIdx: number, target: IptvChannel) => {
    const safeIdx = slotIdx === 1 ? 1 : 0;
    const claimed = dualSlotClaimRef.current[safeIdx]?.(target.id, target.streamUrl) ?? null;
    if (pendingAdoptToSingleRef.current?.hls && pendingAdoptToSingleRef.current.hls !== claimed) {
      clearManagedHlsListeners(pendingAdoptToSingleRef.current.hls);
      try {
        pendingAdoptToSingleRef.current.hls.destroy();
      } catch {
        // Ignore cleanup errors
      }
    }
    pendingAdoptToSingleRef.current = claimed
      ? { channelId: target.id, streamUrl: target.streamUrl, hls: claimed }
      : null;
  };

  const consumeAdoptedDualHls = (slotIndex: number, channelId: string, streamUrl: string): Hls | null => {
    const pending = pendingAdoptToDualRef.current;
    if (!pending) return null;
    if (pending.slotIndex === slotIndex && pending.channelId === channelId && pending.streamUrl === streamUrl) {
      pendingAdoptToDualRef.current = null;
      return pending.hls;
    }
    return null;
  };

  const registerDualSlotHandoff = (slotIndex: number, claimFn: DualSlotClaimFn | null) => {
    const safeIdx = slotIndex === 1 ? 1 : 0;
    dualSlotClaimRef.current[safeIdx] = claimFn;
  };

  const enterMultiViewMode = (nextMode: MultiViewMode) => {
    setSyncPanelOpen(false);
    setResPanelOpen(false);
    setServerPanelOpen(false);
    const clamped: MultiViewMode = nextMode === 2 ? 2 : 1;
    if (clamped === 1) {
      const safeIdx = focusedSlot === 1 ? 1 : 0;
      const activeCh = multiViewMode > 1 ? multiViewSlots[safeIdx] ?? channel : channel;
      if (multiViewMode > 1) {
        claimDualSlotForSingle(safeIdx, activeCh);
      }
      setMultiViewMode(1);
      setPausedSlots([false, false]);
      setZoomReturn(null);
      if (activeCh.id !== channel.id) {
        keepStepOnSwitchRef.current = { step: 0, fromTape: false };
        onSelectChannel(activeCh);
      }
      return;
    }
    const baseChannel = multiViewMode > 1 ? multiViewSlots[focusedSlot] ?? channel : channel;
    const filled = buildAutoFilledSlots(baseChannel, 2);
    handoffSingleToDual(0, baseChannel);
    setBuffering(false);
    setErrorMsg(null);
    setMultiViewSlots(filled);
    setFocusedSlot(0);
    setPausedSlots([false, false]);
    setZoomReturn(null);
    setMultiViewMode(2);
    setDownStep(0);
    onSaveMultiViewSlots?.(filled.map((c) => c.id));
  };

  const zoomIntoMultiTile = (slotIdx: number) => {
    setSyncPanelOpen(false);
    setResPanelOpen(false);
    setServerPanelOpen(false);
    const safeIdx = Math.max(0, Math.min(slotIdx, 1));
    setFocusedSlot(safeIdx);
    const target = multiViewSlots[safeIdx] ?? channel;
    if (multiViewMode === 2) {
      claimDualSlotForSingle(safeIdx, target);
      setZoomReturn({
        mode: 2,
        slots: multiViewSlots.slice(0, 2),
        activeSlot: safeIdx,
      });
    }
    setMultiViewMode(1);
    setPausedSlots([false, false]);
    setDownStep(0);
    if (target.id !== channel.id) {
      keepStepOnSwitchRef.current = { step: 0, fromTape: false };
      onSelectChannel(target);
    }
  };

  const handleTapMultiTile = (slotIdx: number) => {
    if (focusedSlot === slotIdx) {
      toggleActiveSlotPause();
    } else {
      setFocusedSlot(slotIdx);
    }
  };

  const restoreMultiViewFromZoom = () => {
    if (!zoomReturn) return;
    const nextSlots = zoomReturn.slots.slice(0, 2);
    const targetIdx = Math.max(0, Math.min(zoomReturn.activeSlot, 1));
    const existingIdx = nextSlots.findIndex(
      (c, i) => i !== targetIdx && i < 2 && c.id === channel.id
    );
    if (existingIdx >= 0) {
      const displaced = nextSlots[targetIdx];
      nextSlots[targetIdx] = channel;
      nextSlots[existingIdx] = displaced;
    } else {
      nextSlots[targetIdx] = channel;
    }
    handoffSingleToDual(targetIdx, channel);
    setMultiViewSlots(nextSlots);
    setFocusedSlot(targetIdx);
    setPausedSlots([false, false]);
    setMultiViewMode(2);
    setZoomReturn(null);
    setDownStep(0);
    onSaveMultiViewSlots?.(nextSlots.map((c) => c.id));
  };

  const toggleDualScreenMode = () => {
    if (multiViewMode === 2) {
      zoomIntoMultiTile(focusedSlot);
    } else if (zoomReturn) {
      restoreMultiViewFromZoom();
    } else {
      enterMultiViewMode(2);
    }
  };

  const handleAdjustSync = (nextMs: number) => {
    const targetCh = (multiViewMode === 2 ? multiViewSlots[focusedSlot] : channel) ?? channel;
    const clamped = Math.max(-2000, Math.min(2000, Math.round(nextMs)));
    onSetSyncOffset?.(targetCh.id, clamped);
    bumpControlsTimer(false, Math.max(overlayTimeoutMsRef.current, 15000));
    if (clamped === 0) {
      showSyncToast('Reset sync to 0ms for this channel.');
    } else if (multiViewMode === 2) {
      showSyncToast(`Saved ${clamped > 0 ? `+${clamped}` : clamped}ms · Switch to 1 screen to apply live sync.`);
    } else if (clamped > 0) {
      showSyncToast(`Audio delayed +${clamped}ms for this channel.`);
    } else {
      showSyncToast(`Video delayed +${Math.abs(clamped)}ms (${clamped}ms) for this channel.`);
    }
  };

  const handleAutoSync = () => {
    const targetCh = (multiViewMode === 2 ? multiViewSlots[focusedSlot] : channel) ?? channel;
    onSetSyncOffset?.(targetCh.id, 0);
    videoDelayFramesRef.current = [];
    if (multiViewMode === 1) {
      applyAudioProcessingToVideo(activeSlotRef.current, getActiveVideo(), 0, autoAudioLeveling);
      const hls = getSlotHls(activeSlotRef.current);
      const video = getActiveVideo();
      try {
        if (hls && typeof hls.liveSyncPosition === 'number' && Number.isFinite(hls.liveSyncPosition) && hls.liveSyncPosition > 0 && video) {
          video.currentTime = hls.liveSyncPosition;
          hls.startLoad();
        } else if (video && video.seekable && video.seekable.length > 0) {
          const edge = video.seekable.end(video.seekable.length - 1);
          if (Number.isFinite(edge) && edge > 0) {
            video.currentTime = Math.max(0, edge - 1);
          }
        }
        if (video) void video.play().catch(() => {});
      } catch {
        // Ignore seek restrictions on non-seekable live streams
      }
    }
    bumpControlsTimer(false, Math.max(overlayTimeoutMsRef.current, 15000));
    showSyncToast('Auto-synced live stream. Fine-tune in 100ms steps if still off.');
  };

  useEffect(() => {
    mutedRef.current = muted;
  }, [muted]);
  useEffect(() => {
    volumeRef.current = volume;
  }, [volume]);

  const epg = getChannelEpgSnapshot(channel, epgMap, nowTick);
  const upcoming = useMemo(
    () => getChannelUpcomingEpg(channel, epgMap, nowTick),
    [channel, epgMap, nowTick]
  );

  // Group channels contiguously by effective category (enabled Brand Groups + categories >10 channels, else "Other")
  const {
    groupedByCategory,
    categoryNames,
    orderedByCategory,
    channelById,
    categoryMap,
    brandByChannelId,
  } = useMemo(() => {
    const { categories: orderedCats, categoryMap: catMap, brandByChannelId: brandMap } =
      buildDisplayCategories(queue, brandGroups);
    const map = new Map<string, IptvChannel[]>();
    for (const cat of orderedCats) map.set(cat, []);
    for (const c of queue) {
      const cat = getDisplayCategory(c, catMap, brandMap);
      const arr = map.get(cat);
      if (arr) arr.push(c);
      else map.set(cat, [c]);
    }
    const names = Array.from(map.keys()).filter((k) => (map.get(k)?.length ?? 0) > 0);
    const ordered = names.flatMap((name) => map.get(name) ?? []);
    const byId = new Map<string, IptvChannel>(ordered.map((c) => [c.id, c]));
    return {
      groupedByCategory: map,
      categoryNames: names,
      orderedByCategory: ordered,
      channelById: byId,
      categoryMap: catMap,
      brandByChannelId: brandMap,
    };
  }, [queue, brandGroups]);

  const currentEffectiveCategory = getDisplayCategory(channel, categoryMap, brandByChannelId);
  const currentCategoryChannels = groupedByCategory.get(currentEffectiveCategory) ?? [channel];
  const inCategoryIdx = Math.max(
    0,
    currentCategoryChannels.findIndex((c) => c.id === channel.id)
  );

  // Session tape for Recent mode: strictly capped to 10 recently watched channels (no full-catalog padding)
  const [sessionTape, setSessionTape] = useState<string[]>(() => {
    const set = new Set<string>();
    set.add(channel.id);
    for (const id of recentIds) {
      if (set.size >= MAX_RECENT_DISPLAY) break;
      set.add(id);
    }
    return Array.from(set);
  });
  const prevChannelIdRef = useRef<string>(channel.id);
  const keepStepOnSwitchRef = useRef<{ step: 0 | 1 | 2 | 3 | 4; fromTape: boolean } | null>(null);

  const enabledSteps = useMemo(() => {
    const steps: Array<1 | 2 | 3 | 4> = [1, 2];
    if (step3Mode !== 'none') steps.push(3);
    if (step4Mode !== 'none') steps.push(4);
    return steps;
  }, [step3Mode, step4Mode]);

  const modeForStep = (step: number): PlayerStepMode | 'menu' => {
    if (step === 1) return 'menu';
    if (step === 2) return step2Mode;
    if (step === 3) return step3Mode;
    if (step === 4) return step4Mode;
    return 'none';
  };

  const activeMode = modeForStep(downStep);

  const recentStripChannels = useMemo(
    () =>
      sessionTape
        .map((id) => channelById.get(id))
        .filter((c): c is IptvChannel => Boolean(c))
        .slice(0, MAX_RECENT_DISPLAY),
    [sessionTape, channelById]
  );
  const activeRecentIdx = useMemo(() => {
    const idx = recentStripChannels.findIndex((c) => c.id === channel.id);
    return idx >= 0 ? idx : 0;
  }, [recentStripChannels, channel.id]);

  const frequentBaseChannels = useMemo(
    () =>
      Object.entries(watchCounts)
        .filter(([id, count]) => count > 0 && channelById.has(id))
        .sort((a, b) => b[1] - a[1])
        .map(([id]) => channelById.get(id)!)
        .filter(Boolean),
    [watchCounts, channelById]
  );

  const frequentStripChannels = useMemo(() => {
    if (frequentBaseChannels.some((c) => c.id === channel.id)) return frequentBaseChannels;
    return [channel, ...frequentBaseChannels];
  }, [frequentBaseChannels, channel]);

  const favoriteBaseChannels = useMemo(
    () => orderedByCategory.filter((c) => favorites.has(c.id)),
    [orderedByCategory, favorites]
  );

  const favoriteStripChannels = useMemo(() => {
    if (favoriteBaseChannels.some((c) => c.id === channel.id)) return favoriteBaseChannels;
    return [channel, ...favoriteBaseChannels];
  }, [favoriteBaseChannels, channel]);

  const categoryChannels = useMemo(
    () => groupedByCategory.get(stripCategory) ?? [channel],
    [groupedByCategory, stripCategory, channel]
  );

  const activeStripChannels = useMemo(() => {
    switch (activeMode) {
      case 'recent':
        return recentStripChannels.length > 0 ? recentStripChannels : [channel];
      case 'frequent':
        return frequentStripChannels.length > 0 ? frequentStripChannels : [channel];
      case 'favorite':
        return favoriteStripChannels.length > 0 ? favoriteStripChannels : [channel];
      case 'category':
        return categoryChannels.length > 0 ? categoryChannels : [channel];
      case 'all':
        return orderedByCategory.length > 0 ? orderedByCategory : [channel];
      default:
        return [];
    }
  }, [activeMode, recentStripChannels, frequentStripChannels, favoriteStripChannels, categoryChannels, orderedByCategory, channel]);

  const activeStripIdx = useMemo(() => {
    if (activeMode === 'recent') return activeRecentIdx;
    const idx = activeStripChannels.findIndex((c) => c.id === channel.id);
    return idx >= 0 ? idx : 0;
  }, [activeMode, activeRecentIdx, activeStripChannels, channel.id]);

  const isConfirmStripNav = stripNavMode === 'confirm';
  const cursorStripIdx = useMemo(() => {
    const raw = isConfirmStripNav ? browseStripIdx : activeStripIdx;
    return Math.max(0, Math.min(raw, Math.max(0, activeStripChannels.length - 1)));
  }, [isConfirmStripNav, browseStripIdx, activeStripIdx, activeStripChannels.length]);

  // Fixed-stride virtual track (max 33 rendered items) so scroll coordinates never jump on huge lists
  const STRIP_ITEM_WIDTH = 144;
  const STRIP_ITEM_GAP = 10;
  const STRIP_ITEM_STRIDE = STRIP_ITEM_WIDTH + STRIP_ITEM_GAP;
  const STRIP_WINDOW_RADIUS = 16;
  const STRIP_WINDOW_SIZE = STRIP_WINDOW_RADIUS * 2 + 1;
  const windowStart = useMemo(() => {
    const total = activeStripChannels.length;
    if (total <= STRIP_WINDOW_SIZE) return 0;
    return Math.max(0, Math.min(cursorStripIdx - STRIP_WINDOW_RADIUS, total - STRIP_WINDOW_SIZE));
  }, [activeStripChannels.length, cursorStripIdx, STRIP_WINDOW_SIZE]);
  const windowEnd = Math.min(activeStripChannels.length, windowStart + STRIP_WINDOW_SIZE);
  const windowedStripChannels = useMemo(
    () => activeStripChannels.slice(windowStart, windowEnd),
    [activeStripChannels, windowStart, windowEnd]
  );
  const stripLeftSpacerPx = windowStart * STRIP_ITEM_STRIDE;
  const stripRightSpacerPx = Math.max(0, activeStripChannels.length - windowEnd) * STRIP_ITEM_STRIDE;

  useEffect(() => {
    const prev = prevVisibleStepRef.current;
    if (downStep > 0) {
      if (prev > 0 && downStep !== prev) {
        setStepDirection(downStep > prev ? 'forward' : 'backward');
      } else if (prev === 0) {
        setStepDirection('forward');
      }
      setLastVisibleStep(downStep as 1 | 2 | 3 | 4);
      setOverlayMounted(true);
      prevVisibleStepRef.current = downStep;
      return;
    }
    prevVisibleStepRef.current = 0;
    const closeTimer = window.setTimeout(() => setOverlayMounted(false), 290);
    return () => window.clearTimeout(closeTimer);
  }, [downStep]);

  if (downStep >= 2 && activeMode !== 'none') {
    lastStripSnapRef.current = {
      mode: activeMode,
      channels: activeStripChannels,
      activeStripIdx,
      cursorStripIdx,
      windowStart,
      windowed: windowedStripChannels,
      leftPx: stripLeftSpacerPx,
      rightPx: stripRightSpacerPx,
      category: stripCategory,
    };
  }

  const activeAllIdx = useMemo(() => {
    const idx = orderedByCategory.findIndex((c) => c.id === channel.id);
    return idx >= 0 ? idx : 0;
  }, [orderedByCategory, channel.id]);

  const showZapToast = () => {
    setZapToastVisible(true);
    if (toastTimerRef.current !== null) window.clearTimeout(toastTimerRef.current);
    toastTimerRef.current = window.setTimeout(() => setZapToastVisible(false), 2200);
  };

  useEffect(() => {
    const prevId = prevChannelIdRef.current;
    prevChannelIdRef.current = channel.id;

    const switchInfo = keepStepOnSwitchRef.current;
    keepStepOnSwitchRef.current = null;

    if (prevId !== channel.id && !switchInfo?.fromTape) {
      setSessionTape((prev) => {
        const next = prev.slice();
        const prevPos = next.indexOf(prevId);
        const insertAt = prevPos >= 0 ? prevPos + 1 : 0;
        const existing = next.indexOf(channel.id);
        let targetIdx: number;
        if (existing >= 0) {
          next.splice(existing, 1);
          const adjusted = existing < insertAt ? insertAt - 1 : insertAt;
          targetIdx = Math.max(0, Math.min(adjusted, next.length));
          next.splice(targetIdx, 0, channel.id);
        } else {
          targetIdx = Math.max(0, Math.min(insertAt, next.length));
          next.splice(targetIdx, 0, channel.id);
        }
        // Keep Recent strictly capped to 10 channels while preserving the active channel
        while (next.length > MAX_RECENT_DISPLAY) {
          const removeIdx = targetIdx >= next.length - 1 ? 0 : next.length - 1;
          next.splice(removeIdx, 1);
          if (removeIdx < targetIdx) targetIdx--;
        }
        return next;
      });
    } else if (prevId === channel.id) {
      setSessionTape((prev) => {
        const merged = new Set<string>(prev.length ? prev : [channel.id]);
        for (const id of recentIds) {
          if (merged.size >= MAX_RECENT_DISPLAY) break;
          merged.add(id);
        }
        return Array.from(merged).slice(0, MAX_RECENT_DISPLAY);
      });
    }

    if (switchInfo) {
      setDownStep(switchInfo.step);
      if (modeForStep(switchInfo.step) !== 'category') {
        setStripCategory(getDisplayCategory(channel, categoryMap, brandByChannelId));
      }
      if (switchInfo.step === 0) showZapToast();
    } else {
      setStripCategory(getDisplayCategory(channel, categoryMap, brandByChannelId));
      setDownStep(0);
    }
  }, [channel.id, channel.category, categoryMap, brandByChannelId]);

  const prevScrollMetaRef = useRef<{ key: string; idx: number }>({ key: '', idx: -1 });
  useEffect(() => {
    if (stripScrollRafRef.current !== null) {
      window.cancelAnimationFrame(stripScrollRafRef.current);
      stripScrollRafRef.current = null;
    }
    if (downStep < 2) {
      prevScrollMetaRef.current = { key: '', idx: -1 };
      return;
    }
    const el = stripScrollRef.current;
    if (!el || activeStripChannels.length === 0) return;

    const stripKey = `${downStep}:${activeMode}:${stripCategory}`;
    const prev = prevScrollMetaRef.current;
    const isSameStrip = prev.key === stripKey;
    const jumpDist = prev.idx < 0 ? Number.POSITIVE_INFINITY : Math.abs(cursorStripIdx - prev.idx);
    prevScrollMetaRef.current = { key: stripKey, idx: cursorStripIdx };

    // Keep highlighted card near the left-center slot (3rd card from left)
    const rawTargetLeft = Math.max(0, cursorStripIdx - 2) * STRIP_ITEM_STRIDE;
    const maxScrollLeft = Math.max(0, el.scrollWidth - el.clientWidth);
    const targetLeft = Math.min(rawTargetLeft, maxScrollLeft);

    if (!isSameStrip || jumpDist > 6) {
      el.scrollLeft = targetLeft;
      return;
    }

    const startLeft = el.scrollLeft;
    const delta = targetLeft - startLeft;
    if (Math.abs(delta) < 1) {
      el.scrollLeft = targetLeft;
      return;
    }

    const durationMs = 180;
    const startTime = performance.now();
    const tick = (now: number) => {
      const t = Math.min(1, (now - startTime) / durationMs);
      const eased = 1 - Math.pow(1 - t, 3);
      el.scrollLeft = startLeft + delta * eased;
      if (t < 1) {
        stripScrollRafRef.current = window.requestAnimationFrame(tick);
      } else {
        stripScrollRafRef.current = null;
      }
    };
    stripScrollRafRef.current = window.requestAnimationFrame(tick);
    return () => {
      if (stripScrollRafRef.current !== null) {
        window.cancelAnimationFrame(stripScrollRafRef.current);
        stripScrollRafRef.current = null;
      }
    };
  }, [downStep, cursorStripIdx, activeMode, stripCategory, activeStripChannels.length, STRIP_ITEM_STRIDE]);

  const bumpControlsTimer = (forceShow = true, customMs?: number) => {
    if (forceShow) setDownStep((prev) => (prev === 0 ? 1 : prev));
    if (hideTimerRef.current !== null) window.clearTimeout(hideTimerRef.current);
    const ms = customMs ?? overlayTimeoutMsRef.current;
    hideTimerRef.current = window.setTimeout(() => {
      setDownStep(0);
    }, ms);
  };

  const teardownSlot = (slot: 0 | 1) => {
    const hls = getSlotHls(slot);
    if (hls) {
      clearManagedHlsListeners(hls);
      try {
        hls.destroy();
      } catch {
        // Ignore cleanup errors
      }
      setSlotHls(slot, null);
    }
    const video = getSlotVideo(slot);
    if (video) {
      try {
        video.pause();
        video.removeAttribute('src');
        video.load();
      } catch {
        // Ignore cleanup errors
      }
    }
    loadedChannelIdsRef.current[slot] = '';
  };

  const clearActiveTimeout = () => {
    if (activeTimeoutRef.current !== null) {
      window.clearTimeout(activeTimeoutRef.current);
      activeTimeoutRef.current = null;
    }
  };

  const clearPreloadTimer = () => {
    if (preloadTimeoutRef.current !== null) {
      window.clearTimeout(preloadTimeoutRef.current);
      preloadTimeoutRef.current = null;
    }
  };

  const cancelPendingSwitch = () => {
    preloadTokenRef.current++;
    clearPreloadTimer();
    pendingCascadeFailRef.current = null;
    const standby: 0 | 1 = activeSlotRef.current === 0 ? 1 : 0;
    teardownSlot(standby);
    setPendingSwitch(null);
  };

  const attachSourceToSlot = (
    slot: 0 | 1,
    target: IptvChannel,
    options: {
      mutedMode: boolean;
      serverIdx?: number;
      onReady?: () => void;
      onError?: (message: string) => void;
    }
  ) => {
    teardownSlot(slot);
    const video = getSlotVideo(slot);
    if (!video) return;

    const servers = getChannelServers(target);
    const safeSrvIdx = Math.max(0, Math.min(options.serverIdx ?? 0, Math.max(0, servers.length - 1)));
    const srv = servers[safeSrvIdx];
    const src = srv?.streamUrl?.trim() || target.streamUrl;

    loadedChannelIdsRef.current[slot] = target.id;
    loadedServerIdxRef.current[slot] = safeSrvIdx;
    video.muted = options.mutedMode;
    video.volume = volumeRef.current;

    const isMixedContent =
      typeof window !== 'undefined' &&
      window.location.protocol === 'https:' &&
      src.toLowerCase().startsWith('http://');
    const looksLikeHls = /\.m3u8(\?|$)/i.test(src) || src.includes('/hls/') || src.includes('index.m3u8');

    const baseMaxSec = Math.max(8, Math.min(40, Math.round(bufferMaxSec)));
    const effMaxSec =
      boostedBufferRef.current && autoBufferBoost
        ? Math.min(40, Math.max(baseMaxSec + 10, 28))
        : baseMaxSec;
    const effBackSec = Math.min(18, Math.max(6, Math.round(effMaxSec / 2)));

    const startNative = () => {
      video.src = src;
      video.play().catch(() => {
        if (!options.mutedMode) setBuffering(false);
      });
    };

    if (Hls.isSupported() && (looksLikeHls || !/\.(mp4|mkv|webm|ts)(\?|$)/i.test(src))) {
      const hls = new Hls({
        enableWorker: true,
        lowLatencyMode: false,
        backBufferLength: effBackSec,
        maxBufferLength: effMaxSec,
        maxMaxBufferLength: Math.min(45, effMaxSec + 6),
      });
      setSlotHls(slot, hls);
      hls.loadSource(src);
      hls.attachMedia(video);

      bindManagedHlsListeners(
        hls,
        () => {
          applyHlsResolutionCap(hls, effectiveResCapRef.current);
          if (!options.mutedMode) setBuffering(false);
          video.play().catch(() => {});
        },
        (_event, data) => {
          if (!data.fatal) return;
          if (data.type === Hls.ErrorTypes.NETWORK_ERROR) {
            teardownSlot(slot);
            const msg = isMixedContent
              ? 'This stream uses plain HTTP while the preview is HTTPS. Open it directly in the Android TV app or VLC.'
              : 'Your browser blocked this stream (CORS, geo-restriction, or BDIX network). It plays directly on the Android TV APK.';
            options.onError?.(msg);
          } else if (data.type === Hls.ErrorTypes.MEDIA_ERROR) {
            hls.recoverMediaError();
          } else {
            teardownSlot(slot);
            options.onError?.('Stream format could not be decoded in this browser. Try opening it in the Android TV app.');
          }
        }
      );
    } else if (video.canPlayType('application/vnd.apple.mpegurl') || !looksLikeHls) {
      startNative();
    } else {
      options.onError?.('This browser cannot play this stream type directly. Open it on Android TV or an external player.');
    }
  };

  useEffect(() => {
    return () => {
      if (hideTimerRef.current !== null) window.clearTimeout(hideTimerRef.current);
      if (toastTimerRef.current !== null) window.clearTimeout(toastTimerRef.current);
      if (syncStatusTimerRef.current !== null) window.clearTimeout(syncStatusTimerRef.current);
      clearActiveTimeout();
      clearPreloadTimer();
      videoDelayFramesRef.current = [];
      if (pendingAdoptToDualRef.current?.hls) {
        clearManagedHlsListeners(pendingAdoptToDualRef.current.hls);
        try {
          pendingAdoptToDualRef.current.hls.destroy();
        } catch {
          // Ignore cleanup errors
        }
        pendingAdoptToDualRef.current = null;
      }
      if (pendingAdoptToSingleRef.current?.hls) {
        clearManagedHlsListeners(pendingAdoptToSingleRef.current.hls);
        try {
          pendingAdoptToSingleRef.current.hls.destroy();
        } catch {
          // Ignore cleanup errors
        }
        pendingAdoptToSingleRef.current = null;
      }
      teardownSlot(0);
      teardownSlot(1);
      if (audioCtxRef.current) {
        void audioCtxRef.current.close().catch(() => {});
        audioCtxRef.current = null;
      }
      audioGraphMapRef.current.clear();
    };
  }, []);

  const listLabelFor = (
    mode: 'recent' | 'frequent' | 'favorite' | 'category' | 'all',
    catName: string
  ): string => {
    switch (mode) {
      case 'recent':
        return 'Recent';
      case 'frequent':
        return 'Frequent';
      case 'favorite':
        return 'Favorites';
      case 'category':
        return catName || 'Category';
      default:
        return 'All Channels';
    }
  };

  const resolveErrorContext = () => {
    if (
      downStep >= 2 &&
      (activeMode === 'recent' ||
        activeMode === 'frequent' ||
        activeMode === 'favorite' ||
        activeMode === 'category' ||
        activeMode === 'all')
    ) {
      return { mode: activeMode, category: stripCategory, step: downStep };
    }
    return lastSourceRef.current;
  };

  const getNextInMode = (
    from: IptvChannel,
    dir: -1 | 1,
    mode: 'recent' | 'frequent' | 'favorite' | 'category' | 'all',
    catName: string
  ): { channel: IptvChannel; nextCategory: string; fromTape: boolean } | undefined => {
    if (mode === 'recent') {
      if (recentStripChannels.length <= 1) return undefined;
      const idx = recentStripChannels.findIndex((c) => c.id === from.id);
      const base = idx >= 0 ? idx : activeRecentIdx;
      const next = recentStripChannels[(base + dir + recentStripChannels.length) % recentStripChannels.length];
      return next ? { channel: next, nextCategory: catName, fromTape: true } : undefined;
    }
    if (mode === 'frequent') {
      if (frequentStripChannels.length <= 1) return undefined;
      const idx = frequentStripChannels.findIndex((c) => c.id === from.id);
      const base = idx >= 0 ? idx : 0;
      const next = frequentStripChannels[(base + dir + frequentStripChannels.length) % frequentStripChannels.length];
      return next ? { channel: next, nextCategory: catName, fromTape: false } : undefined;
    }
    if (mode === 'favorite') {
      if (favoriteStripChannels.length <= 1) return undefined;
      const idx = favoriteStripChannels.findIndex((c) => c.id === from.id);
      const base = idx >= 0 ? idx : 0;
      const next = favoriteStripChannels[(base + dir + favoriteStripChannels.length) % favoriteStripChannels.length];
      return next ? { channel: next, nextCategory: catName, fromTape: false } : undefined;
    }
    if (mode === 'category') {
      const catList = groupedByCategory.get(catName) ?? [];
      if (catList.length > 0) {
        const idx = catList.findIndex((c) => c.id === from.id);
        const base = idx >= 0 ? idx : 0;
        const targetIdx = base + dir;
        if (targetIdx >= 0 && targetIdx < catList.length) {
          return { channel: catList[targetIdx], nextCategory: catName, fromTape: false };
        }
        if (categoryNames.length > 1) {
          const catPos = Math.max(0, categoryNames.indexOf(catName));
          const nextCatPos = (catPos + (dir < 0 ? -1 : 1) + categoryNames.length) % categoryNames.length;
          const nextCat = categoryNames[nextCatPos];
          const nextList = groupedByCategory.get(nextCat) ?? [];
          const nextCh = dir < 0 ? nextList[nextList.length - 1] : nextList[0];
          if (nextCh) return { channel: nextCh, nextCategory: nextCat, fromTape: false };
        }
      }
      return undefined;
    }
    if (orderedByCategory.length <= 1) return undefined;
    const idx = orderedByCategory.findIndex((c) => c.id === from.id);
    const base = idx >= 0 ? idx : activeAllIdx;
    const next = orderedByCategory[(base + dir + orderedByCategory.length) % orderedByCategory.length];
    return next
      ? {
          channel: next,
          nextCategory: getDisplayCategory(next, categoryMap, brandByChannelId),
          fromTape: false,
        }
      : undefined;
  };

  const errorContext = resolveErrorContext();
  const errorSkipInfo = getNextInMode(channel, lastDirRef.current, errorContext.mode, errorContext.category);
  const autoSkipTarget = errorSkipInfo?.channel;
  const autoSkipModeLabel = listLabelFor(errorContext.mode, errorContext.category);

  const prevChannel =
    orderedByCategory.length > 0
      ? orderedByCategory[(activeAllIdx - 1 + orderedByCategory.length) % orderedByCategory.length]
      : undefined;
  const nextChannel =
    orderedByCategory.length > 0
      ? orderedByCategory[(activeAllIdx + 1) % orderedByCategory.length]
      : undefined;

  const inferDirection = (target: IptvChannel): -1 | 1 => {
    if (downStep >= 2 && activeStripChannels.length > 1) {
      const targetIdx = activeStripChannels.findIndex((c) => c.id === target.id);
      if (targetIdx >= 0 && targetIdx !== activeStripIdx) return targetIdx < activeStripIdx ? -1 : 1;
    }
    const targetAllIdx = orderedByCategory.findIndex((c) => c.id === target.id);
    if (targetAllIdx >= 0 && targetAllIdx !== activeAllIdx) return targetAllIdx < activeAllIdx ? -1 : 1;
    return 1;
  };

  const startSeamlessSwitch = (
    target: IptvChannel,
    step: 0 | 1 | 2 | 3 | 4,
    fromTape: boolean,
    dir: -1 | 1,
    sourceMode?: 'recent' | 'frequent' | 'favorite' | 'category' | 'all',
    sourceCategory?: string,
    serverIdx = 0,
    channelHopsRemaining = Math.min(12, Math.max(1, orderedByCategory.length - 1)),
    visitedIds: string[] = []
  ) => {
    const servers = getChannelServers(target);
    const safeServerIdx = Math.max(0, Math.min(serverIdx, Math.max(0, servers.length - 1)));
    const isSameServerSwap = target.id === channel.id && safeServerIdx !== activeServerIdxRef.current;

    if (target.id === channel.id && !isSameServerSwap && !pendingSwitch) return;
    const resolvedMode: 'recent' | 'frequent' | 'favorite' | 'category' | 'all' =
      sourceMode ??
      (step >= 2 &&
      (activeMode === 'recent' ||
        activeMode === 'frequent' ||
        activeMode === 'favorite' ||
        activeMode === 'category' ||
        activeMode === 'all')
        ? activeMode
        : 'all');
    const resolvedCategory = sourceCategory ?? stripCategory;

    lastDirRef.current = dir;
    lastSourceRef.current = { mode: resolvedMode, category: resolvedCategory, step };
    setErrorSkipCountdown(null);
    setAutoSkipCancelled(false);
    rememberZapAnchor(target.id);

    // If current channel is healthy and actively playing, keep Channel A on screen
    // and preload Target (S1..S5) in the muted standby video slot first.
    const canPreload =
      !errorMsg &&
      (playing || hasPlayedOnceRef.current) &&
      (target.id !== channel.id || isSameServerSwap) &&
      loadedChannelIdsRef.current[activeSlotRef.current] === channel.id;

    if (!canPreload) {
      cancelPendingSwitch();
      if (resolvedMode === 'category') setStripCategory(resolvedCategory);
      keepStepOnSwitchRef.current = { step, fromTape };
      if (step > 0) bumpControlsTimer(false);
      onSelectChannel(target);
      return;
    }

    const token = ++preloadTokenRef.current;
    clearPreloadTimer();
    const standby: 0 | 1 = activeSlotRef.current === 0 ? 1 : 0;

    if (step > 0) bumpControlsTimer(false);
    setPendingSwitch({
      channel: target,
      dir,
      step,
      fromTape,
      mode: resolvedMode,
      category: resolvedCategory,
      error: null,
      countdown: null,
    });

    const cascadeOnFailure = (msg: string) => {
      if (preloadTokenRef.current !== token) return;
      clearPreloadTimer();
      pendingCascadeFailRef.current = null;
      teardownSlot(standby);
      if (safeServerIdx + 1 < servers.length) {
        const nextSrv = safeServerIdx + 1;
        if (target.id === channel.id) {
          showSyncToast(`Trying Server ${nextSrv + 1}/${servers.length}…`);
        }
        startSeamlessSwitch(
          target,
          step,
          fromTape,
          dir,
          resolvedMode,
          resolvedCategory,
          nextSrv,
          channelHopsRemaining,
          visitedIds
        );
        return;
      }
      const nextVisited = visitedIds.includes(target.id) ? visitedIds : [...visitedIds, target.id];
      if (channelHopsRemaining > 0 && target.id !== channel.id) {
        let probeCh = target;
        let probeCat = resolvedCategory;
        let chosenInfo: { channel: IptvChannel; nextCategory: string; fromTape: boolean } | undefined;
        const maxWalk = Math.max(1, orderedByCategory.length);
        for (let w = 0; w < maxWalk; w++) {
          const info = getNextInMode(probeCh, dir, resolvedMode, probeCat);
          if (!info || info.channel.id === probeCh.id) break;
          if (info.channel.id !== channel.id && !nextVisited.includes(info.channel.id)) {
            chosenInfo = info;
            break;
          }
          probeCh = info.channel;
          probeCat = info.nextCategory;
        }
        if (chosenInfo) {
          if (resolvedMode === 'category') setStripCategory(chosenInfo.nextCategory);
          rememberZapAnchor(chosenInfo.channel.id);
          showSyncToast(`${target.name} unavailable — trying ${chosenInfo.channel.name}`);
          startSeamlessSwitch(
            chosenInfo.channel,
            step,
            chosenInfo.fromTape,
            dir,
            resolvedMode,
            chosenInfo.nextCategory,
            0,
            channelHopsRemaining - 1,
            nextVisited
          );
          return;
        }
      }
      rememberZapAnchor(target.id);
      setZapToastVisible(false);
      setPendingSwitch(null);
      showSyncToast(
        msg.includes('Timed out')
          ? `${target.name} unavailable — staying on ${channel.name}`
          : `${target.name} offline — staying on ${channel.name}`
      );
    };
    pendingCascadeFailRef.current = cascadeOnFailure;

    // Per-server wait timeout configured in Settings
    preloadTimeoutRef.current = window.setTimeout(() => {
      cascadeOnFailure(`Timed out loading Server ${safeServerIdx + 1}`);
    }, serverTimeoutMsRef.current);

    attachSourceToSlot(standby, target, {
      mutedMode: true,
      serverIdx: safeServerIdx,
      onError: (msg) => {
        cascadeOnFailure(msg);
      },
    });
  };

  const commitStandbySlot = (slot: 0 | 1) => {
    if (slot === activeSlotRef.current) return;
    if (!pendingSwitch || pendingSwitch.channel.id !== loadedChannelIdsRef.current[slot]) return;
    if (pendingSwitch.error) return;

    clearPreloadTimer();
    clearActiveTimeout();
    pendingCascadeFailRef.current = null;
    const oldSlot = activeSlotRef.current;
    const target = pendingSwitch.channel;
    const keepStep = pendingSwitch.step;
    const fromTape = pendingSwitch.fromTape;
    const nextMode = pendingSwitch.mode;
    const nextCat = pendingSwitch.category;
    const swappedServerIdx = loadedServerIdxRef.current[slot] ?? 0;
    const switchedChannel = target.id !== channel.id;
    const newVideo = getSlotVideo(slot);

    activeSlotRef.current = slot;
    setActiveSlot(slot);
    activeServerIdxRef.current = swappedServerIdx;
    setActiveServerIdx(swappedServerIdx);

    if (switchedChannel) {
      stallTimestampsRef.current = [];
      boostedBufferRef.current = false;
      setAutoPromoted1080(false);
      failedSweepIdsRef.current.clear();
      lastZapAnchorRef.current = null;
    }

    if (newVideo) {
      newVideo.muted = mutedRef.current;
      newVideo.volume = volumeRef.current;
      applyAudioProcessingToVideo(slot, newVideo, (syncOffsets[target.id] ?? 0) > 0 ? (syncOffsets[target.id] ?? 0) : 0, autoAudioLeveling);
      newVideo.play().catch(() => {});
    }

    teardownSlot(oldSlot);
    hasPlayedOnceRef.current = true;
    setPlaying(true);
    setBuffering(false);
    setErrorMsg(null);
    setErrorSkipCountdown(null);
    setAutoSkipCancelled(false);
    setPendingSwitch(null);

    if (!switchedChannel) {
      showSyncToast(`Playing Server ${swappedServerIdx + 1}`);
      return;
    }

    if (nextMode === 'category') setStripCategory(nextCat);
    lastSourceRef.current = { mode: nextMode, category: nextCat, step: keepStep };
    skipEffectForChannelIdRef.current = target.id;
    keepStepOnSwitchRef.current = { step: keepStep, fromTape };
    if (keepStep > 0) bumpControlsTimer(false);
    onSelectChannel(target);
  };

  const switchChannelKeepStep = (
    target: IptvChannel,
    step: 0 | 1 | 2 | 3 | 4,
    fromTape = false,
    dir?: -1 | 1,
    sourceMode?: 'recent' | 'frequent' | 'favorite' | 'category' | 'all',
    sourceCategory?: string
  ) => {
    if (multiViewMode > 1) {
      const slotIdx = Math.max(0, Math.min(focusedSlot, multiViewMode - 1));
      setMultiViewSlots((prev) => {
        const next = prev.length >= 2 ? prev.slice(0, 2) : buildAutoFilledSlots(channel, 2);
        next[slotIdx] = target;
        onSaveMultiViewSlots?.(next.map((c) => c.id));
        return next;
      });
      if (sourceMode === 'category' && sourceCategory) setStripCategory(sourceCategory);
      if (step > 0) bumpControlsTimer(false);
      return;
    }
    failedSweepIdsRef.current.clear();
    startSeamlessSwitch(target, step, fromTape, dir ?? inferDirection(target), sourceMode, sourceCategory);
  };

  const zapAll = (delta: number, step: 0 | 1 | 2 | 3 | 4) => {
    if (orderedByCategory.length === 0) return;
    const dir: -1 | 1 = delta < 0 ? -1 : 1;
    const anchorId = resolveZapAnchorId();
    const baseIdx = orderedByCategory.findIndex((c) => c.id === anchorId);
    const cur = baseIdx >= 0 ? baseIdx : activeAllIdx;
    const nextIdx = (cur + delta + orderedByCategory.length) % orderedByCategory.length;
    const target = orderedByCategory[nextIdx];
    if (target) {
      rememberZapAnchor(target.id);
      switchChannelKeepStep(
        target,
        step,
        false,
        dir,
        'all',
        getDisplayCategory(target, categoryMap, brandByChannelId)
      );
    }
  };

  const stepInActiveStrip = (delta: number) => {
    const dir: -1 | 1 = delta < 0 ? -1 : 1;
    if (isConfirmStripNav) {
      if (activeMode === 'recent') {
        if (recentStripChannels.length === 0) return;
        const nextIdx = browseStripIdx + delta;
        if (nextIdx < 0 || nextIdx >= recentStripChannels.length) return;
        setBrowseStripIdx(nextIdx);
      } else if (activeMode === 'category') {
        if (categoryChannels.length === 0) return;
        const base = Math.max(0, Math.min(browseStripIdx, categoryChannels.length - 1));
        if (delta < 0) {
          if (base <= 0) {
            if (categoryNames.length > 1) {
              const catPos = Math.max(0, categoryNames.indexOf(stripCategory));
              const prevCat = categoryNames[(catPos - 1 + categoryNames.length) % categoryNames.length];
              const prevList = groupedByCategory.get(prevCat) ?? [];
              if (prevList.length > 0) {
                setStripCategory(prevCat);
                setBrowseStripIdx(prevList.length - 1);
              }
            }
            return;
          }
          setBrowseStripIdx(base - 1);
        } else if (base + 1 < categoryChannels.length) {
          setBrowseStripIdx(base + 1);
        } else if (categoryNames.length > 1) {
          const catPos = Math.max(0, categoryNames.indexOf(stripCategory));
          const nextCat = categoryNames[(catPos + 1) % categoryNames.length];
          const nextList = groupedByCategory.get(nextCat) ?? [];
          if (nextList.length > 0) {
            setStripCategory(nextCat);
            setBrowseStripIdx(0);
          }
        }
      } else if (activeMode === 'frequent' || activeMode === 'favorite' || activeMode === 'all') {
        if (activeStripChannels.length <= 1) return;
        setBrowseStripIdx((browseStripIdx + delta + activeStripChannels.length) % activeStripChannels.length);
      }
      return;
    }
    const anchorId = resolveZapAnchorId();
    const anchor = channelById.get(anchorId) ?? pendingSwitch?.channel ?? channel;
    if (activeMode === 'recent') {
      const anchorIdx = recentStripChannels.findIndex((c) => c.id === anchor.id);
      const base = anchorIdx >= 0 ? anchorIdx : activeRecentIdx;
      const targetIdx = base + delta;
      if (targetIdx < 0 || targetIdx >= recentStripChannels.length) return;
      const target = recentStripChannels[targetIdx];
      if (target) switchChannelKeepStep(target, downStep, true, dir, 'recent', stripCategory);
    } else if (activeMode === 'category') {
      if (categoryChannels.length === 0) return;
      const anchorIdx = categoryChannels.findIndex((c) => c.id === anchor.id);
      const base = anchorIdx >= 0 ? anchorIdx : activeStripIdx;
      if (delta < 0) {
        if (base <= 0) {
          if (categoryNames.length > 1) {
            const catPos = Math.max(0, categoryNames.indexOf(stripCategory));
            const prevCat = categoryNames[(catPos - 1 + categoryNames.length) % categoryNames.length];
            const prevList = groupedByCategory.get(prevCat) ?? [];
            const prevTarget = prevList[prevList.length - 1];
            if (prevTarget) {
              setStripCategory(prevCat);
              switchChannelKeepStep(prevTarget, downStep, false, -1, 'category', prevCat);
            }
          }
          return;
        }
        const target = categoryChannels[base - 1];
        if (target) switchChannelKeepStep(target, downStep, false, -1, 'category', stripCategory);
      } else {
        const targetIdx = base + 1;
        if (targetIdx < categoryChannels.length) {
          const target = categoryChannels[targetIdx];
          if (target) switchChannelKeepStep(target, downStep, false, 1, 'category', stripCategory);
        } else if (categoryNames.length > 1) {
          const catPos = Math.max(0, categoryNames.indexOf(stripCategory));
          const nextCat = categoryNames[(catPos + 1) % categoryNames.length];
          const nextTarget = groupedByCategory.get(nextCat)?.[0];
          if (nextTarget) {
            setStripCategory(nextCat);
            switchChannelKeepStep(nextTarget, downStep, false, 1, 'category', nextCat);
          }
        }
      }
    } else if (activeMode === 'frequent' || activeMode === 'favorite' || activeMode === 'all') {
      if (activeStripChannels.length <= 1) return;
      const anchorIdx = activeStripChannels.findIndex((c) => c.id === anchor.id);
      const base = anchorIdx >= 0 ? anchorIdx : activeStripIdx;
      const nextIdx = (base + delta + activeStripChannels.length) % activeStripChannels.length;
      const target = activeStripChannels[nextIdx];
      if (target) switchChannelKeepStep(target, downStep, false, dir, activeMode, stripCategory);
    }
  };

  // Load directly onto active slot on initial mount, retry, or non-preloaded channel change; adopts Dual-Screen Hls cleanly
  useEffect(() => {
    if (multiViewMode > 1) {
      cancelPendingSwitch();
      teardownSlot(0);
      teardownSlot(1);
      setBuffering(false);
      setErrorMsg(null);
      return;
    }
    if (skipEffectForChannelIdRef.current === channel.id && reloadNonce === 0) {
      skipEffectForChannelIdRef.current = null;
      return;
    }
    skipEffectForChannelIdRef.current = null;

    const adopted = pendingAdoptToSingleRef.current;
    if (adopted && adopted.channelId !== channel.id && reloadNonce === 0) {
      // Wait for batched parent onSelectChannel prop update to arrive before touching playback
      return;
    }
    if (adopted && adopted.channelId === channel.id && adopted.streamUrl === channel.streamUrl && reloadNonce === 0) {
      pendingAdoptToSingleRef.current = null;
      cancelPendingSwitch();
      const slot = activeSlotRef.current;
      const video = getSlotVideo(slot);
      if (video) {
        teardownSlot(slot);
        loadedChannelIdsRef.current[slot] = channel.id;
        video.muted = mutedRef.current;
        video.volume = volumeRef.current;
        setSlotHls(slot, adopted.hls);
        const isMixedContent =
          typeof window !== 'undefined' &&
          window.location.protocol === 'https:' &&
          channel.streamUrl.toLowerCase().startsWith('http://');
        bindManagedHlsListeners(
          adopted.hls,
          () => {
            if (activeSlotRef.current !== slot || loadedChannelIdsRef.current[slot] !== channel.id) return;
            setBuffering(false);
            video.play().catch(() => {});
          },
          (_event, data) => {
            if (!data.fatal) return;
            if (data.type === Hls.ErrorTypes.NETWORK_ERROR) {
              teardownSlot(slot);
              const msg = isMixedContent
                ? 'This stream uses plain HTTP while the preview is HTTPS. Open it directly in the Android TV app or VLC.'
                : 'Your browser blocked this stream (CORS, geo-restriction, or BDIX network). It plays directly on the Android TV APK.';
              if (activeFailHandlerRef.current) activeFailHandlerRef.current(msg);
              else {
                setBuffering(false);
                setErrorMsg(msg);
              }
            } else if (data.type === Hls.ErrorTypes.MEDIA_ERROR) {
              adopted.hls.recoverMediaError();
            } else {
              teardownSlot(slot);
              const msg = 'Stream format could not be decoded in this browser. Try opening it in the Android TV app.';
              if (activeFailHandlerRef.current) activeFailHandlerRef.current(msg);
              else {
                setBuffering(false);
                setErrorMsg(msg);
              }
            }
          }
        );
        adopted.hls.attachMedia(video);
        applyHlsResolutionCap(adopted.hls, effectiveResCapRef.current);
        hasPlayedOnceRef.current = true;
        setPlaying(true);
        setBuffering(false);
        setErrorMsg(null);
        setErrorSkipCountdown(null);
        setAutoSkipCancelled(false);
        video.play().catch(() => {});
        return;
      }
      clearManagedHlsListeners(adopted.hls);
      try {
        adopted.hls.destroy();
      } catch {
        // Ignore cleanup errors
      }
    } else if (adopted) {
      pendingAdoptToSingleRef.current = null;
      clearManagedHlsListeners(adopted.hls);
      try {
        adopted.hls.destroy();
      } catch {
        // Ignore cleanup errors
      }
    }

    cancelPendingSwitch();
    clearActiveTimeout();
    setErrorMsg(null);
    setErrorSkipCountdown(null);
    setAutoSkipCancelled(false);
    setBuffering(true);
    setPlaying(false);
    hasPlayedOnceRef.current = false;
    stallTimestampsRef.current = [];
    boostedBufferRef.current = false;
    setAutoPromoted1080(false);
    if (preserveSweepOnNextMountRef.current) {
      preserveSweepOnNextMountRef.current = false;
    } else {
      failedSweepIdsRef.current.clear();
    }
    activeServerIdxRef.current = 0;
    setActiveServerIdx(0);

    const slot = activeSlotRef.current;
    const servers = getChannelServers(channel);

    const advanceAfterActiveExhausted = (msg: string) => {
      if (activeSlotRef.current !== slot || loadedChannelIdsRef.current[slot] !== channel.id) return;
      clearActiveTimeout();
      failedSweepIdsRef.current.add(channel.id);
      onRecordChannelFailure?.(channel.id);
      const maxSweep = Math.min(12, Math.max(0, orderedByCategory.length - 1));
      const ctx = resolveErrorContext();
      let chosenNext: { channel: IptvChannel; nextCategory: string; fromTape: boolean } | undefined;
      if (maxSweep > 0 && failedSweepIdsRef.current.size <= maxSweep) {
        let probeCh = channel;
        let probeCat = ctx.category;
        const maxWalk = Math.max(1, orderedByCategory.length);
        for (let w = 0; w < maxWalk; w++) {
          const info = getNextInMode(probeCh, lastDirRef.current, ctx.mode, probeCat);
          if (!info || info.channel.id === probeCh.id) break;
          if (!failedSweepIdsRef.current.has(info.channel.id)) {
            chosenNext = info;
            break;
          }
          probeCh = info.channel;
          probeCat = info.nextCategory;
        }
      }
      if (chosenNext) {
        rememberZapAnchor(chosenNext.channel.id);
        preserveSweepOnNextMountRef.current = true;
        setErrorMsg(null);
        setErrorSkipCountdown(null);
        setAutoSkipCancelled(false);
        showSyncToast(`${channel.name} unavailable — trying ${chosenNext.channel.name}`);
        if (ctx.mode === 'category') setStripCategory(chosenNext.nextCategory);
        lastSourceRef.current = { mode: ctx.mode, category: chosenNext.nextCategory, step: ctx.step };
        keepStepOnSwitchRef.current = { step: ctx.step, fromTape: chosenNext.fromTape };
        onSelectChannel(chosenNext.channel);
        return;
      }
      setBuffering(false);
      setErrorMsg(`No working streams available right now. ${msg}`);
    };

    const loadActiveServer = (srvIdx: number) => {
      clearActiveTimeout();
      activeServerIdxRef.current = srvIdx;
      setActiveServerIdx(srvIdx);
      setBuffering(true);

      const handleActiveFail = (msg: string) => {
        if (activeSlotRef.current !== slot || loadedChannelIdsRef.current[slot] !== channel.id) return;
        clearActiveTimeout();
        if (srvIdx + 1 < servers.length) {
          showSyncToast(`${channel.name}: Server ${srvIdx + 2}/${servers.length}…`);
          loadActiveServer(srvIdx + 1);
          return;
        }
        advanceAfterActiveExhausted(msg);
      };

      activeFailHandlerRef.current = handleActiveFail;

      activeTimeoutRef.current = window.setTimeout(() => {
        if (activeSlotRef.current !== slot || loadedChannelIdsRef.current[slot] !== channel.id || hasPlayedOnceRef.current) {
          return;
        }
        teardownSlot(slot);
        handleActiveFail(`Timed out loading Server ${srvIdx + 1} (${serverTimeoutSeconds}s).`);
      }, serverTimeoutMsRef.current);

      attachSourceToSlot(slot, channel, {
        mutedMode: mutedRef.current,
        serverIdx: srvIdx,
        onError: handleActiveFail,
      });
    };

    loadActiveServer(0);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [channel.id, channel.streamUrl, reloadNonce, multiViewMode]);

  // Configurable auto-skip countdown when the active stream shows an error card (follows same active list!)
  useEffect(() => {
    if (!errorMsg || autoSkipCancelled || errorSkipSeconds <= 0 || !autoSkipTarget || autoSkipTarget.id === channel.id) {
      setErrorSkipCountdown(null);
      return;
    }
    setErrorSkipCountdown(errorSkipSeconds);
    const id = window.setInterval(() => {
      setErrorSkipCountdown((prev) => {
        if (prev === null) return null;
        if (prev <= 1) {
          window.clearInterval(id);
          return 0;
        }
        return prev - 1;
      });
    }, 1000);
    return () => window.clearInterval(id);
  }, [errorMsg, autoSkipCancelled, errorSkipSeconds, channel.id, autoSkipTarget?.id]);

  useEffect(() => {
    if (errorSkipCountdown === 0 && errorMsg && !autoSkipCancelled) {
      setErrorSkipCountdown(null);
      const ctx = resolveErrorContext();
      const nextInfo = getNextInMode(channel, lastDirRef.current, ctx.mode, ctx.category);
      if (nextInfo && nextInfo.channel.id !== channel.id) {
        if (ctx.mode === 'category') setStripCategory(nextInfo.nextCategory);
        lastSourceRef.current = {
          mode: ctx.mode,
          category: nextInfo.nextCategory,
          step: ctx.step,
        };
        keepStepOnSwitchRef.current = { step: ctx.step, fromTape: nextInfo.fromTape };
        if (ctx.step > 0) bumpControlsTimer(false);
        onSelectChannel(nextInfo.channel);
      }
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [errorSkipCountdown, errorMsg, autoSkipCancelled]);

  // 3-second auto-skip countdown when a preloaded channel fails (keeps Channel A running & stays in same list!)
  useEffect(() => {
    if (!pendingSwitch?.error || pendingSwitch.countdown === null) return;
    if (pendingSwitch.countdown <= 0) {
      const nextInfo = getNextInMode(
        pendingSwitch.channel,
        pendingSwitch.dir,
        pendingSwitch.mode,
        pendingSwitch.category
      );
      if (nextInfo && nextInfo.channel.id !== channel.id) {
        if (pendingSwitch.mode === 'category') setStripCategory(nextInfo.nextCategory);
        startSeamlessSwitch(
          nextInfo.channel,
          pendingSwitch.step,
          nextInfo.fromTape,
          pendingSwitch.dir,
          pendingSwitch.mode,
          nextInfo.nextCategory
        );
      } else {
        setPendingSwitch(null);
      }
      return;
    }
    const timer = window.setTimeout(() => {
      setPendingSwitch((prev) =>
        prev && prev.error && prev.countdown !== null
          ? { ...prev, countdown: prev.countdown - 1 }
          : prev
      );
    }, 1000);
    return () => window.clearTimeout(timer);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [pendingSwitch?.channel.id, pendingSwitch?.error, pendingSwitch?.countdown]);

  useEffect(() => {
    const onFs = () => setIsFullscreen(Boolean(document.fullscreenElement));
    document.addEventListener('fullscreenchange', onFs);
    return () => document.removeEventListener('fullscreenchange', onFs);
  }, []);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.target instanceof HTMLInputElement || e.target instanceof HTMLTextAreaElement) return;
      if (e.key === 'Escape' && !document.fullscreenElement) {
        if (syncPanelOpen || resPanelOpen || serverPanelOpen) {
          setSyncPanelOpen(false);
          setResPanelOpen(false);
          setServerPanelOpen(false);
        }
        else if (downStep > 0) setDownStep(0);
        else if (zoomReturn) restoreMultiViewFromZoom();
        else onBack();
      } else if (e.key === ' ' && multiViewMode === 2) {
        e.preventDefault();
        toggleActiveSlotPause();
      } else if (e.key === ' ' && multiViewMode === 1 && getActiveVideo()) {
        e.preventDefault();
        const video = getActiveVideo()!;
        if (video.paused) void video.play();
        else video.pause();
        bumpControlsTimer(true);
      } else if (e.key.toLowerCase() === 'm' && multiViewMode === 1 && getActiveVideo()) {
        const video = getActiveVideo()!;
        video.muted = !video.muted;
        setMuted(video.muted);
        bumpControlsTimer(true);
      } else if (e.key.toLowerCase() === 'f') {
        toggleFullscreen();
      } else if (e.key === 'ArrowUp') {
        e.preventDefault();
        if (downStep === 0 || downStep === 1) {
          setDownStep(0);
          setPendingSwitch((prev) => (prev ? { ...prev, step: 0 } : prev));
        } else {
          const pos = enabledSteps.indexOf(downStep);
          const next = pos > 0 ? enabledSteps[pos - 1] : 0;
          if (next >= 2) {
            const nextMode = modeForStep(next);
            const initCat = getDisplayCategory(channel, categoryMap, brandByChannelId);
            if (nextMode === 'category') setStripCategory(initCat);
            const initIdx =
              nextMode === 'recent'
                ? activeRecentIdx
                : nextMode === 'frequent'
                ? Math.max(0, frequentStripChannels.findIndex((c) => c.id === channel.id))
                : nextMode === 'favorite'
                ? Math.max(0, favoriteStripChannels.findIndex((c) => c.id === channel.id))
                : nextMode === 'category'
                ? Math.max(0, (groupedByCategory.get(initCat) ?? []).findIndex((c) => c.id === channel.id))
                : Math.max(0, orderedByCategory.findIndex((c) => c.id === channel.id));
            setBrowseStripIdx(initIdx);
          }
          setDownStep(next);
          setPendingSwitch((prev) => (prev ? { ...prev, step: next } : prev));
          if (next > 0) bumpControlsTimer(false);
        }
      } else if (e.key === 'ArrowDown') {
        e.preventDefault();
        setZapToastVisible(false);
        if (downStep === 0) {
          setDownStep(1);
          setPendingSwitch((prev) => (prev ? { ...prev, step: 1 } : prev));
          bumpControlsTimer(false);
        } else {
          const pos = enabledSteps.indexOf(downStep);
          if (pos >= 0 && pos < enabledSteps.length - 1) {
            const next = enabledSteps[pos + 1];
            const nextMode = modeForStep(next);
            const initCat = getDisplayCategory(channel, categoryMap, brandByChannelId);
            if (nextMode === 'category') {
              setStripCategory(initCat);
            }
            if (next >= 2) {
              const initIdx =
                nextMode === 'recent'
                  ? activeRecentIdx
                  : nextMode === 'frequent'
                  ? Math.max(0, frequentStripChannels.findIndex((c) => c.id === channel.id))
                  : nextMode === 'favorite'
                  ? Math.max(0, favoriteStripChannels.findIndex((c) => c.id === channel.id))
                  : nextMode === 'category'
                  ? Math.max(0, (groupedByCategory.get(initCat) ?? []).findIndex((c) => c.id === channel.id))
                  : Math.max(0, orderedByCategory.findIndex((c) => c.id === channel.id));
              setBrowseStripIdx(initIdx);
            }
            setDownStep(next);
            setPendingSwitch((prev) => (prev ? { ...prev, step: next } : prev));
          }
          bumpControlsTimer(false);
        }
      } else if (e.key === 'ArrowLeft') {
        e.preventDefault();
        if (multiViewMode > 1 && downStep === 0) {
          setFocusedSlot((s) => Math.max(0, s - 1));
        } else if (downStep === 0) zapAll(-1, 0);
        else if (downStep >= 2) {
          bumpControlsTimer(false);
          stepInActiveStrip(-1);
        }
      } else if (e.key === 'ArrowRight') {
        e.preventDefault();
        if (multiViewMode > 1 && downStep === 0) {
          setFocusedSlot((s) => Math.min(multiViewMode - 1, s + 1));
        } else if (downStep === 0) zapAll(1, 0);
        else if (downStep >= 2) {
          bumpControlsTimer(false);
          stepInActiveStrip(1);
        }
      } else if (e.key === 'Enter' && multiViewMode === 2 && downStep === 0 && !syncPanelOpen) {
        e.preventDefault();
        toggleActiveSlotPause();
      } else if (e.key === 'Enter' && downStep >= 2 && isConfirmStripNav) {
        e.preventDefault();
        const target = activeStripChannels[cursorStripIdx];
        if (target && target.id !== channel.id) {
          const dir: -1 | 1 = cursorStripIdx < activeStripIdx ? -1 : 1;
          bumpControlsTimer(false);
          switchChannelKeepStep(
            target,
            downStep,
            activeMode === 'recent',
            dir,
            activeMode === 'recent' ||
              activeMode === 'frequent' ||
              activeMode === 'favorite' ||
              activeMode === 'category' ||
              activeMode === 'all'
              ? activeMode
              : 'all',
            activeMode === 'all'
              ? getDisplayCategory(target, categoryMap, brandByChannelId)
              : stripCategory
          );
        } else {
          setDownStep(0);
        }
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [
    activeAllIdx,
    activeMode,
    activeRecentIdx,
    activeStripChannels,
    activeStripIdx,
    brandByChannelId,
    browseStripIdx,
    categoryChannels,
    categoryMap,
    categoryNames,
    channel,
    cursorStripIdx,
    downStep,
    enabledSteps,
    errorMsg,
    favoriteStripChannels,
    focusedSlot,
    frequentStripChannels,
    groupedByCategory,
    isConfirmStripNav,
    multiViewMode,
    multiViewSlots,
    onBack,
    orderedByCategory,
    pendingSwitch,
    playing,
    recentStripChannels,
    step2Mode,
    step3Mode,
    step4Mode,
    stripCategory,
    syncPanelOpen,
    resPanelOpen,
    serverPanelOpen,
    zoomReturn,
  ]);

  const togglePlay = () => {
    const video = getActiveVideo();
    if (!video) return;
    if (video.paused) void video.play().catch(() => {});
    else video.pause();
  };

  const toggleMute = () => {
    if (multiViewMode === 2) {
      setMuted((prev) => !prev);
      return;
    }
    const video = getActiveVideo();
    if (!video) return;
    video.muted = !video.muted;
    setMuted(video.muted);
  };

  const handleVolumeChange = (next: number) => {
    const video = getActiveVideo();
    setVolume(next);
    if (video) {
      video.volume = next;
      video.muted = next === 0;
      setMuted(next === 0);
    }
  };

  const toggleFullscreen = () => {
    const box = playerBoxRef.current;
    if (!box) return;
    if (document.fullscreenElement) void document.exitFullscreen();
    else void box.requestFullscreen?.().catch(() => {});
  };

  const copyStreamUrl = async () => {
    try {
      await navigator.clipboard.writeText(channel.streamUrl);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 2000);
    } catch {
      // Clipboard unavailable
    }
  };

  const accentClass = incognito ? 'bg-indigo-500' : 'bg-[#e50914]';
  const isFav = favorites.has(channel.id);

  return (
    <div className="mx-auto w-full max-w-[1600px] px-4 py-4 lg:px-6">
      <div className="mb-3 flex items-center justify-between gap-3">
        <button
          type="button"
          onClick={onBack}
          className="inline-flex items-center gap-2 whitespace-nowrap rounded-lg bg-[#24242c] px-3.5 py-2 text-xs font-semibold text-[#f5f5f7] transition-all hover:scale-[1.03] hover:bg-[#f1f1f1] hover:text-[#0f0f0f] focus-visible:scale-[1.03] focus-visible:bg-[#f1f1f1] focus-visible:text-[#0f0f0f] focus-visible:outline-none"
        >
          <ArrowLeft className="h-4 w-4" />
          Back to channels
        </button>
        <p className="hidden truncate text-xs text-[#9b9ba8] sm:block">
          {channel.playlistName} · {channel.category}
        </p>
      </div>

      {/* Full-width TV player layout matching Android TV APK */}
      <div className="w-full">
        {/* Player + Channel details + EPG */}
        <div className="min-w-0">
          <div
            ref={playerBoxRef}
            onMouseMove={() => bumpControlsTimer(true)}
            onMouseLeave={() => {
              if (downStep === 1 && !syncPanelOpen && !resPanelOpen && !serverPanelOpen) setDownStep(0);
            }}
            className="group relative aspect-video w-full overflow-hidden rounded-xl bg-black ring-1 ring-white/10"
          >
            {multiViewMode === 2 && (
              <div className={`absolute inset-0 z-10 flex flex-col ${incognito ? 'bg-[#0b0b12]' : 'bg-[#0e0e12]'}`}>
                <div className="min-h-0 w-full flex-1">
                  <DualViewStage
                    slots={multiViewSlots}
                    focusedSlot={focusedSlot}
                    pausedSlots={pausedSlots}
                    menuOpen={downStep > 0}
                    categoryMap={categoryMap}
                    brandByChannelId={brandByChannelId}
                    epgMap={epgMap}
                    nowTick={nowTick}
                    incognito={incognito}
                    volume={muted ? 0 : volume}
                    splitActivePct={dualViewSplitPct}
                    consumeAdoptedHls={consumeAdoptedDualHls}
                    registerSlotHandoff={registerDualSlotHandoff}
                    onTapTile={handleTapMultiTile}
                  />
                </div>
                {downStep === 0 && showRemoteHints && (
                  <p
                    className="shrink-0 px-4 py-2 text-[11px] text-white"
                    style={{ opacity: Math.min(100, Math.max(10, remoteHintsOpacity)) / 100 }}
                  >
                    Left / Right Switch Active ({Math.min(90, Math.max(50, Math.round(dualViewSplitPct)))}/
                    {100 - Math.min(90, Math.max(50, Math.round(dualViewSplitPct)))}) · OK / Space Play / Pause · Down Menu
                  </p>
                )}
              </div>
            )}

            {multiViewMode === 1 && ([0, 1] as const).map((slot) => {
              const isActive = activeSlot === slot;
              return (
                <video
                  key={slot}
                  ref={slot === 0 ? slotVideo0Ref : slotVideo1Ref}
                  playsInline
                  muted={isActive ? muted : true}
                  className={`absolute inset-0 h-full w-full object-contain transition-opacity duration-150 ${
                    isActive ? 'z-10 opacity-100' : 'pointer-events-none z-0 opacity-0'
                  }`}
                  onCanPlay={() => {
                    if (activeSlotRef.current !== slot && loadedChannelIdsRef.current[slot]) {
                      commitStandbySlot(slot);
                    }
                  }}
                  onPlaying={() => {
                    if (activeSlotRef.current === slot) {
                      const firstReady = !hasPlayedOnceRef.current;
                      clearActiveTimeout();
                      hasPlayedOnceRef.current = true;
                      failedSweepIdsRef.current.clear();
                      if (firstReady) {
                        lastZapAnchorRef.current = null;
                      }
                      setPlaying(true);
                      setBuffering(false);
                      setErrorMsg(null);
                      setErrorSkipCountdown(null);
                    } else if (loadedChannelIdsRef.current[slot]) {
                      commitStandbySlot(slot);
                    }
                  }}
                  onPause={() => {
                    if (activeSlotRef.current === slot) setPlaying(false);
                  }}
                  onWaiting={() => {
                    if (activeSlotRef.current !== slot) return;
                    setBuffering(true);
                    if (hasPlayedOnceRef.current && !errorMsg) {
                      const now = Date.now();
                      const recent = stallTimestampsRef.current.filter((t) => now - t <= 45000);
                      recent.push(now);
                      stallTimestampsRef.current = recent;
                      if (playbackResolutionMode === 'auto') {
                        setAutoPromoted1080(false);
                        autoCooldownUntilRef.current = now + 30000;
                        applyHlsResolutionCap(getSlotHls(slot), '720');
                      }
                      if (recent.length >= 2 && autoBufferBoost && !boostedBufferRef.current) {
                        boostedBufferRef.current = true;
                        const hls = getSlotHls(slot);
                        if (hls) {
                          const boostedSec = Math.min(40, Math.max(bufferMaxSec + 10, 28));
                          hls.config.maxBufferLength = boostedSec;
                          hls.config.maxMaxBufferLength = Math.min(45, boostedSec + 6);
                        }
                        showSyncToast('Auto-expanded buffer for smoother playback.');
                      }
                      if (recent.length >= 3) {
                        stallTimestampsRef.current = [];
                        const servers = getChannelServers(channel);
                        if (activeServerIdxRef.current + 1 < servers.length) {
                          const nextSrv = activeServerIdxRef.current + 1;
                          showSyncToast(`${channel.name}: Server ${nextSrv + 1}/${servers.length}…`);
                          startSeamlessSwitch(
                            channel,
                            downStep,
                            false,
                            1,
                            lastSourceRef.current.mode,
                            lastSourceRef.current.category,
                            nextSrv
                          );
                        } else {
                          onRecordChannelFailure?.(channel.id);
                          const ctx = resolveErrorContext();
                          const nextInfo = getNextInMode(channel, lastDirRef.current, ctx.mode, ctx.category);
                          if (nextInfo && nextInfo.channel.id !== channel.id) {
                            showSyncToast(`${channel.name} unstable — switching to ${nextInfo.channel.name}`);
                            startSeamlessSwitch(
                              nextInfo.channel,
                              downStep,
                              nextInfo.fromTape,
                              lastDirRef.current,
                              ctx.mode,
                              nextInfo.nextCategory
                            );
                          }
                        }
                      }
                    }
                  }}
                  onError={() => {
                    if (!loadedChannelIdsRef.current[slot]) return;
                    const msg =
                      'Unable to play this stream in the browser. Copy the URL or open directly on the Android TV APK.';
                    if (activeSlotRef.current === slot) {
                      clearActiveTimeout();
                      if (activeFailHandlerRef.current) {
                        activeFailHandlerRef.current(msg);
                      } else if (!errorMsg) {
                        setBuffering(false);
                        setErrorMsg(msg);
                      }
                    } else if (pendingSwitch && pendingSwitch.channel.id === loadedChannelIdsRef.current[slot]) {
                      if (pendingCascadeFailRef.current) {
                        pendingCascadeFailRef.current(msg);
                      } else {
                        clearPreloadTimer();
                        teardownSlot(slot);
                        setPendingSwitch(null);
                      }
                    }
                  }}
                  onClick={isActive ? togglePlay : undefined}
                />
              );
            })}

            {multiViewMode === 1 && currentSyncMs < 0 && (
              <canvas
                ref={videoDelayCanvasRef}
                className={`pointer-events-none absolute inset-0 z-[11] h-full w-full object-contain transition-opacity duration-150 ${
                  hasDelayedVideoFrame ? 'opacity-100' : 'opacity-0'
                }`}
              />
            )}

            {/* Initial connect overlay before the channel starts rendering frames */}
            {multiViewMode === 1 && buffering && !hasPlayedOnceRef.current && !errorMsg && !pendingSwitch && (
              <div className="pointer-events-none absolute inset-0 z-20 flex flex-col items-center justify-center gap-3 bg-black/40">
                <div className="h-9 w-9 animate-spin rounded-full border-2 border-white/25 border-t-white" />
                <span className="text-xs font-medium text-white/85">Connecting to {channel.name}...</span>
              </div>
            )}

            {/* Directional side loading circle (or failed preload 3s countdown) while Channel A keeps running */}
            {pendingSwitch && (
              <div
                className={`absolute top-1/2 z-30 -translate-y-1/2 ${
                  pendingSwitch.dir >= 0 ? 'right-5' : 'left-5'
                }`}
              >
                {!pendingSwitch.error ? (
                  <div className="flex min-w-[132px] max-w-[168px] flex-col items-center gap-2 rounded-2xl bg-[#0a0a12]/60 px-4 py-3.5 text-center shadow-xl ring-1 ring-white/25 backdrop-blur-sm">
                    <div className="relative flex h-14 w-14 items-center justify-center">
                      <div className="absolute inset-0 animate-spin rounded-full border-[3px] border-white/25 border-t-white" />
                      <div
                        className="flex h-11 w-11 items-center justify-center overflow-hidden rounded-full p-1.5"
                        style={{
                          backgroundImage: `radial-gradient(circle, ${getChannelColor(pendingSwitch.channel.name)}73 0%, #14141c 88%)`,
                        }}
                      >
                        {pendingSwitch.channel.logoUrl ? (
                          <img
                            src={pendingSwitch.channel.logoUrl}
                            alt={pendingSwitch.channel.name}
                            referrerPolicy="no-referrer"
                            className="h-full w-full object-contain"
                            onError={(e) => {
                              e.currentTarget.style.display = 'none';
                              const fallback = e.currentTarget.nextElementSibling as HTMLElement | null;
                              if (fallback) fallback.style.display = 'block';
                            }}
                          />
                        ) : null}
                        <span
                          className="text-[11px] font-bold text-white drop-shadow"
                          style={{ display: pendingSwitch.channel.logoUrl ? 'none' : 'block' }}
                        >
                          {getChannelInitials(pendingSwitch.channel.name)}
                        </span>
                      </div>
                    </div>
                    <div className="w-full min-w-0">
                      <p className="truncate text-[12.5px] font-semibold text-white drop-shadow">
                        {pendingSwitch.channel.name}
                      </p>
                      <p className="text-[10.5px] text-white/85 drop-shadow">
                        {pendingSwitch.dir >= 0 ? 'Loading next… →' : '← Loading next…'}
                      </p>
                    </div>
                  </div>
                ) : (
                  <div className="flex w-[228px] flex-col gap-2 rounded-2xl bg-black/35 p-3.5 shadow-xl ring-1 ring-red-400/50 backdrop-blur-sm">
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <p className="truncate text-xs font-bold text-white drop-shadow">{pendingSwitch.channel.name}</p>
                        <p className="mt-0.5 text-[11px] text-white/90 drop-shadow">
                          {errorSkipSeconds > 0 && pendingSwitch.countdown !== null ? (
                            <>
                              Unavailable · Next in {listLabelFor(pendingSwitch.mode, pendingSwitch.category)} in{' '}
                              <span className="font-bold text-white tabular-nums">{pendingSwitch.countdown}s</span>
                            </>
                          ) : (
                            <>Unavailable · Auto-skip off</>
                          )}
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={cancelPendingSwitch}
                        aria-label="Cancel skip"
                        className="rounded-md p-1 text-white/80 hover:bg-white/15 hover:text-white"
                      >
                        <X className="h-3.5 w-3.5" />
                      </button>
                    </div>
                    {errorSkipSeconds > 0 && pendingSwitch.countdown !== null && (
                      <div className="h-1 w-full overflow-hidden rounded-full bg-white/25">
                        <div
                          className={`h-full transition-all duration-1000 ease-linear ${accentClass}`}
                          style={{
                            width: `${Math.max(0, Math.min(100, (pendingSwitch.countdown / Math.max(1, errorSkipSeconds)) * 100))}%`,
                          }}
                        />
                      </div>
                    )}
                    {(showSkipNowButton || showStayHereButton) && (
                      <div className="flex items-center gap-1.5">
                        {showSkipNowButton && (
                          <button
                            type="button"
                            onClick={() => {
                              const nextInfo = getNextInMode(
                                pendingSwitch.channel,
                                pendingSwitch.dir,
                                pendingSwitch.mode,
                                pendingSwitch.category
                              );
                              if (nextInfo) {
                                if (pendingSwitch.mode === 'category') setStripCategory(nextInfo.nextCategory);
                                startSeamlessSwitch(
                                  nextInfo.channel,
                                  pendingSwitch.step,
                                  nextInfo.fromTape,
                                  pendingSwitch.dir,
                                  pendingSwitch.mode,
                                  nextInfo.nextCategory
                                );
                              }
                            }}
                            className={`flex-1 rounded-lg px-2 py-1 text-[11px] font-semibold text-white backdrop-blur-sm ${
                              incognito ? 'bg-indigo-500/80 hover:bg-indigo-500/95' : 'bg-[#e50914]/80 hover:bg-[#e50914]/95'
                            }`}
                          >
                            Skip now
                          </button>
                        )}
                        {showStayHereButton && (
                          <button
                            type="button"
                            onClick={cancelPendingSwitch}
                            className="flex-1 rounded-lg bg-white/15 px-2 py-1 text-[11px] font-medium text-white backdrop-blur-sm hover:bg-white/25"
                          >
                            Stay here
                          </button>
                        )}
                      </div>
                    )}
                  </div>
                )}
              </div>
            )}

            {errorMsg && (
              <div className="absolute inset-0 z-20 flex flex-col items-center justify-center gap-4 bg-black/65 px-6 text-center backdrop-blur-sm">
                <Tv className="h-10 w-10 text-white/65" />
                <div className="max-w-md space-y-1.5">
                  <p className="text-sm font-semibold text-white">Browser playback restricted</p>
                  <p className="text-xs leading-relaxed text-white/75">{errorMsg}</p>
                  {errorSkipCountdown !== null && !autoSkipCancelled && errorSkipSeconds > 0 && autoSkipTarget && (
                    <div className="mx-auto mt-3 max-w-xs space-y-1.5">
                      <p className="text-xs font-medium text-white/95 tabular-nums">
                        Next in <span className="font-semibold text-white">{autoSkipModeLabel}</span>: {autoSkipTarget.name} in{' '}
                        <span className="font-bold text-[#ff525b]">{errorSkipCountdown}s</span>...
                      </p>
                      <div className="h-1 w-full overflow-hidden rounded-full bg-white/20">
                        <div
                          className={`h-full transition-all duration-1000 ease-linear ${accentClass}`}
                          style={{
                            width: `${Math.max(0, Math.min(100, (errorSkipCountdown / Math.max(1, errorSkipSeconds)) * 100))}%`,
                          }}
                        />
                      </div>
                    </div>
                  )}
                </div>
                <div className="flex flex-wrap items-center justify-center gap-2">
                  {showStayHereButton && errorSkipCountdown !== null && !autoSkipCancelled && autoSkipTarget && (
                    <button
                      type="button"
                      onClick={() => {
                        setAutoSkipCancelled(true);
                        setErrorSkipCountdown(null);
                      }}
                      className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-white/15 px-3.5 py-2 text-xs font-semibold text-white ring-1 ring-white/25 hover:bg-white/25"
                    >
                      <X className="h-3.5 w-3.5" />
                      Stay here ({errorSkipCountdown}s)
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={() => {
                      setAutoSkipCancelled(true);
                      setErrorSkipCountdown(null);
                      setReloadNonce((n) => n + 1);
                    }}
                    className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg px-3.5 py-2 text-xs font-semibold text-white ${accentClass} hover:opacity-90`}
                  >
                    <RotateCw className="h-3.5 w-3.5" />
                    Retry stream
                  </button>
                  {showSkipNowButton && autoSkipTarget && autoSkipTarget.id !== channel.id && (
                    <button
                      type="button"
                      onClick={() => {
                        setAutoSkipCancelled(true);
                        setErrorSkipCountdown(null);
                        const ctx = resolveErrorContext();
                        const nextInfo = getNextInMode(channel, lastDirRef.current, ctx.mode, ctx.category);
                        if (nextInfo) {
                          if (ctx.mode === 'category') setStripCategory(nextInfo.nextCategory);
                          lastSourceRef.current = {
                            mode: ctx.mode,
                            category: nextInfo.nextCategory,
                            step: ctx.step,
                          };
                          keepStepOnSwitchRef.current = { step: ctx.step, fromTape: nextInfo.fromTape };
                          onSelectChannel(nextInfo.channel);
                        }
                      }}
                      className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-white/10 px-3.5 py-2 text-xs font-medium text-white hover:bg-white/15"
                    >
                      <SkipForward className="h-3.5 w-3.5" />
                      Next in {autoSkipModeLabel}
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={() => {
                      setAutoSkipCancelled(true);
                      setErrorSkipCountdown(null);
                      void copyStreamUrl();
                    }}
                    className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-white/10 px-3.5 py-2 text-xs font-medium text-white hover:bg-white/15"
                  >
                    {copied ? <Check className="h-3.5 w-3.5 text-emerald-400" /> : <Copy className="h-3.5 w-3.5" />}
                    {copied ? 'Copied URL' : 'Copy stream URL'}
                  </button>
                  <a
                    href={channel.streamUrl}
                    target="_blank"
                    rel="noreferrer"
                    onClick={() => {
                      setAutoSkipCancelled(true);
                      setErrorSkipCountdown(null);
                    }}
                    className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-white/10 px-3.5 py-2 text-xs font-medium text-white hover:bg-white/15"
                  >
                    <ExternalLink className="h-3.5 w-3.5" />
                    Open direct
                  </a>
                </div>
              </div>
            )}

            {/* Top-left corner card matching APK PlayerZapToastOverlay: same-channel buffering spinner (NO arrow), next-channel preload, or zap info */}
            {(() => {
              const isPreloadingNext = Boolean(pendingSwitch && !pendingSwitch.error);
              const isSameChannelBuffering = buffering && hasPlayedOnceRef.current && !isPreloadingNext;
              const showCornerCard =
                (zapToastVisible || isPreloadingNext || isSameChannelBuffering) &&
                downStep === 0 &&
                !errorMsg;
              if (!showCornerCard) return null;
              const cardTitle = isPreloadingNext ? pendingSwitch!.channel.name : channel.name;
              const cardSub = isPreloadingNext
                ? 'Loading next channel…'
                : isSameChannelBuffering
                ? 'Buffering…'
                : `${currentEffectiveCategory} · ${inCategoryIdx + 1}/${currentCategoryChannels.length} · All ${activeAllIdx + 1}/${orderedByCategory.length}`;
              const showSpinner = isPreloadingNext || isSameChannelBuffering;
              return (
                <div className="pointer-events-none absolute left-6 top-6 z-20 flex items-center gap-[11px] rounded-[14px] border border-white/16 bg-[#0e0e14]/87 px-4 py-[11px] backdrop-blur-sm">
                  {showSpinner ? (
                    <span
                      className={`h-[15px] w-[15px] shrink-0 animate-spin rounded-full border-2 border-white/22 ${
                        incognito ? 'border-t-[#818cf8]' : 'border-t-[#e50914]'
                      }`}
                    />
                  ) : (
                    <span className={`h-2 w-2 shrink-0 rounded-full ${accentClass}`} />
                  )}
                  <div className="min-w-0">
                    <p className="truncate text-[15px] font-bold text-[#f5f5f7]">{cardTitle}</p>
                    <p className="truncate text-[11px] text-[#b4b4be] tabular-nums">{cardSub}</p>
                  </div>
                </div>
              );
            })()}

            {/* Identical Floating Transparent 4-Step Bottom Overlay across 1-Screen & 2-Screen */}
            {(() => {
              const activeDisplayChannel =
                (multiViewMode === 2 ? multiViewSlots[focusedSlot] : channel) ?? channel;
              const activeDisplayCat = getDisplayCategory(activeDisplayChannel, categoryMap, brandByChannelId);
              const activeDisplayEpg = getChannelEpgSnapshot(activeDisplayChannel, epgMap, nowTick);
              const activeDisplaySyncMs = Math.max(
                -2000,
                Math.min(2000, Math.round(syncOffsets[activeDisplayChannel.id] ?? 0))
              );
              const displayStep: 1 | 2 | 3 | 4 = downStep > 0 ? (downStep as 1 | 2 | 3 | 4) : lastVisibleStep;
              const stripSnap = downStep >= 2 ? null : lastStripSnapRef.current;
              const displayMode = downStep > 0 ? activeMode : (displayStep === 1 ? 'menu' : (stripSnap?.mode ?? modeForStep(displayStep)));
              const displayStripChannels = downStep >= 2 ? activeStripChannels : (stripSnap?.channels ?? activeStripChannels);
              const displayActiveStripIdx = downStep >= 2 ? activeStripIdx : (stripSnap?.activeStripIdx ?? activeStripIdx);
              const displayCursorStripIdx = downStep >= 2 ? cursorStripIdx : (stripSnap?.cursorStripIdx ?? cursorStripIdx);
              const displayWindowStart = downStep >= 2 ? windowStart : (stripSnap?.windowStart ?? windowStart);
              const displayWindowedStrip = downStep >= 2 ? windowedStripChannels : (stripSnap?.windowed ?? windowedStripChannels);
              const displayLeftSpacerPx = downStep >= 2 ? stripLeftSpacerPx : (stripSnap?.leftPx ?? stripLeftSpacerPx);
              const displayRightSpacerPx = downStep >= 2 ? stripRightSpacerPx : (stripSnap?.rightPx ?? stripRightSpacerPx);
              const displayStripCategory = downStep >= 2 ? stripCategory : (stripSnap?.category ?? stripCategory);
              const stepEnterClass =
                stepDirection === 'forward' ? 'player-step-enter-forward' : 'player-step-enter-backward';
              return (
            <div
              aria-hidden={downStep === 0}
              className={`absolute inset-x-0 bottom-0 z-20 flex max-h-[65%] flex-col justify-end bg-gradient-to-t from-black/82 via-black/58 to-transparent px-4 pb-3 pt-10 backdrop-blur-[2px] transition-[opacity,transform] duration-[280ms] ease-[cubic-bezier(0.22,1,0.36,1)] will-change-[transform,opacity] ${
                downStep > 0 ? 'translate-y-0 opacity-100' : 'pointer-events-none translate-y-6 opacity-0'
              }`}
            >
              {overlayMounted && (
              <>
              {/* Step 1: Compact Icon-Only Menu Bar + Resolution & Server Pickers */}
              {displayStep === 1 && (
                <div key={`step-1`} className={stepEnterClass}>
                  {syncPanelOpen && (
                    <div className="player-subpanel-enter mb-3 rounded-xl border border-white/15 bg-black/80 p-3 shadow-2xl backdrop-blur-md">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <div className="min-w-0">
                          <p className="truncate text-xs font-bold text-white">
                            Audio / Video Sync · {activeDisplayChannel.name}
                          </p>
                          <p className="text-[11px] text-white/70">
                            This channel only · Adjust in 100ms steps · Saved automatically
                          </p>
                        </div>
                        <div className="flex items-center gap-2">
                          <span
                            className={`rounded-md px-2 py-0.5 text-[11px] font-bold tabular-nums ${
                              activeDisplaySyncMs === 0
                                ? 'bg-white/10 text-white/85'
                                : activeDisplaySyncMs > 0
                                ? 'bg-amber-500/20 text-amber-300'
                                : 'bg-sky-500/20 text-sky-300'
                            }`}
                          >
                            {activeDisplaySyncMs === 0
                              ? 'Synced (0ms)'
                              : activeDisplaySyncMs > 0
                              ? `+${activeDisplaySyncMs}ms`
                              : `${activeDisplaySyncMs}ms`}
                          </span>
                          <button
                            type="button"
                            onClick={() => setSyncPanelOpen(false)}
                            aria-label="Close sync panel"
                            className="rounded-md p-1 text-white/75 hover:bg-white/15 hover:text-white"
                          >
                            <X className="h-3.5 w-3.5" />
                          </button>
                        </div>
                      </div>
                      <div className="mt-2.5 flex flex-wrap items-center gap-1.5">
                        <button
                          type="button"
                          onClick={handleAutoSync}
                          className={`rounded-lg px-2.5 py-1.5 text-xs font-semibold text-white transition-colors ${accentClass} hover:opacity-90`}
                        >
                          Auto Sync
                        </button>
                        <button
                          type="button"
                          onClick={() => handleAdjustSync(activeDisplaySyncMs - 100)}
                          className="rounded-lg bg-white/10 px-3 py-1.5 text-xs font-semibold text-white hover:bg-white/20"
                        >
                          -100ms
                        </button>
                        <button
                          type="button"
                          onClick={() => handleAdjustSync(0)}
                          className="rounded-lg bg-white/10 px-2.5 py-1.5 text-xs font-semibold text-white/90 hover:bg-white/20"
                        >
                          Reset 0ms
                        </button>
                        <button
                          type="button"
                          onClick={() => handleAdjustSync(activeDisplaySyncMs + 100)}
                          className="rounded-lg bg-white/10 px-3 py-1.5 text-xs font-semibold text-white hover:bg-white/20"
                        >
                          +100ms
                        </button>
                        <button
                          type="button"
                          onClick={() => setSyncPanelOpen(false)}
                          className="rounded-lg bg-white/10 px-2.5 py-1.5 text-xs font-semibold text-white/90 hover:bg-white/20"
                        >
                          Done
                        </button>
                      </div>
                      {syncStatusMsg ? (
                        <p className="mt-2 text-[10px] text-white/60">{syncStatusMsg}</p>
                      ) : (
                        showRemoteHints && (
                          <p
                            className="mt-2 text-[10px] text-white"
                            style={{ opacity: Math.min(100, Math.max(10, remoteHintsOpacity)) / 100 }}
                          >
                            Use -100ms / +100ms for fine lip-sync, or Auto Sync for live drift
                          </p>
                        )
                      )}
                    </div>
                  )}

                  {resPanelOpen && (
                    <div className="player-subpanel-enter mb-3 rounded-xl border border-white/15 bg-black/80 p-3 shadow-2xl backdrop-blur-md">
                      <div className="flex items-center justify-between gap-2">
                        <p className="truncate text-xs font-bold text-white">
                          Video Resolution · Auto starts 720p then steps up to 1080p
                        </p>
                        <div className="flex shrink-0 items-center gap-2">
                          <span className="rounded-md bg-white/10 px-2 py-0.5 text-[11px] font-bold text-white">
                            {formatResChipLabel(playbackResolutionMode)}
                          </span>
                          <button
                            type="button"
                            onClick={() => setResPanelOpen(false)}
                            aria-label="Close resolution panel"
                            className="rounded-md p-1 text-white/75 hover:bg-white/15 hover:text-white"
                          >
                            <X className="h-3.5 w-3.5" />
                          </button>
                        </div>
                      </div>
                      <div className="mt-2.5 flex flex-wrap items-center gap-1.5">
                        {(['auto', '480', '720', '1080'] as const).map((mode) => (
                          <button
                            key={mode}
                            type="button"
                            onClick={() => {
                              setAutoPromoted1080(false);
                              autoCooldownUntilRef.current = 0;
                              onSelectPlaybackResolutionMode?.(mode);
                              bumpControlsTimer(false, Math.max(overlayTimeoutMsRef.current, 15000));
                            }}
                            className={`rounded-lg px-3 py-1.5 text-xs font-semibold text-white transition-colors ${
                              playbackResolutionMode === mode ? accentClass : 'bg-white/10 hover:bg-white/20'
                            }`}
                          >
                            {formatResChipLabel(mode)}
                          </button>
                        ))}
                        <button
                          type="button"
                          onClick={() => setResPanelOpen(false)}
                          className="rounded-lg bg-white/10 px-2.5 py-1.5 text-xs font-semibold text-white/90 hover:bg-white/20"
                        >
                          Done
                        </button>
                      </div>
                    </div>
                  )}

                  {serverPanelOpen && multiViewMode === 1 && getChannelServers(channel).length > 1 && (
                    <div className="player-subpanel-enter mb-3 rounded-xl border border-white/15 bg-black/80 p-3 shadow-2xl backdrop-blur-md">
                      <div className="flex items-center justify-between gap-2">
                        <p className="truncate text-xs font-bold text-white">
                          Servers · {channel.name} (fastest first)
                        </p>
                        <button
                          type="button"
                          onClick={() => setServerPanelOpen(false)}
                          aria-label="Close server panel"
                          className="rounded-md p-1 text-white/75 hover:bg-white/15 hover:text-white"
                        >
                          <X className="h-3.5 w-3.5" />
                        </button>
                      </div>
                      <div className="mt-2.5 flex flex-wrap items-center gap-1.5">
                        {getChannelServers(channel).map((srv, idx) => (
                          <button
                            key={`${srv.streamUrl}-${idx}`}
                            type="button"
                            onClick={() => {
                              setServerPanelOpen(false);
                              if (idx !== activeServerIdx) {
                                showSyncToast(`Switching to Server ${idx + 1}/${getChannelServers(channel).length}…`);
                                startSeamlessSwitch(
                                  channel,
                                  downStep,
                                  false,
                                  1,
                                  lastSourceRef.current.mode,
                                  lastSourceRef.current.category,
                                  idx
                                );
                              }
                              bumpControlsTimer(false, Math.max(overlayTimeoutMsRef.current, 15000));
                            }}
                            className={`rounded-lg px-3 py-1.5 text-xs font-semibold text-white transition-colors ${
                              idx === activeServerIdx ? accentClass : 'bg-white/10 hover:bg-white/20'
                            }`}
                          >
                            S{idx + 1} · {srv.playlistName || 'Server'} ({srv.latencyMs !== null ? `${srv.latencyMs}ms` : 'Running'})
                          </button>
                        ))}
                        <button
                          type="button"
                          onClick={() => setServerPanelOpen(false)}
                          className="rounded-lg bg-white/10 px-2.5 py-1.5 text-xs font-semibold text-white/90 hover:bg-white/20"
                        >
                          Done
                        </button>
                      </div>
                    </div>
                  )}

                  {activeDisplayEpg && (
                    <div className="mb-2.5 h-[3px] w-full overflow-hidden rounded-full bg-white/25">
                      <div className={`h-full ${accentClass}`} style={{ width: `${activeDisplayEpg.progressPct}%` }} />
                    </div>
                  )}

                  <div className="flex items-center justify-between gap-3">
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-base font-bold text-white">
                        {activeDisplayChannel.name}
                      </p>
                      <p className="truncate text-[11px] text-[#a8a8b8]">
                        {activeDisplayEpg
                          ? `${activeDisplayCat} · ${activeDisplayEpg.now.title} (${formatTimeRange(activeDisplayEpg.now.startMs, activeDisplayEpg.now.stopMs)})`
                          : `${activeDisplayChannel.playlistName} · ${activeDisplayCat}`}
                      </p>
                    </div>

                    <div className="flex shrink-0 items-center gap-2 px-1.5 py-1">
                      {(() => {
                        const isActivePlaying = multiViewMode === 2 ? !(pausedSlots[focusedSlot] ?? false) : playing;
                        return (
                          <button
                            type="button"
                            onClick={() => {
                              if (multiViewMode === 2) toggleActiveSlotPause();
                              else togglePlay();
                            }}
                            aria-label={isActivePlaying ? 'Pause' : 'Play'}
                            title={isActivePlaying ? 'Pause' : 'Play'}
                            className={`flex h-9 w-9 items-center justify-center rounded-full text-white transition-all hover:scale-105 hover:bg-[#f5f5f8] hover:text-[#0e0e12] focus-visible:scale-105 focus-visible:bg-[#f5f5f8] focus-visible:text-[#0e0e12] focus-visible:outline-none ${accentClass}`}
                          >
                            {isActivePlaying ? <Pause className="h-4 w-4 fill-current" /> : <Play className="h-4 w-4 fill-current" />}
                          </button>
                        );
                      })()}
                      <button
                        type="button"
                        onClick={toggleDualScreenMode}
                        aria-label={multiViewMode === 2 ? 'Switch to 1 screen' : 'Switch to 2 screens'}
                        title={multiViewMode === 2 ? 'Switch to 1 screen (stops other channel)' : 'Switch to 2 screens'}
                        className={`flex h-9 w-9 items-center justify-center rounded-full transition-all hover:scale-105 hover:bg-[#f5f5f8] hover:text-[#0e0e12] focus-visible:scale-105 focus-visible:bg-[#f5f5f8] focus-visible:text-[#0e0e12] focus-visible:outline-none ${
                          multiViewMode === 2
                            ? `${accentClass} text-white`
                            : 'bg-[#252530] text-white/90 ring-1 ring-white/10'
                        }`}
                      >
                        {multiViewMode === 2 ? <Square className="h-4 w-4" /> : <Columns2 className="h-4 w-4" />}
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          setSyncPanelOpen((prev) => {
                            const next = !prev;
                            if (next) {
                              setResPanelOpen(false);
                              setServerPanelOpen(false);
                            }
                            return next;
                          });
                          bumpControlsTimer(false, Math.max(overlayTimeoutMsRef.current, 15000));
                        }}
                        aria-label="Audio sync"
                        title="Audio / video sync"
                        className={`flex h-9 w-9 items-center justify-center rounded-full transition-all hover:scale-105 hover:bg-[#f5f5f8] hover:text-[#0e0e12] focus-visible:scale-105 focus-visible:bg-[#f5f5f8] focus-visible:text-[#0e0e12] focus-visible:outline-none ${
                          syncPanelOpen || currentSyncMs !== 0
                            ? `${accentClass} text-white`
                            : 'bg-[#252530] text-white/90 ring-1 ring-white/10'
                        }`}
                      >
                        <SlidersHorizontal className="h-4 w-4" />
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          setResPanelOpen((prev) => {
                            const next = !prev;
                            if (next) {
                              setSyncPanelOpen(false);
                              setServerPanelOpen(false);
                            }
                            return next;
                          });
                          bumpControlsTimer(false, Math.max(overlayTimeoutMsRef.current, 15000));
                        }}
                        aria-label={`Video resolution (${formatResChipLabel(playbackResolutionMode)})`}
                        title={`Video resolution: ${formatResChipLabel(playbackResolutionMode)}`}
                        className={`flex h-9 w-9 items-center justify-center rounded-full transition-all hover:scale-105 hover:bg-[#f5f5f8] hover:text-[#0e0e12] focus-visible:scale-105 focus-visible:bg-[#f5f5f8] focus-visible:text-[#0e0e12] focus-visible:outline-none ${
                          resPanelOpen || playbackResolutionMode !== 'auto'
                            ? `${accentClass} text-white`
                            : 'bg-[#252530] text-white/90 ring-1 ring-white/10'
                        }`}
                      >
                        <svg
                          viewBox="0 0 24 24"
                          fill="none"
                          stroke="currentColor"
                          strokeWidth="2"
                          strokeLinecap="round"
                          strokeLinejoin="round"
                          className="h-4 w-4"
                          aria-hidden="true"
                        >
                          <rect x="2.5" y="4" width="19" height="13" rx="2.5" />
                          <path d="M14.5 7.5H18V11" />
                          <path d="M9.5 13.5H6V10" />
                          <path d="M8.5 20.5H15.5" />
                        </svg>
                      </button>
                      {multiViewMode === 1 && getChannelServers(channel).length > 1 && (
                        <button
                          type="button"
                          onClick={() => {
                            setServerPanelOpen((prev) => {
                              const next = !prev;
                              if (next) {
                                setSyncPanelOpen(false);
                                setResPanelOpen(false);
                              }
                              return next;
                            });
                            bumpControlsTimer(false, Math.max(overlayTimeoutMsRef.current, 15000));
                          }}
                          className={`inline-flex h-9 items-center justify-center rounded-full px-3 text-xs font-semibold tabular-nums transition-all hover:scale-105 hover:bg-[#f5f5f8] hover:text-[#0e0e12] focus-visible:scale-105 focus-visible:bg-[#f5f5f8] focus-visible:text-[#0e0e12] focus-visible:outline-none ${
                            serverPanelOpen
                              ? `${accentClass} text-white`
                              : 'bg-[#252530] text-white/90 ring-1 ring-white/10'
                          }`}
                        >
                          S{activeServerIdx + 1}/{getChannelServers(channel).length}
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => {
                          const targetId = ((multiViewMode === 2 ? multiViewSlots[focusedSlot] : channel) ?? channel).id;
                          onToggleFavorite(targetId);
                        }}
                        aria-label={isFav ? 'Remove from favorites' : 'Add to favorites'}
                        title={isFav ? 'Favorited' : 'Favorite'}
                        className={`flex h-9 w-9 items-center justify-center rounded-full transition-all hover:scale-105 hover:bg-[#f5f5f8] hover:text-[#0e0e12] focus-visible:scale-105 focus-visible:bg-[#f5f5f8] focus-visible:text-[#0e0e12] focus-visible:outline-none ${
                          favorites.has(((multiViewMode === 2 ? multiViewSlots[focusedSlot] : channel) ?? channel).id)
                            ? 'bg-amber-600 text-amber-100'
                            : 'bg-[#252530] text-white/90 ring-1 ring-white/10'
                        }`}
                      >
                        <Star
                          className={`h-4 w-4 ${
                            favorites.has(((multiViewMode === 2 ? multiViewSlots[focusedSlot] : channel) ?? channel).id)
                              ? 'fill-current'
                              : ''
                          }`}
                        />
                      </button>
                      {onHideChannel && (
                        <button
                          type="button"
                          onClick={() => {
                            const targetId = ((multiViewMode === 2 ? multiViewSlots[focusedSlot] : channel) ?? channel).id;
                            onHideChannel(targetId);
                          }}
                          aria-label="Hide channel"
                          title="Hide channel"
                          className="flex h-9 w-9 items-center justify-center rounded-full bg-[#252530] text-white/90 ring-1 ring-white/10 transition-all hover:scale-105 hover:bg-[#f5f5f8] hover:text-[#0e0e12] focus-visible:scale-105 focus-visible:bg-[#f5f5f8] focus-visible:text-[#0e0e12] focus-visible:outline-none"
                        >
                          <EyeOff className="h-4 w-4" />
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={toggleMute}
                        aria-label={muted ? 'Unmute' : 'Mute'}
                        title={muted ? 'Unmute' : 'Mute'}
                        className="flex h-9 w-9 items-center justify-center rounded-full bg-[#252530] text-white/90 ring-1 ring-white/10 transition-all hover:scale-105 hover:bg-[#f5f5f8] hover:text-[#0e0e12] focus-visible:scale-105 focus-visible:bg-[#f5f5f8] focus-visible:text-[#0e0e12] focus-visible:outline-none"
                      >
                        {muted || volume === 0 ? <VolumeX className="h-4 w-4" /> : <Volume2 className="h-4 w-4" />}
                      </button>
                      {prevChannel && prevChannel.id !== channel.id && multiViewMode === 1 && (
                        <button
                          type="button"
                          onClick={() => switchChannelKeepStep(prevChannel, 1, false, -1)}
                          aria-label="Previous channel"
                          title="Previous channel"
                          className="hidden h-9 w-9 items-center justify-center rounded-full bg-[#252530] text-white/90 ring-1 ring-white/10 transition-all hover:scale-105 hover:bg-[#f5f5f8] hover:text-[#0e0e12] sm:flex"
                        >
                          <SkipBack className="h-4 w-4" />
                        </button>
                      )}
                      {nextChannel && nextChannel.id !== channel.id && multiViewMode === 1 && (
                        <button
                          type="button"
                          onClick={() => switchChannelKeepStep(nextChannel, 1, false, 1)}
                          aria-label="Next channel"
                          title="Next channel"
                          className="hidden h-9 w-9 items-center justify-center rounded-full bg-[#252530] text-white/90 ring-1 ring-white/10 transition-all hover:scale-105 hover:bg-[#f5f5f8] hover:text-[#0e0e12] sm:flex"
                        >
                          <SkipForward className="h-4 w-4" />
                        </button>
                      )}
                      {multiViewMode === 1 && (
                        <button
                          type="button"
                          onClick={() => setReloadNonce((n) => n + 1)}
                          aria-label="Reload stream"
                          title="Reload stream"
                          className="hidden h-9 w-9 items-center justify-center rounded-full bg-[#252530] text-white/90 ring-1 ring-white/10 transition-all hover:scale-105 hover:bg-[#f5f5f8] hover:text-[#0e0e12] sm:flex"
                        >
                          <RotateCw className="h-4 w-4" />
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={toggleFullscreen}
                        aria-label={isFullscreen ? 'Exit fullscreen' : 'Browser fullscreen'}
                        title={isFullscreen ? 'Exit fullscreen' : 'Browser fullscreen'}
                        className="hidden h-9 w-9 items-center justify-center rounded-full bg-[#252530] text-white/90 ring-1 ring-white/10 transition-all hover:scale-105 hover:bg-[#f5f5f8] hover:text-[#0e0e12] sm:flex"
                      >
                        {isFullscreen ? <Minimize className="h-4 w-4" /> : <Maximize className="h-4 w-4" />}
                      </button>
                      <button
                        type="button"
                        onClick={onBack}
                        aria-label="Close player"
                        title="Close player"
                        className="flex h-9 w-9 items-center justify-center rounded-full bg-[#252530] text-white/90 ring-1 ring-white/10 transition-all hover:scale-105 hover:bg-[#f5f5f8] hover:text-[#0e0e12] focus-visible:scale-105 focus-visible:bg-[#f5f5f8] focus-visible:text-[#0e0e12] focus-visible:outline-none"
                      >
                        <X className="h-4 w-4" />
                      </button>
                    </div>
                  </div>
                </div>
              )}

              {/* Steps 2, 3, 4: Dynamic Horizontal Strip matching Settings */}
              {displayStep >= 2 && displayMode !== 'none' && (
                <div key={`step-${displayStep}`} className={`space-y-1.5 ${stepEnterClass}`}>
                  <div ref={stripScrollRef} className="overflow-x-auto pb-1">
                    <div
                      className="flex w-max gap-2.5 px-1.5 py-1"
                      style={{
                        paddingLeft: `${6 + displayLeftSpacerPx}px`,
                        paddingRight: `${6 + displayRightSpacerPx}px`,
                      }}
                    >
                      {displayWindowedStrip.map((item, localIdx) => {
                        const idx = displayWindowStart + localIdx;
                        const isRunning = item.id === activeDisplayChannel.id;
                        const isHighlighted = isConfirmStripNav ? idx === displayCursorStripIdx : isRunning;
                        const badge =
                          isConfirmStripNav && isHighlighted && !isRunning
                            ? 'OK'
                            : displayMode === 'recent'
                            ? isRunning
                              ? 'PLAYING'
                              : idx < displayActiveStripIdx
                              ? 'LEFT'
                              : 'NEXT'
                            : displayMode === 'frequent'
                            ? isRunning
                              ? 'PLAYING'
                              : watchCounts[item.id]
                              ? `${watchCounts[item.id]}x`
                              : null
                            : displayMode === 'favorite'
                            ? isRunning
                              ? 'PLAYING'
                              : favorites.has(item.id)
                              ? '★ FAV'
                              : null
                            : displayMode === 'category'
                            ? isRunning
                              ? 'PLAYING'
                              : idx === 0
                              ? 'FIRST'
                              : idx === displayStripChannels.length - 1
                              ? 'LAST'
                              : null
                            : isRunning
                            ? 'PLAYING'
                            : getDisplayCategory(item, categoryMap, brandByChannelId);
                        return (
                          <button
                            key={`${displayMode}-${item.id}`}
                            type="button"
                            onClick={() => {
                              setBrowseStripIdx(idx);
                              switchChannelKeepStep(
                                item,
                                displayStep,
                                displayMode === 'recent',
                                idx < displayActiveStripIdx ? -1 : 1,
                                displayMode === 'recent' ||
                                  displayMode === 'frequent' ||
                                  displayMode === 'favorite' ||
                                  displayMode === 'category' ||
                                  displayMode === 'all'
                                  ? displayMode
                                  : 'all',
                                displayMode === 'all'
                                  ? getDisplayCategory(item, categoryMap, brandByChannelId)
                                  : displayStripCategory
                              );
                            }}
                            className={`group/strip flex w-36 shrink-0 flex-col gap-1 text-left transition-transform duration-150 ease-out will-change-transform focus:outline-none ${
                              isHighlighted ? 'scale-[1.03]' : 'opacity-85 hover:opacity-100 focus-visible:opacity-100'
                            }`}
                          >
                            <div
                              className={`relative flex h-16 w-full items-center justify-center overflow-hidden rounded-lg bg-[#141418] ${
                                isHighlighted
                                  ? 'ring-2 ring-white'
                                  : isRunning
                                  ? incognito
                                    ? 'ring-2 ring-[#818cf8]'
                                    : 'ring-2 ring-[#e50914]'
                                  : 'ring-1 ring-white/15 group-hover/strip:ring-white/60 group-focus-visible/strip:ring-2 group-focus-visible/strip:ring-white'
                              }`}
                              style={{
                                backgroundImage: `radial-gradient(circle, ${getChannelColor(item.name)}44 0%, #111115 80%)`,
                              }}
                            >
                              {item.logoUrl ? (
                                <img
                                  src={item.logoUrl}
                                  alt=""
                                  loading="lazy"
                                  decoding="async"
                                  referrerPolicy="no-referrer"
                                  className="max-h-[64%] max-w-[70%] object-contain"
                                />
                              ) : (
                                <span className="font-display text-xs font-bold text-white/90">
                                  {getChannelInitials(item.name)}
                                </span>
                              )}
                              {badge && (
                                <span
                                  className={`absolute left-1 top-1 max-w-[90%] truncate rounded px-1.5 py-0.5 text-[8px] font-bold text-white ${
                                    isRunning ? accentClass : 'bg-black/75'
                                  }`}
                                >
                                  {badge}
                                </span>
                              )}
                            </div>
                            <span className={`truncate text-[11px] ${isRunning ? 'font-bold text-white' : 'text-[#d4d4dc]'}`}>
                              {item.name}
                            </span>
                          </button>
                        );
                      })}
                    </div>
                  </div>
                  <div className="flex items-center justify-between px-1.5 text-[11px]">
                    <span className="truncate font-semibold text-[#f5f5f7]">
                      {multiViewMode > 1 ? `Screen ${focusedSlot + 1} · ` : ''}
                      {displayMode === 'recent'
                        ? 'Recent Channels'
                        : displayMode === 'frequent'
                        ? 'Most Frequently Watched'
                        : displayMode === 'favorite'
                        ? 'Favorite Channels'
                        : displayMode === 'category'
                        ? `Category · ${displayStripCategory}`
                        : `All Channels · ${currentEffectiveCategory} (${inCategoryIdx + 1}/${currentCategoryChannels.length})`}
                    </span>
                    <span className="shrink-0 pl-3 text-[10.5px] font-medium text-[#b4b4be] tabular-nums">
                      <span>
                        {displayCursorStripIdx + 1}/{displayStripChannels.length}
                      </span>
                      {showRemoteHints && (
                        <span
                          className="text-white"
                          style={{ opacity: Math.min(100, Math.max(10, remoteHintsOpacity)) / 100 }}
                        >
                          {' · '}
                          {isConfirmStripNav
                            ? '← / → move · OK to play'
                            : displayMode === 'category'
                            ? categoryNames.length > 1
                              ? '← prev cat · → next cat'
                              : '← prev · → next'
                            : displayMode === 'recent'
                            ? '← prev · → next'
                            : '← / → switch'}
                        </span>
                      )}
                    </span>
                  </div>
                </div>
              )}

              {/* Segmented pill bar indicator showing enabled steps */}
              <div className="mt-2.5 flex items-center justify-center">
                <div className="inline-flex items-center gap-0.5 rounded-full border border-white/12 bg-[#101016]/85 p-[3px] backdrop-blur-sm">
                  {enabledSteps.map((stepNum) => {
                    const active = displayStep === stepNum;
                    const modeLabel = stepModeTitle(modeForStep(stepNum));
                    return (
                      <button
                        key={`${stepNum}-${modeLabel}`}
                        type="button"
                        onClick={() => {
                          if (modeForStep(stepNum) === 'category') {
                            setStripCategory(getDisplayCategory(channel, categoryMap, brandByChannelId));
                          }
                          setDownStep(stepNum);
                          setPendingSwitch((prev) => (prev ? { ...prev, step: stepNum } : prev));
                          bumpControlsTimer(false);
                        }}
                        className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-full px-3 py-1 text-[10.5px] transition-all duration-200 ease-out focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white ${
                          active
                            ? `${accentClass} font-bold text-white shadow-sm`
                            : 'font-medium text-white/60 hover:bg-white/8 hover:text-white'
                        }`}
                      >
                        <span
                          className={`text-[10px] font-bold tabular-nums ${
                            active ? 'text-white/90' : 'text-white/40'
                          }`}
                        >
                          {stepNum}
                        </span>
                        <span>{modeLabel}</span>
                      </button>
                    );
                  })}
                </div>
              </div>
              </>
              )}
            </div>
              );
            })()}
          </div>

          {/* Channel Title & Actions Row */}
          <div className="mt-4 flex flex-wrap items-start justify-between gap-4 border-b border-white/10 pb-4">
            <div className="flex min-w-0 items-center gap-3.5">
              <div
                className="flex h-11 w-11 shrink-0 items-center justify-center overflow-hidden rounded-full text-sm font-bold text-white ring-1 ring-white/10"
                style={{ backgroundColor: getChannelColor(channel.name) }}
              >
                {channel.logoUrl ? (
                  <img
                    src={channel.logoUrl}
                    alt=""
                    referrerPolicy="no-referrer"
                    className="h-full w-full bg-[#18181c] object-contain p-1"
                  />
                ) : (
                  getChannelInitials(channel.name)
                )}
              </div>
              <div className="min-w-0">
                <h1 className="font-display truncate text-xl font-bold text-white">{channel.name}</h1>
                <p className="mt-0.5 truncate text-xs text-[#a6a6b2]">
                  {channel.playlistName} · {channel.category}
                  {channel.latencyMs !== null && channel.status === 'working' && (
                    <span className="tabular-nums"> · {channel.latencyMs}ms</span>
                  )}
                  {channel.country && ` · ${channel.country}`}
                </p>
              </div>
            </div>

            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                onClick={() => onToggleFavorite(channel.id)}
                className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg px-3.5 py-2 text-xs font-semibold transition-colors ${
                  isFav
                    ? 'bg-amber-500/20 text-amber-300 hover:bg-amber-500/30'
                    : 'bg-white/10 text-white hover:bg-white/15'
                }`}
              >
                <Star className={`h-3.5 w-3.5 ${isFav ? 'fill-amber-400 text-amber-400' : ''}`} />
                {isFav ? 'Favorited' : 'Favorite'}
              </button>
              {onHideChannel && (
                <button
                  type="button"
                  onClick={() => onHideChannel(channel.id)}
                  title="Hide this channel from Home, Favorites, Search, and watch lists"
                  className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-lg bg-white/10 px-3.5 py-2 text-xs font-medium text-[#d4d4dc] transition-colors hover:bg-red-500/20 hover:text-red-200"
                >
                  <EyeOff className="h-3.5 w-3.5" />
                  Hide channel
                </button>
              )}
            </div>
          </div>

          {/* Real EPG Now & Up Next (rendered ONLY when real guide data matches) */}
          {upcoming.length > 0 && (
            <section className="mt-4 rounded-xl bg-[#141418] p-4 ring-1 ring-white/5">
              <h2 className="text-xs font-semibold uppercase tracking-wider text-[#9b9ba8]">
                Program Schedule
              </h2>
              <div className="mt-3 divide-y divide-white/5">
                {upcoming.map((prog, idx) => {
                  const isNow = idx === 0 && epg && prog.startMs === epg.now.startMs;
                  return (
                    <div key={`${prog.startMs}-${prog.title}`} className="py-2.5 first:pt-0 last:pb-0">
                      <div className="flex flex-wrap items-baseline justify-between gap-2">
                        <p className="text-sm font-medium text-white">
                          {isNow && (
                            <span className={`mr-2 text-[11px] font-semibold uppercase tracking-wide ${incognito ? 'text-indigo-300' : 'text-[#ff525b]'}`}>
                              Now
                            </span>
                          )}
                          {prog.title}
                        </p>
                        <span className="whitespace-nowrap text-xs text-[#a6a6b2] tabular-nums">
                          {formatTimeRange(prog.startMs, prog.stopMs)}
                        </span>
                      </div>
                      {isNow && epg && (
                        <div className="mt-2 h-1 w-full overflow-hidden rounded-full bg-white/10">
                          <div className={`h-full ${accentClass}`} style={{ width: `${epg.progressPct}%` }} />
                        </div>
                      )}
                      {prog.desc && (
                        <p className="mt-1 line-clamp-2 text-xs leading-relaxed text-[#a6a6b2]">{prog.desc}</p>
                      )}
                    </div>
                  );
                })}
              </div>
            </section>
          )}
        </div>
      </div>
    </div>
  );
}
