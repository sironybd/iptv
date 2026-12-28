import { useEffect, useRef, useState, type KeyboardEvent } from 'react';
import { TvActionButton } from './TvControls';

export const FIXED_BACKUP_FILE_NAME = 'iptv-data-backup.json';

export interface PreviewBackupFolder {
  id: string;
  label: string;
  path: string;
  subtitle: string;
  survivesUninstall: boolean;
  kind: 'downloads' | 'documents' | 'directory' | 'app';
}

export interface PreviewBackupFileEntry {
  id: string;
  name: string;
  locationLabel: string;
  sizeBytes: number;
  modifiedAt: number;
  survivesUninstall: boolean;
  json?: string;
}

export const DEFAULT_BACKUP_FOLDERS: PreviewBackupFolder[] = [
  {
    id: 'ms_downloads',
    label: 'Downloads (Default)',
    path: '/storage/emulated/0/Download',
    subtitle: 'Survives app uninstall · No file manager needed',
    survivesUninstall: true,
    kind: 'downloads',
  },
  {
    id: 'ms_downloads_sub',
    label: 'Downloads / IPTV-Backups',
    path: '/storage/emulated/0/Download/IPTV-Backups',
    subtitle: 'Dedicated folder inside Downloads · Survives uninstall',
    survivesUninstall: true,
    kind: 'downloads',
  },
  {
    id: 'ms_documents',
    label: 'Documents',
    path: '/storage/emulated/0/Documents',
    subtitle: 'Survives app uninstall',
    survivesUninstall: true,
    kind: 'documents',
  },
  {
    id: 'ms_documents_sub',
    label: 'Documents / IPTV-Backups',
    path: '/storage/emulated/0/Documents/IPTV-Backups',
    subtitle: 'Dedicated folder inside Documents · Survives uninstall',
    survivesUninstall: true,
    kind: 'documents',
  },
  {
    id: 'app_private',
    label: 'App Private Storage',
    path: '/Android/data/com.sirony.iptv/files/backups',
    subtitle: 'Cleared if you uninstall IPTV',
    survivesUninstall: false,
    kind: 'app',
  },
];

export function formatBackupSize(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 KB';
  if (bytes < 1024) return `${bytes} B`;
  const kb = bytes / 1024;
  if (kb < 1024) return `${kb.toFixed(kb >= 100 ? 0 : 1)} KB`;
  return `${(kb / 1024).toFixed(1)} MB`;
}

export function formatBackupDate(ts: number): string {
  if (!Number.isFinite(ts) || ts <= 0) return 'Unknown date';
  return new Date(ts).toLocaleString(undefined, {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  });
}

function focusDialogButton(container: HTMLDivElement | null, direction: 1 | -1) {
  if (!container) return;
  const focusables = Array.from(
    container.querySelectorAll<HTMLButtonElement>('button:not(:disabled)')
  );
  if (focusables.length === 0) return;
  const activeIdx = focusables.indexOf(document.activeElement as HTMLButtonElement);
  const nextIdx =
    activeIdx === -1
      ? 0
      : (activeIdx + direction + focusables.length) % focusables.length;
  focusables[nextIdx]?.focus();
}

interface DialogChoiceRowProps {
  title: string;
  subtitle: string;
  badge: string;
  badgeClass: string;
  selected: boolean;
  onClick: () => void;
  buttonRef?: (el: HTMLButtonElement | null) => void;
}

function DialogChoiceRow({
  title,
  subtitle,
  badge,
  badgeClass,
  selected,
  onClick,
  buttonRef,
}: DialogChoiceRowProps) {
  return (
    <button
      ref={buttonRef}
      type="button"
      onClick={onClick}
      className={`group flex w-full items-center justify-between gap-3 rounded-xl border px-3.5 py-3 text-left outline-none transition-all duration-150 ease-out hover:z-10 hover:scale-[1.015] hover:border-white hover:bg-[#f3f4f6] hover:text-[#0f0f14] focus-visible:z-10 focus-visible:scale-[1.015] focus-visible:border-white focus-visible:bg-[#f3f4f6] focus-visible:text-[#0f0f14] ${
        selected
          ? 'border-[#e50914]/70 bg-[#26181b] text-[#f5f5f7]'
          : 'border-white/8 bg-[#1e1e28] text-[#f5f5f7]'
      }`}
    >
      <div className="min-w-0 flex-1 space-y-0.5">
        <div className="truncate text-[14px] font-semibold leading-snug">{title}</div>
        <div className="truncate text-[11.5px] text-[#9e9eaa] group-hover:text-[#3f3f46] group-focus-visible:text-[#3f3f46]">
          {subtitle}
        </div>
      </div>
      <span
        className={`shrink-0 rounded-full px-2.5 py-1 text-[10px] font-bold uppercase tracking-wide text-white transition-colors group-hover:bg-[#111118] group-focus-visible:bg-[#111118] ${badgeClass}`}
      >
        {badge}
      </span>
    </button>
  );
}

interface BackupFolderPickerDialogProps {
  currentFolder: PreviewBackupFolder;
  customSubfolders: PreviewBackupFolder[];
  onCreateBackupSubfolder: (parentPath: string, parentLabel: string) => PreviewBackupFolder;
  onSelectFolder: (folder: PreviewBackupFolder) => void;
  onDismiss: () => void;
}

export function BackupFolderPickerDialog({
  currentFolder,
  customSubfolders,
  onCreateBackupSubfolder,
  onSelectFolder,
  onDismiss,
}: BackupFolderPickerDialogProps) {
  const [browsingFolder, setBrowsingFolder] = useState<PreviewBackupFolder | null>(null);
  const [statusNotice, setStatusNotice] = useState<string | null>(null);
  const dialogRef = useRef<HTMLDivElement | null>(null);
  const firstItemRef = useRef<HTMLButtonElement | null>(null);

  useEffect(() => {
    const id = window.setTimeout(() => {
      firstItemRef.current?.focus();
    }, 30);
    return () => window.clearTimeout(id);
  }, [browsingFolder]);

  const handleBack = () => {
    if (browsingFolder) {
      setBrowsingFolder(null);
      setStatusNotice(null);
    } else {
      onDismiss();
    }
  };

  const handleKeyDown = (e: KeyboardEvent<HTMLDivElement>) => {
    if (e.key === 'Escape' || e.key === 'Backspace') {
      e.preventDefault();
      e.stopPropagation();
      handleBack();
    } else if (e.key === 'ArrowDown') {
      e.preventDefault();
      e.stopPropagation();
      focusDialogButton(dialogRef.current, 1);
    } else if (e.key === 'ArrowUp') {
      e.preventDefault();
      e.stopPropagation();
      focusDialogButton(dialogRef.current, -1);
    }
  };

  const allRootFolders = [...DEFAULT_BACKUP_FOLDERS];
  const visibleSubfolders = browsingFolder
    ? [
        ...allRootFolders.filter(
          (f) => f.path.startsWith(`${browsingFolder.path}/`) && f.path !== browsingFolder.path
        ),
        ...customSubfolders.filter(
          (f) => f.path.startsWith(`${browsingFolder.path}/`) && f.path !== browsingFolder.path
        ),
      ]
    : [];

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Choose Backup Folder"
      onKeyDown={handleKeyDown}
      onClick={handleBack}
      className="fixed inset-0 z-50 flex items-center justify-center bg-[#050508]/80 p-4 backdrop-blur-[2px]"
    >
      <div
        ref={dialogRef}
        onClick={(e) => e.stopPropagation()}
        className="flex max-h-[85vh] w-full max-w-[680px] flex-col gap-3.5 rounded-[20px] border border-white/14 bg-[#16161d] p-6 shadow-2xl"
      >
        <div className="space-y-1">
          <h3 className="text-[20px] font-bold text-[#f5f5f7]">
            {browsingFolder ? `Browse: ${browsingFolder.label}` : 'Choose Backup Folder'}
          </h3>
          <p className="text-[12px] text-[#b4b4be]">
            {browsingFolder
              ? browsingFolder.path
              : 'Downloads is selected by default and survives app uninstall. No file manager app needed.'}
          </p>
        </div>

        <div className="flex max-h-[52vh] flex-col gap-2 overflow-y-auto pr-1">
          {!browsingFolder ? (
            allRootFolders.map((folder, idx) => {
              const isSelected =
                folder.id === currentFolder.id || folder.path === currentFolder.path;
              const badge = isSelected
                ? 'SELECTED'
                : folder.survivesUninstall
                ? 'SAFE'
                : 'TEMP';
              const badgeClass = isSelected
                ? 'bg-[#e50914]'
                : folder.survivesUninstall
                ? 'bg-[#15803d]'
                : 'bg-[#b45309]';
              return (
                <DialogChoiceRow
                  key={folder.id}
                  title={folder.label}
                  subtitle={`${folder.subtitle}  ·  ${folder.path}`}
                  badge={badge}
                  badgeClass={badgeClass}
                  selected={isSelected}
                  buttonRef={
                    idx === 0
                      ? (el) => {
                          firstItemRef.current = el;
                        }
                      : undefined
                  }
                  onClick={() => onSelectFolder(folder)}
                />
              );
            })
          ) : (
            <>
              <DialogChoiceRow
                title="Use this folder"
                subtitle={browsingFolder.path}
                badge="SAVE HERE"
                badgeClass="bg-[#e50914]"
                selected={currentFolder.path === browsingFolder.path}
                buttonRef={(el) => {
                  firstItemRef.current = el;
                }}
                onClick={() => onSelectFolder(browsingFolder)}
              />
              {visibleSubfolders.length === 0 ? (
                <div className="rounded-xl bg-[#1d1d26] p-3.5 text-[12px] text-[#b4b4be]">
                  No subfolders found here. You can save directly here or create IPTV-Backups.
                </div>
              ) : (
                visibleSubfolders.map((sub) => (
                  <DialogChoiceRow
                    key={sub.id}
                    title={`Folder: ${sub.label}`}
                    subtitle={sub.path}
                    badge="OPEN"
                    badgeClass="bg-[#334155]"
                    selected={sub.path === currentFolder.path}
                    onClick={() => {
                      setBrowsingFolder(sub);
                      setStatusNotice(null);
                    }}
                  />
                ))
              )}
            </>
          )}
        </div>

        {statusNotice && <p className="text-[12px] text-[#4ade80]">{statusNotice}</p>}

        <div className="flex flex-wrap items-center gap-2 pt-0.5">
          {!browsingFolder ? (
            <TvActionButton
              label="Browse Subfolders"
              compact
              onClick={() => {
                setBrowsingFolder(DEFAULT_BACKUP_FOLDERS[0]);
                setStatusNotice(null);
              }}
            />
          ) : (
            <>
              <TvActionButton
                label="← Back to Locations"
                compact
                onClick={() => {
                  setBrowsingFolder(null);
                  setStatusNotice(null);
                }}
              />
              <TvActionButton
                label="+ Create IPTV-Backups"
                compact
                onClick={() => {
                  const created = onCreateBackupSubfolder(
                    browsingFolder.path,
                    browsingFolder.label
                  );
                  setStatusNotice(`Created ${created.label} folder.`);
                }}
              />
            </>
          )}
          <TvActionButton label="Close" compact onClick={onDismiss} />
        </div>
      </div>
    </div>
  );
}

interface BackupFileChooserDialogProps {
  files: PreviewBackupFileEntry[];
  onRefresh: () => void;
  onBrowseLocalFile: () => void;
  onChooseFile: (entry: PreviewBackupFileEntry) => void;
  onDismiss: () => void;
}

export function BackupFileChooserDialog({
  files,
  onRefresh,
  onBrowseLocalFile,
  onChooseFile,
  onDismiss,
}: BackupFileChooserDialogProps) {
  const dialogRef = useRef<HTMLDivElement | null>(null);
  const firstFocusRef = useRef<HTMLButtonElement | null>(null);

  useEffect(() => {
    const id = window.setTimeout(() => {
      firstFocusRef.current?.focus();
    }, 30);
    return () => window.clearTimeout(id);
  }, [files.length]);

  const handleKeyDown = (e: KeyboardEvent<HTMLDivElement>) => {
    if (e.key === 'Escape' || e.key === 'Backspace') {
      e.preventDefault();
      e.stopPropagation();
      onDismiss();
    } else if (e.key === 'ArrowDown') {
      e.preventDefault();
      e.stopPropagation();
      focusDialogButton(dialogRef.current, 1);
    } else if (e.key === 'ArrowUp') {
      e.preventDefault();
      e.stopPropagation();
      focusDialogButton(dialogRef.current, -1);
    }
  };

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Restore from Backup File"
      onKeyDown={handleKeyDown}
      onClick={onDismiss}
      className="fixed inset-0 z-50 flex items-center justify-center bg-[#050508]/80 p-4 backdrop-blur-[2px]"
    >
      <div
        ref={dialogRef}
        onClick={(e) => e.stopPropagation()}
        className="flex max-h-[85vh] w-full max-w-[700px] flex-col gap-3.5 rounded-[20px] border border-white/14 bg-[#16161d] p-6 shadow-2xl"
      >
        <div className="space-y-1">
          <h3 className="text-[20px] font-bold text-[#f5f5f7]">Restore from Backup File</h3>
          <p className="text-[12px] text-[#b4b4be]">
            Select any backup file found on your TV Downloads, Documents, USB drive, or App Storage.
            Press Escape to close this pop-up only.
          </p>
        </div>

        {files.length === 0 ? (
          <div className="space-y-1.5 rounded-[14px] border border-white/8 bg-[#1d1d26] p-5">
            <h4 className="text-[15px] font-semibold text-[#f5f5f7]">No backup files found yet</h4>
            <p className="text-[12px] text-[#b4b4be]">
              Press Export Data first to save {FIXED_BACKUP_FILE_NAME} in Downloads, or pick a backup
              .json file from your computer below.
            </p>
          </div>
        ) : (
          <div className="flex max-h-[52vh] flex-col gap-2 overflow-y-auto pr-1">
            {files.map((entry, idx) => (
              <DialogChoiceRow
                key={entry.id}
                title={entry.name}
                subtitle={`${entry.locationLabel}  ·  ${formatBackupSize(entry.sizeBytes)}  ·  ${formatBackupDate(entry.modifiedAt)}`}
                badge={entry.survivesUninstall ? 'RESTORE' : 'APP'}
                badgeClass={entry.survivesUninstall ? 'bg-[#15803d]' : 'bg-[#b45309]'}
                selected={idx === 0}
                buttonRef={
                  idx === 0
                    ? (el) => {
                        firstFocusRef.current = el;
                      }
                    : undefined
                }
                onClick={() => onChooseFile(entry)}
              />
            ))}
          </div>
        )}

        <div className="flex flex-wrap items-center gap-2 pt-0.5">
          <TvActionButton
            ref={files.length === 0 ? firstFocusRef : undefined}
            label="Refresh List"
            compact
            onClick={onRefresh}
          />
          <TvActionButton label="Load .json File" compact onClick={onBrowseLocalFile} />
          <TvActionButton label="Close" compact onClick={onDismiss} />
        </div>
      </div>
    </div>
  );
}
