import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  EmptyNoticeCard,
  ScanProgressBanner,
  TvActionButton,
  TvTextField,
} from './TvControls';
import {
  DELETED_PLAYLIST_RETENTION_DAYS,
  DELETED_PLAYLIST_RETENTION_MS,
  extractPlaylistLinks,
} from '../data/defaultPlaylists';
import type {
  ChannelFailureStat,
  DeletedPlaylistEntry,
  IptvChannel,
  IptvPlaylist,
  PlaylistScope,
  ScanProgress,
} from '../types/iptv';

interface AddFilePayload {
  name: string;
  fileName: string;
  rawText: string;
  epgUrl?: string;
}

interface PlaylistsViewProps {
  scope: PlaylistScope;
  playlists: IptvPlaylist[];
  deletedPlaylists?: DeletedPlaylistEntry[];
  channels: IptvChannel[];
  hiddenChannels?: IptvChannel[];
  channelFailureStats?: Record<string, ChannelFailureStat>;
  favorites: Set<string>;
  scanProgress: ScanProgress;
  onAddUrl: (payload: { name: string; url: string; epgUrl?: string }) => Promise<{ ok: boolean; error?: string; addedCount?: number; skippedCount?: number }>;
  onAddFile: (payload: AddFilePayload) => Promise<{ ok: boolean; error?: string; count?: number }>;
  onAddFiles?: (items: AddFilePayload[]) => Promise<{ ok: boolean; error?: string; count?: number; filesAdded?: number; failedFiles?: string[] }>;
  onUpdatePlaylist: (id: string, patch: { name?: string; url?: string; epgUrl?: string; enabled?: boolean }) => void;
  onDeletePlaylist: (id: string) => void;
  onRestoreDeletedPlaylist?: (id: string) => void;
  onPermanentlyDeletePlaylist?: (id: string) => void;
  onScanPlaylist: (id?: string) => void;
  onCancelScan: () => void;
  onRetestChannel: (channel: IptvChannel) => Promise<void>;
  onWatchChannel: (channel: IptvChannel) => void;
  onToggleFavorite: (channelId: string) => void;
  onHideChannel?: (channelId: string) => void;
  onUnhideChannel?: (channelId: string) => void;
  onResetFailureStat?: (channelId: string) => void;
  onResetDefaults?: () => void;
  profileLabel?: string;
  embeddedInProfile?: boolean;
}

type TopTab = 'channels' | 'playlists';
type ChannelTab = 'all' | 'working' | 'offline' | 'hidden' | 'failures';

export function PlaylistsView({
  scope,
  playlists,
  deletedPlaylists = [],
  channels,
  hiddenChannels = [],
  channelFailureStats = {},
  favorites,
  scanProgress,
  onAddUrl,
  onAddFile,
  onAddFiles,
  onUpdatePlaylist,
  onDeletePlaylist,
  onRestoreDeletedPlaylist,
  onPermanentlyDeletePlaylist,
  onScanPlaylist,
  onCancelScan,
  onRetestChannel,
  onWatchChannel,
  onToggleFavorite,
  onHideChannel,
  onUnhideChannel,
  onResetFailureStat,
  onResetDefaults,
  profileLabel,
  embeddedInProfile = false,
}: PlaylistsViewProps) {
  const incognito = scope === 'incognito';
  const accent: 'red' | 'indigo' = incognito ? 'indigo' : 'red';
  const surfaceBg = incognito ? 'bg-[#13131b]' : 'bg-[#141418]';

  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const addLinkBtnRef = useRef<HTMLButtonElement | null>(null);
  const scanAllBtnRef = useRef<HTMLButtonElement | null>(null);
  const hiddenTabBtnRef = useRef<HTMLButtonElement | null>(null);
  const editBtnRefs = useRef<Record<string, HTMLButtonElement | null>>({});
  const restoreBtnRefs = useRef<Record<string, HTMLButtonElement | null>>({});
  const [pendingFocusKey, setPendingFocusKey] = useState<string | null>(null);
  const [focusTick, setFocusTick] = useState(0);
  const prevScanActiveRef = useRef(scanProgress.active);
  const stopFocusedRef = useRef(false);

  useEffect(() => {
    const wasActive = prevScanActiveRef.current;
    prevScanActiveRef.current = scanProgress.active;
    if (wasActive && !scanProgress.active && stopFocusedRef.current) {
      stopFocusedRef.current = false;
      window.requestAnimationFrame(() => {
        if (scanAllBtnRef.current) scanAllBtnRef.current.focus();
        else addLinkBtnRef.current?.focus();
      });
    }
    if (!scanProgress.active) stopFocusedRef.current = false;
  }, [scanProgress.active]);

  // Default to All Channels tab first
  const [activeTopTab, setActiveTopTab] = useState<TopTab>('channels');
  const [addMode, setAddMode] = useState<'url' | 'file' | null>(null);
  const [newName, setNewName] = useState('');
  const [newUrl, setNewUrl] = useState('');
  const [newEpgUrl, setNewEpgUrl] = useState('');
  const [formMsg, setFormMsg] = useState<{ type: 'error' | 'ok'; text: string } | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const [editingId, setEditingId] = useState<string | null>(null);
  const [editName, setEditName] = useState('');
  const [editUrl, setEditUrl] = useState('');
  const [editEpg, setEditEpg] = useState('');

  const [channelTab, setChannelTab] = useState<ChannelTab>('all');
  const [selectedSubCategory, setSelectedSubCategory] = useState<string>('All');
  const [selectedPlaylistFilter, setSelectedPlaylistFilter] = useState<string>('all');
  const [channelSearch, setChannelSearch] = useState('');
  const [retestingId, setRetestingId] = useState<string | null>(null);

  const scheduleFocus = useCallback((key: string | null) => {
    setPendingFocusKey(key);
    setFocusTick((t) => t + 1);
  }, []);

  useEffect(() => {
    if (focusTick === 0) return;
    const key = pendingFocusKey;
    const id = window.setTimeout(() => {
      if (key === 'add_link') {
        addLinkBtnRef.current?.focus();
      } else if (key === 'hidden_tab') {
        hiddenTabBtnRef.current?.focus();
      } else if (key?.startsWith('edit_')) {
        const target = editBtnRefs.current[key.slice(5)];
        if (target) target.focus();
        else addLinkBtnRef.current?.focus();
      } else if (key?.startsWith('restore_')) {
        const target = restoreBtnRefs.current[key.slice(8)];
        if (target) target.focus();
        else hiddenTabBtnRef.current?.focus();
      } else {
        addLinkBtnRef.current?.focus();
      }
      setPendingFocusKey(null);
    }, 36);
    return () => window.clearTimeout(id);
  }, [focusTick, pendingFocusKey]);

  const detectedLinks = useMemo(
    () => extractPlaylistLinks(newUrl, newName),
    [newUrl, newName]
  );

  const handleSubmitUrl = async (e: React.FormEvent) => {
    e.preventDefault();
    setFormMsg(null);
    setSubmitting(true);
    const res = await onAddUrl({ name: newName, url: newUrl, epgUrl: newEpgUrl });
    setSubmitting(false);
    if (!res.ok) {
      setFormMsg({ type: 'error', text: res.error ?? 'Could not add playlist.' });
      return;
    }
    const addedCount = res.addedCount ?? 1;
    const skippedNote =
      res.skippedCount && res.skippedCount > 0
        ? ` (${res.skippedCount} duplicate skipped)`
        : '';
    setNewName('');
    setNewUrl('');
    setNewEpgUrl('');
    setAddMode(null);
    setFormMsg({
      type: 'ok',
      text: `Added ${addedCount} playlist${addedCount === 1 ? '' : 's'}${skippedNote} and scanning for working channels.`,
    });
    scheduleFocus('add_link');
  };

  const handleFilesChange = async (fileList: FileList | null) => {
    const files = fileList ? Array.from(fileList) : [];
    if (files.length === 0) return;
    setFormMsg(null);
    const validFiles = files.filter((f) => f.size <= 5 * 1024 * 1024);
    const oversizedCount = files.length - validFiles.length;
    if (validFiles.length === 0) {
      setFormMsg({ type: 'error', text: 'Each playlist file must be smaller than 5 MB.' });
      if (fileInputRef.current) fileInputRef.current.value = '';
      return;
    }
    setSubmitting(true);
    try {
      const payloads: AddFilePayload[] = await Promise.all(
        validFiles.map(async (file) => ({
          name: newName,
          fileName: file.name,
          rawText: await file.text(),
          epgUrl: newEpgUrl,
        }))
      );

      if (onAddFiles) {
        const res = await onAddFiles(payloads);
        if (!res.ok) {
          setFormMsg({ type: 'error', text: res.error ?? 'Could not import selected files.' });
        } else {
          const filesAdded = res.filesAdded ?? payloads.length;
          const totalFailed = oversizedCount + (res.failedFiles?.length ?? 0);
          const skippedText = totalFailed > 0 ? ` (${totalFailed} skipped)` : '';
          setNewName('');
          setNewEpgUrl('');
          setAddMode(null);
          setFormMsg({
            type: 'ok',
            text: `Imported ${res.count ?? 0} channels from ${filesAdded} file${filesAdded === 1 ? '' : 's'}${skippedText}. Scanning streams now.`,
          });
          scheduleFocus('add_link');
        }
      } else {
        let totalChannels = 0;
        let addedFiles = 0;
        for (const p of payloads) {
          const res = await onAddFile({
            ...p,
            name: p.name.trim() || p.fileName.replace(/\.(m3u8?|txt)$/i, ''),
          });
          if (res.ok) {
            addedFiles++;
            totalChannels += res.count ?? 0;
          }
        }
        if (addedFiles === 0) {
          setFormMsg({ type: 'error', text: 'No valid IPTV stream URLs found in selected files.' });
        } else {
          setNewName('');
          setNewEpgUrl('');
          setAddMode(null);
          setFormMsg({
            type: 'ok',
            text: `Imported ${totalChannels} channels from ${addedFiles} file${addedFiles === 1 ? '' : 's'}. Scanning streams now.`,
          });
          scheduleFocus('add_link');
        }
      }
    } catch {
      setFormMsg({ type: 'error', text: 'Failed to read selected file(s).' });
    } finally {
      setSubmitting(false);
      if (fileInputRef.current) fileInputRef.current.value = '';
    }
  };

  const startEdit = (pl: IptvPlaylist) => {
    setEditingId(pl.id);
    setEditName(pl.name);
    setEditUrl(pl.url);
    setEditEpg(pl.epgUrl ?? '');
  };

  const saveEdit = (pl: IptvPlaylist) => {
    onUpdatePlaylist(pl.id, {
      name: editName,
      url: pl.sourceType === 'url' ? editUrl : pl.url,
      epgUrl: editEpg,
    });
    setEditingId(null);
    scheduleFocus(`edit_${pl.id}`);
  };

  const hiddenIdSet = useMemo(() => new Set(hiddenChannels.map((c) => c.id)), [hiddenChannels]);

  const allCombinedChannels = useMemo(() => {
    const map = new Map<string, IptvChannel>();
    for (const c of channels) map.set(c.id, c);
    for (const c of hiddenChannels) {
      if (!map.has(c.id)) map.set(c.id, c);
    }
    return Array.from(map.values());
  }, [channels, hiddenChannels]);

  const scopedBase = useMemo(() => {
    if (selectedPlaylistFilter === 'all') return channels;
    return channels.filter((c) => c.playlistId === selectedPlaylistFilter);
  }, [channels, selectedPlaylistFilter]);

  const workingScoped = useMemo(
    () => scopedBase.filter((c) => c.status === 'working'),
    [scopedBase]
  );

  const nonWorkingScoped = useMemo(
    () => scopedBase.filter((c) => c.status !== 'working'),
    [scopedBase]
  );

  const hiddenScoped = useMemo(() => {
    if (selectedPlaylistFilter === 'all') return hiddenChannels;
    return hiddenChannels.filter((c) => c.playlistId === selectedPlaylistFilter);
  }, [hiddenChannels, selectedPlaylistFilter]);

  const combinedScoped = useMemo(() => {
    if (selectedPlaylistFilter === 'all') return allCombinedChannels;
    return allCombinedChannels.filter((c) => c.playlistId === selectedPlaylistFilter);
  }, [allCombinedChannels, selectedPlaylistFilter]);

  // 5th sub-tab: working channels with 2+ live playback failures, sorted by most fails descending
  const recentFailuresScoped = useMemo(() => {
    return workingScoped
      .filter((c) => (channelFailureStats[c.id]?.count ?? 0) >= 2)
      .sort((a, b) => {
        const sa = channelFailureStats[a.id];
        const sb = channelFailureStats[b.id];
        const countDiff = (sb?.count ?? 0) - (sa?.count ?? 0);
        if (countDiff !== 0) return countDiff;
        return (sb?.lastFailedAt ?? 0) - (sa?.lastFailedAt ?? 0);
      });
  }, [workingScoped, channelFailureStats]);

  const subTabChannels = useMemo(() => {
    switch (channelTab) {
      case 'working':
        return workingScoped;
      case 'offline':
        return nonWorkingScoped;
      case 'hidden':
        return hiddenScoped;
      case 'failures':
        return recentFailuresScoped;
      default:
        return combinedScoped;
    }
  }, [channelTab, combinedScoped, hiddenScoped, nonWorkingScoped, recentFailuresScoped, workingScoped]);

  const subTabCategories = useMemo(() => {
    const counts = new Map<string, number>();
    for (const ch of subTabChannels) {
      const cat = (ch.category || '').trim() || 'Other';
      counts.set(cat, (counts.get(cat) ?? 0) + 1);
    }
    return Array.from(counts.entries()).sort((a, b) => {
      if (b[1] !== a[1]) return b[1] - a[1];
      return a[0].localeCompare(b[0]);
    });
  }, [subTabChannels]);

  const effectiveSubCategory =
    selectedSubCategory === 'All' || subTabCategories.some(([name]) => name === selectedSubCategory)
      ? selectedSubCategory
      : 'All';

  const trimmedChannelSearch = channelSearch.trim().toLowerCase();

  const filteredChannels = useMemo(() => {
    if (trimmedChannelSearch) {
      return combinedScoped.filter(
        (c) =>
          c.name.toLowerCase().includes(trimmedChannelSearch) ||
          c.category.toLowerCase().includes(trimmedChannelSearch) ||
          c.playlistName.toLowerCase().includes(trimmedChannelSearch) ||
          (c.statusReason?.toLowerCase().includes(trimmedChannelSearch) ?? false)
      );
    }
    if (effectiveSubCategory === 'All') return subTabChannels;
    return subTabChannels.filter((c) => ((c.category || '').trim() || 'Other') === effectiveSubCategory);
  }, [combinedScoped, effectiveSubCategory, subTabChannels, trimmedChannelSearch]);

  const enabledTotalCount = useMemo(() => {
    const enabledIds = new Set(playlists.filter((p) => p.enabled).map((p) => p.id));
    return channels.filter((c) => enabledIds.has(c.playlistId)).length;
  }, [channels, playlists]);

  const dynamicScanLabel =
    enabledTotalCount > 0 ? `Scan ${Math.min(500, enabledTotalCount)}` : 'Scan All';

  const handleRetest = async (ch: IptvChannel) => {
    setRetestingId(ch.id);
    await onRetestChannel(ch);
    setRetestingId(null);
  };

  const nowMs = Date.now();

  return (
    <div className={`space-y-3 pl-6 pr-7 pb-7 ${embeddedInProfile ? 'pt-2' : 'pt-[18px]'}`}>
      {/* Header + Tier 1 Connected Open-Border Tabs (All Channels default | Playlists) */}
      <div>
        <div className="mb-3 flex flex-wrap items-end justify-between gap-3">
          <div>
            <h1 className="font-display text-[22px] font-bold tracking-tight text-[#f5f5f7]">
              {incognito ? `${profileLabel || 'Profile 2'} Playlists` : 'Playlists & Channels'}
            </h1>
            <p className="mt-0.5 text-xs text-[#b4b4be]">
              {incognito
                ? `M3U links & channels here stay isolated inside ${profileLabel || 'Profile 2'}.`
                : 'Browse channels by status & category, review frequent failures, or manage playlists.'}
            </p>
          </div>
        </div>

        {/* Tier 1: Connected Open-Bottom Tabs (seamlessly open into the panel below) */}
        <div
          role="tablist"
          aria-label="Playlists sections"
          className="relative z-10 flex items-end gap-1.5"
        >
          {(
            [
              {
                id: 'channels' as const,
                label: 'All Channels',
                count: `${allCombinedChannels.length}`,
              },
              {
                id: 'playlists' as const,
                label: 'Playlists',
                count:
                  deletedPlaylists.length > 0
                    ? `${playlists.length} · ${deletedPlaylists.length} deleted`
                    : `${playlists.length}`,
              },
            ]
          ).map((tab) => {
            const selected = activeTopTab === tab.id;
            return (
              <button
                key={tab.id}
                type="button"
                role="tab"
                aria-selected={selected}
                onClick={() => setActiveTopTab(tab.id)}
                className={`relative inline-flex shrink-0 items-center gap-2 whitespace-nowrap rounded-t-xl px-5 py-2.5 text-[13.5px] outline-none transition-colors duration-150 focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-white/80 ${
                  selected
                    ? incognito
                      ? 'z-20 -mb-px border-x border-t border-white/12 bg-[#101018] pb-[11px] font-bold text-white'
                      : 'z-20 -mb-px border-x border-t border-white/12 bg-[#111116] pb-[11px] font-bold text-white'
                    : 'mb-1 border-x border-t border-transparent bg-transparent font-medium text-[#9e9eaa] hover:bg-white/[0.04] hover:text-white'
                }`}
              >
                {selected && (
                  <>
                    <span
                      aria-hidden="true"
                      className={`pointer-events-none absolute inset-x-0 top-0 h-[2.5px] rounded-t-xl ${
                        incognito ? 'bg-[#818cf8]' : 'bg-[#e50914]'
                      }`}
                    />
                    <span
                      aria-hidden="true"
                      className={`pointer-events-none absolute inset-x-0 -bottom-[2px] h-[3px] ${
                        incognito ? 'bg-[#101018]' : 'bg-[#111116]'
                      }`}
                    />
                  </>
                )}
                <span>{tab.label}</span>
                <span
                  className={`text-xs tabular-nums ${
                    selected ? 'text-white/75' : 'text-[#7f7f8d]'
                  }`}
                >
                  {tab.count}
                </span>
              </button>
            );
          })}
        </div>

        {/* Connected Outer Tab Panel */}
        <div
          className={`space-y-3 rounded-b-xl rounded-tr-xl border border-white/12 p-4 ${
            activeTopTab === 'channels' ? 'rounded-tl-none' : 'rounded-tl-xl'
          } ${incognito ? 'bg-[#101018]' : 'bg-[#111116]'}`}
        >
          {scanProgress.active && (
            <ScanProgressBanner
              label={scanProgress.label}
              checked={scanProgress.checked}
              total={scanProgress.total}
              accent={accent}
              onCancel={() => {
                stopFocusedRef.current = true;
                onCancelScan();
              }}
              onCancelFocusChange={(f) => {
                stopFocusedRef.current = f;
              }}
            />
          )}

          {activeTopTab === 'playlists' ? (
            <div className="space-y-3">
              {/* Action Toolbar right below the top tabs inside Playlists */}
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-white/8 pb-3">
                <div className="flex flex-wrap items-center gap-2">
                  <TvActionButton
                    ref={addLinkBtnRef}
                    label="Add Link"
                    primary
                    accent={accent}
                    onClick={() => {
                      setAddMode(addMode === 'url' ? null : 'url');
                      setFormMsg(null);
                    }}
                  />
                  <TvActionButton
                    label="Import Files"
                    onClick={() => {
                      setAddMode(addMode === 'file' ? null : 'file');
                      setFormMsg(null);
                    }}
                  />
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  {scanProgress.active ? (
                    <TvActionButton
                      label="Stop"
                      onClick={() => {
                        stopFocusedRef.current = true;
                        onCancelScan();
                      }}
                      onFocus={() => {
                        stopFocusedRef.current = true;
                      }}
                    />
                  ) : (
                    <TvActionButton
                      ref={scanAllBtnRef}
                      label={dynamicScanLabel}
                      onClick={() => onScanPlaylist()}
                    />
                  )}
                  {!incognito && onResetDefaults && (
                    <TvActionButton label="Reset Defaults" onClick={onResetDefaults} />
                  )}
                </div>
              </div>

              {formMsg && (
                <div
                  className={`rounded-lg px-4 py-2.5 text-xs font-medium ${
                    formMsg.type === 'error'
                      ? 'border border-red-500/30 bg-red-500/15 text-red-200'
                      : 'border border-emerald-500/30 bg-emerald-500/15 text-emerald-200'
                  }`}
                >
                  {formMsg.text}
                </div>
              )}

          {addMode === 'url' && (
            <form
              onSubmit={handleSubmitUrl}
              className={`space-y-2.5 rounded-xl border border-white/10 ${surfaceBg} p-4`}
            >
              <div className="flex flex-wrap items-center justify-between gap-2">
                <p className="text-sm font-semibold text-[#f5f5f7]">Add M3U Playlist Links</p>
                {newUrl.trim() && (
                  <span
                    className={`text-[11px] font-medium tabular-nums ${
                      detectedLinks.length > 0 ? 'text-emerald-300' : 'text-amber-300'
                    }`}
                  >
                    {detectedLinks.length > 0
                      ? `Detected ${detectedLinks.length} link${detectedLinks.length === 1 ? '' : 's'}`
                      : 'No valid http/https links detected yet'}
                  </span>
                )}
              </div>
              <div className="grid grid-cols-1 gap-2.5 md:grid-cols-2">
                <TvTextField
                  value={newName}
                  onValueChange={setNewName}
                  placeholder="Playlist name (optional)"
                  accent={accent}
                  className="w-full"
                />
                <TvTextField
                  value={newEpgUrl}
                  onValueChange={setNewEpgUrl}
                  placeholder="EPG XML URL (optional)"
                  type="url"
                  accent={accent}
                  className="w-full"
                />
              </div>
              <TvTextField
                value={newUrl}
                onValueChange={setNewUrl}
                placeholder={'Paste 1 or more M3U links (one per line, space, or comma)\nhttps://.../playlist1.m3u\nhttps://.../playlist2.m3u'}
                multiline
                rows={3}
                accent={accent}
                className="w-full"
              />
              <div className="flex flex-wrap items-center gap-2 pt-0.5">
                <TvActionButton
                  type="submit"
                  label={
                    submitting
                      ? 'Adding...'
                      : detectedLinks.length > 1
                      ? `Save & Scan (${detectedLinks.length})`
                      : 'Save & Scan'
                  }
                  primary
                  accent={accent}
                  disabled={submitting || detectedLinks.length === 0}
                />
                <TvActionButton
                  label="Cancel"
                  onClick={() => {
                    setAddMode(null);
                    scheduleFocus('add_link');
                  }}
                />
              </div>
            </form>
          )}

          {addMode === 'file' && (
            <div className={`space-y-2.5 rounded-xl border border-white/10 ${surfaceBg} p-4`}>
              <p className="text-sm font-semibold text-[#f5f5f7]">Import Local M3U Files</p>
              <div className="grid grid-cols-1 gap-2.5 md:grid-cols-2">
                <TvTextField
                  value={newName}
                  onValueChange={setNewName}
                  placeholder="Display name prefix (optional)"
                  accent={accent}
                  className="w-full"
                />
                <TvTextField
                  value={newEpgUrl}
                  onValueChange={setNewEpgUrl}
                  placeholder="EPG XML URL (optional)"
                  type="url"
                  accent={accent}
                  className="w-full"
                />
              </div>
              <div className="flex flex-wrap items-center gap-3 pt-0.5">
                <input
                  ref={fileInputRef}
                  type="file"
                  multiple
                  accept=".m3u,.m3u8,.txt"
                  onChange={(e) => void handleFilesChange(e.target.files)}
                  className="hidden"
                />
                <TvActionButton
                  label={submitting ? 'Importing...' : 'Choose .m3u / .m3u8 Files'}
                  primary
                  accent={accent}
                  disabled={submitting}
                  onClick={() => fileInputRef.current?.click()}
                />
                <TvActionButton
                  label="Cancel"
                  onClick={() => {
                    setAddMode(null);
                    scheduleFocus('add_link');
                  }}
                />
                <span className="text-[11px] text-[#b4b4be]">
                  Select 1 or more files · Max 5 MB &amp; 3,000 channels per file
                </span>
              </div>
            </div>
          )}

          {playlists.length === 0 ? (
            <EmptyNoticeCard
              title="No active playlists"
              message="Add an M3U link, import a local .m3u / .m3u8 file, or restore a playlist from Recently Deleted below."
              accent={accent}
            />
          ) : (
            <div className="space-y-3">
              {playlists.map((pl) => {
                const isEditing = editingId === pl.id;
                const plScanLabel =
                  pl.channelCount <= 0
                    ? 'Scan'
                    : pl.channelCount <= 500
                    ? `Scan ${pl.channelCount}`
                    : 'Scan 500';
                return (
                  <div
                    key={pl.id}
                    className={`rounded-xl border border-white/6 ${surfaceBg} p-3.5`}
                  >
                    {isEditing ? (
                      <div className="space-y-2">
                        <TvTextField
                          value={editName}
                          onValueChange={setEditName}
                          placeholder="Playlist name"
                          accent={accent}
                          className="w-full"
                        />
                        {pl.sourceType === 'url' && (
                          <TvTextField
                            value={editUrl}
                            onValueChange={setEditUrl}
                            placeholder="M3U URL"
                            type="url"
                            accent={accent}
                            className="w-full"
                          />
                        )}
                        <TvTextField
                          value={editEpg}
                          onValueChange={setEditEpg}
                          placeholder="EPG URL (optional)"
                          type="url"
                          accent={accent}
                          className="w-full"
                        />
                        <div className="flex items-center gap-2 pt-1">
                          <TvActionButton
                            label="Save"
                            primary
                            accent={accent}
                            onClick={() => saveEdit(pl)}
                          />
                          <TvActionButton
                            label="Cancel"
                            onClick={() => {
                              setEditingId(null);
                              scheduleFocus(`edit_${pl.id}`);
                            }}
                          />
                        </div>
                      </div>
                    ) : (
                      <div className="flex flex-wrap items-center justify-between gap-3">
                        <div className="min-w-0 flex-1 pr-3">
                          <p className="truncate text-[15px] font-semibold text-[#f5f5f7]">
                            {pl.name} · {pl.sourceType === 'file' ? 'File' : 'URL'}
                            {!pl.enabled && ' · Disabled'}
                          </p>
                          <p className="truncate text-[11px] text-[#b4b4be]">
                            {pl.sourceType === 'file' ? pl.fileName : pl.url}
                          </p>
                          <p className="mt-0.5 text-[11px] text-[#c8c8d2] tabular-nums">
                            {pl.workingCount} working · {pl.offlineCount} offline
                            {pl.restrictedCount > 0 && ` · ${pl.restrictedCount} LAN`} · {pl.channelCount} total
                            {(pl.epgUrl || pl.detectedEpgUrls.length > 0) && ' · EPG linked'}
                          </p>
                          {pl.lastError && (
                            <p className="mt-0.5 text-[11px] text-red-300">{pl.lastError}</p>
                          )}
                        </div>

                        <div className="flex flex-wrap items-center gap-1.5">
                          <TvActionButton
                            label={pl.enabled ? 'On' : 'Off'}
                            compact
                            primary={pl.enabled}
                            accent={accent}
                            onClick={() => onUpdatePlaylist(pl.id, { enabled: !pl.enabled })}
                          />
                          {pl.sourceType === 'url' && (
                            <TvActionButton
                              label={plScanLabel}
                              compact
                              onClick={() => onScanPlaylist(pl.id)}
                            />
                          )}
                          <TvActionButton
                            ref={(el) => {
                              editBtnRefs.current[pl.id] = el;
                            }}
                            label="Edit"
                            compact
                            onClick={() => startEdit(pl)}
                          />
                          <TvActionButton
                            label="Delete"
                            compact
                            onClick={() => {
                              const idx = playlists.findIndex((p) => p.id === pl.id);
                              const neighbor = playlists[idx + 1] ?? playlists[idx - 1];
                              onDeletePlaylist(pl.id);
                              scheduleFocus(neighbor ? `edit_${neighbor.id}` : 'add_link');
                            }}
                          />
                        </div>
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          )}

          {/* Recently Deleted (7 days undo bin) */}
          {deletedPlaylists.length > 0 && (
            <section className="space-y-2.5 pt-3">
              <div>
                <h2 className="font-display text-base font-bold text-[#f5f5f7]">
                  Recently Deleted ({deletedPlaylists.length})
                </h2>
                <p className="text-[11.5px] text-[#b4b4be]">
                  Kept inactive for {DELETED_PLAYLIST_RETENTION_DAYS} days before automatic removal. Restore or delete permanently.
                </p>
              </div>
              <div className="space-y-2">
                {deletedPlaylists.map((entry) => {
                  const pl = entry.playlist;
                  const remainingMs = Math.max(0, entry.deletedAt + DELETED_PLAYLIST_RETENTION_MS - nowMs);
                  const daysLeft = Math.max(0, Math.ceil(remainingMs / 86_400_000));
                  return (
                    <div
                      key={pl.id}
                      className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-amber-500/25 bg-[#1a1416] p-3.5"
                    >
                      <div className="min-w-0 flex-1 pr-3">
                        <div className="flex items-center gap-2">
                          <p className="truncate text-sm font-semibold text-[#f5f5f7]">{pl.name}</p>
                          <span className="shrink-0 rounded bg-amber-500/20 px-1.5 py-0.5 text-[10px] font-bold text-amber-300">
                            {daysLeft <= 0 ? 'Expires today' : `${daysLeft} day${daysLeft === 1 ? '' : 's'} left`}
                          </span>
                        </div>
                        <p className="truncate text-[11px] text-[#b4b4be]">
                          {entry.channels.length} channel{entry.channels.length === 1 ? '' : 's'} ·{' '}
                          {pl.sourceType === 'file' ? pl.fileName : pl.url}
                        </p>
                      </div>
                      <div className="flex shrink-0 items-center gap-1.5">
                        {onRestoreDeletedPlaylist && (
                          <TvActionButton
                            label="Restore"
                            compact
                            primary
                            onClick={() => onRestoreDeletedPlaylist(pl.id)}
                          />
                        )}
                        {onPermanentlyDeletePlaylist && (
                          <TvActionButton
                            label="Delete Permanently"
                            compact
                            onClick={() => onPermanentlyDeletePlaylist(pl.id)}
                          />
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            </section>
          )}
        </div>
      ) : (
        /* TAB 1: ALL CHANNELS (5 status sub-tabs + per-tab category strip) */
        <section className="space-y-2.5">
          <div className="flex flex-wrap items-center gap-2">
            <TvTextField
              value={channelSearch}
              onValueChange={setChannelSearch}
              placeholder="Search all channels (working, offline, hidden, failures)..."
              type="search"
              ariaLabel="Search all channels in playlists"
              accent={accent}
              className="min-w-[220px] flex-1"
            />
            {channelSearch && (
              <TvActionButton label="Clear" onClick={() => setChannelSearch('')} />
            )}
            <select
              value={selectedPlaylistFilter}
              onChange={(e) => setSelectedPlaylistFilter(e.target.value)}
              aria-label="Filter by playlist"
              className="rounded-lg border border-white/15 bg-[#101016] px-3 py-2 text-xs text-white outline-none focus-visible:border-white"
            >
              <option value="all">All playlists</option>
              {playlists.map((pl) => (
                <option key={pl.id} value={pl.id}>
                  {pl.name}
                </option>
              ))}
            </select>
          </div>

          {trimmedChannelSearch && (
            <p className="text-[11px] text-[#b4b4be] tabular-nums">
              Searching all channels · {filteredChannels.length} found
            </p>
          )}

          {/* Tier 2: Connected Open-Border Status Sub-Tabs opening into Category & Channel List */}
          <div>
            <div
              role="tablist"
              aria-label="Channel status filters"
              className="tv-row-scroll relative z-10 flex items-end gap-1 overflow-x-auto"
            >
              {(
                [
                  { id: 'all', label: 'All', count: combinedScoped.length, edge: incognito ? 'bg-[#818cf8]' : 'bg-[#e50914]' },
                  { id: 'working', label: 'Working', count: workingScoped.length, edge: 'bg-[#10b981]' },
                  { id: 'offline', label: 'Not Working', count: nonWorkingScoped.length, edge: 'bg-[#f43f5e]' },
                  { id: 'hidden', label: 'Hidden', count: hiddenScoped.length, edge: 'bg-[#94a3b8]' },
                  { id: 'failures', label: 'Recent Failures', count: recentFailuresScoped.length, edge: 'bg-[#f59e0b]' },
                ] as const
              ).map((tab) => {
                const selected = !trimmedChannelSearch && channelTab === tab.id;
                return (
                  <button
                    key={tab.id}
                    ref={tab.id === 'hidden' ? hiddenTabBtnRef : undefined}
                    type="button"
                    role="tab"
                    aria-selected={selected}
                    onClick={() => {
                      setChannelSearch('');
                      setChannelTab(tab.id);
                      setSelectedSubCategory('All');
                    }}
                    className={`relative inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-t-lg px-3.5 py-2 text-xs outline-none transition-colors duration-150 focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-white/80 ${
                      selected
                        ? incognito
                          ? 'z-20 -mb-px border-x border-t border-white/10 bg-[#090912] pb-[9px] font-bold text-white'
                          : 'z-20 -mb-px border-x border-t border-white/10 bg-[#0b0b10] pb-[9px] font-bold text-white'
                        : 'mb-0.5 border-x border-t border-transparent bg-transparent font-medium text-[#9e9eaa] hover:bg-white/[0.04] hover:text-white'
                    }`}
                  >
                    {selected && (
                      <>
                        <span
                          aria-hidden="true"
                          className={`pointer-events-none absolute inset-x-0 top-0 h-[2px] rounded-t-lg ${tab.edge}`}
                        />
                        <span
                          aria-hidden="true"
                          className={`pointer-events-none absolute inset-x-0 -bottom-[2px] h-[3px] ${
                            incognito ? 'bg-[#090912]' : 'bg-[#0b0b10]'
                          }`}
                        />
                      </>
                    )}
                    <span>{tab.label}</span>
                    <span
                      className={`text-[11px] tabular-nums ${
                        selected ? 'text-white/75' : 'text-white/40'
                      }`}
                    >
                      {tab.count}
                    </span>
                  </button>
                );
              })}
            </div>

            {/* Connected Sub-Panel for Category Row + Channel List */}
            <div
              className={`space-y-3 rounded-b-xl rounded-tr-xl border border-white/10 p-3.5 ${
                !trimmedChannelSearch && channelTab === 'all' ? 'rounded-tl-none' : 'rounded-tl-xl'
              } ${incognito ? 'bg-[#090912]' : 'bg-[#0b0b10]'}`}
            >
              {/* Tier 3: Quiet Labeled Category Row */}
              {!trimmedChannelSearch && subTabCategories.length > 0 && (
                <div className="border-b border-white/6 pb-2.5">
                  <div className="flex items-center gap-2.5">
                    <span className="shrink-0 text-[11px] font-medium text-[#9e9eae]">Category</span>
                    <div className="tv-row-scroll flex min-w-0 flex-1 items-center gap-1.5 overflow-x-auto pb-0.5">
                      <button
                        type="button"
                        onClick={() => setSelectedSubCategory('All')}
                        className={`inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-[7px] border px-2.5 py-1 text-[11px] outline-none transition-colors focus-visible:border-white focus-visible:bg-[#f5f5f8] focus-visible:text-[#0e0e12] ${
                          effectiveSubCategory === 'All'
                            ? incognito
                              ? 'border-[#818cf8]/75 bg-[#818cf8]/18 font-semibold text-white'
                              : 'border-[#e50914]/75 bg-[#e50914]/18 font-semibold text-white'
                            : 'border-white/10 bg-[#15151c] font-normal text-white/75 hover:border-white/25 hover:text-white'
                        }`}
                      >
                        <span>All Categories</span>
                        <span className="text-[10.5px] text-[#b4b4be] tabular-nums">
                          {subTabChannels.length}
                        </span>
                      </button>
                      {subTabCategories.map(([catName, count]) => {
                        const selected = effectiveSubCategory === catName;
                        return (
                          <button
                            key={`${channelTab}_${catName}`}
                            type="button"
                            onClick={() => setSelectedSubCategory(catName)}
                            className={`inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-[7px] border px-2.5 py-1 text-[11px] outline-none transition-colors focus-visible:border-white focus-visible:bg-[#f5f5f8] focus-visible:text-[#0e0e12] ${
                              selected
                                ? incognito
                                  ? 'border-[#818cf8]/75 bg-[#818cf8]/18 font-semibold text-white'
                                  : 'border-[#e50914]/75 bg-[#e50914]/18 font-semibold text-white'
                                : 'border-white/10 bg-[#15151c] font-normal text-white/75 hover:border-white/25 hover:text-white'
                            }`}
                          >
                            <span>{catName}</span>
                            <span className="text-[10.5px] text-[#b4b4be] tabular-nums">{count}</span>
                          </button>
                        );
                      })}
                    </div>
                  </div>
                </div>
              )}

              {filteredChannels.length === 0 ? (
                <p className="py-4 text-xs text-[#b4b4be]">
              {trimmedChannelSearch
                ? `No channels matched "${channelSearch}".`
                : channelTab === 'failures'
                ? 'No working channels have 2+ live playback failures yet.'
                : channelTab === 'hidden'
                ? 'No hidden channels right now. Channels you hide appear here newest-first for easy undo.'
                : 'No channels in this list yet.'}
            </p>
          ) : (
            <div className="space-y-2">
              {filteredChannels.slice(0, 150).map((ch, idx) => {
                const isFav = favorites.has(ch.id);
                const isHidden = hiddenIdSet.has(ch.id);
                const failStat = channelFailureStats[ch.id];
                const statusLabel = isHidden
                  ? 'HIDDEN'
                  : ch.status === 'working'
                  ? 'LIVE'
                  : ch.status === 'restricted'
                  ? 'LAN'
                  : 'OFFLINE';
                const statusBg = isHidden
                  ? 'bg-amber-600/90'
                  : ch.status === 'working'
                  ? 'bg-emerald-600/90'
                  : ch.status === 'restricted'
                  ? 'bg-sky-600/85'
                  : 'bg-gray-600/85';
                return (
                  <div
                    key={ch.id}
                    className={`flex items-center justify-between gap-3 rounded-lg ${surfaceBg} px-3 py-2.5`}
                  >
                    <div className="min-w-0 flex-1 pr-2.5">
                      <div className="flex items-center gap-2">
                        <p className="truncate text-[13px] font-medium text-[#f5f5f7]">{ch.name}</p>
                        <span
                          className={`shrink-0 rounded px-1.5 py-0.5 text-[9px] font-bold text-white ${statusBg}`}
                        >
                          {statusLabel}
                        </span>
                        {failStat && failStat.count >= 2 && !isHidden && (
                          <span className="shrink-0 rounded bg-amber-700/80 px-1.5 py-0.5 text-[9px] font-bold text-amber-100">
                            {failStat.count}× failed
                          </span>
                        )}
                      </div>
                      <p className="truncate text-[11px] text-[#b4b4be]">
                        {ch.playlistName} · {ch.category}
                        {ch.statusReason && ` · ${ch.statusReason}`}
                        {ch.latencyMs !== null && ` · ${ch.latencyMs}ms`}
                      </p>
                    </div>

                    <div className="flex shrink-0 items-center gap-1.5">
                      {isHidden && onUnhideChannel ? (
                        <>
                          <TvActionButton
                            ref={(el) => {
                              restoreBtnRefs.current[ch.id] = el;
                            }}
                            label="Restore"
                            compact
                            primary
                            accent={accent}
                            onClick={() => {
                              const neighbor = filteredChannels[idx + 1] ?? filteredChannels[idx - 1];
                              onUnhideChannel(ch.id);
                              scheduleFocus(neighbor ? `restore_${neighbor.id}` : 'hidden_tab');
                            }}
                          />
                          <TvActionButton
                            label="Play"
                            compact
                            onClick={() => onWatchChannel(ch)}
                          />
                        </>
                      ) : channelTab === 'failures' ? (
                        <>
                          <TvActionButton
                            label="Play"
                            compact
                            primary
                            accent={accent}
                            onClick={() => onWatchChannel(ch)}
                          />
                          <TvActionButton
                            label={retestingId === ch.id ? '...' : 'Retest'}
                            compact
                            disabled={retestingId === ch.id}
                            onClick={() => void handleRetest(ch)}
                          />
                          {onHideChannel && (
                            <TvActionButton
                              label="Hide"
                              compact
                              onClick={() => onHideChannel(ch.id)}
                            />
                          )}
                          {onResetFailureStat && (
                            <TvActionButton
                              label="Reset"
                              compact
                              onClick={() => onResetFailureStat(ch.id)}
                            />
                          )}
                        </>
                      ) : (
                        <>
                          <TvActionButton
                            label={isFav ? '★' : '☆'}
                            compact
                            onClick={() => onToggleFavorite(ch.id)}
                            title={isFav ? 'Remove favorite' : 'Star channel'}
                          />
                          <TvActionButton
                            label={retestingId === ch.id ? '...' : 'Retest'}
                            compact
                            disabled={retestingId === ch.id}
                            onClick={() => void handleRetest(ch)}
                          />
                          {onHideChannel && (
                            <TvActionButton
                              label="Hide"
                              compact
                              onClick={() => onHideChannel(ch.id)}
                            />
                          )}
                          <TvActionButton
                            label="Play"
                            compact
                            primary={ch.status === 'working'}
                            accent={accent}
                            onClick={() => onWatchChannel(ch)}
                          />
                        </>
                      )}
                    </div>
                  </div>
                );
              })}
              {filteredChannels.length > 150 && (
                <p className="py-2 text-center text-xs text-[#b4b4be]">
                  Showing first 150 of {filteredChannels.length} channels. Refine your search or pick a category.
                </p>
              )}
            </div>
              )}
            </div>
          </div>
        </section>
      )}
        </div>
      </div>
    </div>
  );
}
