import type { DownloadItem } from '../types/music';
import { saveOfflineBlob } from './offlineDb';

export interface DownloadCallbacks {
  onProgress: (patch: Partial<DownloadItem>) => void;
  onComplete: (blob: Blob, patch: Partial<DownloadItem>) => void;
  onError: (message: string, aborted: boolean) => void;
}

export function buildProxyDownloadUrl(rawUrl: string, filename: string): string {
  const params = new URLSearchParams({ url: rawUrl, filename });
  return `/api/download?${params.toString()}`;
}

export function triggerBrowserSave(blob: Blob, filename: string): void {
  const objectUrl = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = objectUrl;
  anchor.download = filename;
  document.body.appendChild(anchor);
  anchor.click();
  document.body.removeChild(anchor);
  setTimeout(() => URL.revokeObjectURL(objectUrl), 1500);
}

export async function runStreamingDownload(
  item: DownloadItem,
  signal: AbortSignal,
  callbacks: DownloadCallbacks
): Promise<void> {
  const proxyUrl = buildProxyDownloadUrl(item.option.url, item.option.filename);
  const startTime = Date.now();

  try {
    const res = await fetch(proxyUrl, { signal });
    if (!res.ok) {
      let msg = `Download failed (HTTP ${res.status})`;
      try {
        const errJson = await res.json();
        if (errJson?.error) msg = String(errJson.error);
      } catch {
        // Fallback to HTTP status message
      }
      callbacks.onError(msg, false);
      return;
    }

    const mimeType = res.headers.get('content-type') || '';
    if (mimeType.includes('text/html') || mimeType.includes('application/json')) {
      callbacks.onError('Server did not return a valid audio or video file.', false);
      return;
    }

    const headerLen = Number(res.headers.get('content-length') || 0);
    const totalBytes = headerLen > 0 ? headerLen : item.option.sizeBytes || null;

    if (!res.body) {
      const blob = await res.blob();
      if (blob.size === 0) {
        callbacks.onError('Downloaded file was empty.', false);
        return;
      }
      await saveOfflineBlob(item.id, blob);
      triggerBrowserSave(blob, item.option.filename);
      callbacks.onComplete(blob, {
        status: 'completed',
        progressPct: 100,
        bytesDownloaded: blob.size,
        totalBytes: blob.size,
        speedBps: 0,
        completedAt: Date.now(),
        storedOffline: true,
        mimeType: blob.type || mimeType,
      });
      return;
    }

    const reader = res.body.getReader();
    const chunks: Uint8Array[] = [];
    let received = 0;
    let lastEmit = 0;

    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (value) {
        chunks.push(value);
        received += value.byteLength;
        const now = Date.now();
        if (now - lastEmit > 120) {
          lastEmit = now;
          const elapsedSec = Math.max((now - startTime) / 1000, 0.25);
          const speedBps = Math.round(received / elapsedSec);
          const pct = totalBytes ? Math.min(99, Math.round((received / totalBytes) * 100)) : 0;
          callbacks.onProgress({
            status: 'downloading',
            bytesDownloaded: received,
            totalBytes,
            progressPct: pct,
            speedBps,
          });
        }
      }
    }

    if (received === 0) {
      callbacks.onError('Downloaded file was empty — source may have ended the stream early.', false);
      return;
    }

    const defaultMime =
      item.option.kind === 'video'
        ? 'video/mp4'
        : item.option.format === 'm4a'
        ? 'audio/mp4'
        : 'audio/mpeg';
    const blob = new Blob(chunks as BlobPart[], { type: mimeType || defaultMime });

    await saveOfflineBlob(item.id, blob);
    triggerBrowserSave(blob, item.option.filename);

    callbacks.onComplete(blob, {
      status: 'completed',
      progressPct: 100,
      bytesDownloaded: blob.size,
      totalBytes: blob.size,
      speedBps: 0,
      completedAt: Date.now(),
      storedOffline: true,
      mimeType: blob.type || defaultMime,
    });
  } catch (err: any) {
    if (signal.aborted || err?.name === 'AbortError') {
      callbacks.onError('Download cancelled.', true);
      return;
    }
    callbacks.onError(err?.message || 'Network error interrupted the download.', false);
  }
}
