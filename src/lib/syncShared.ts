import { mergeSnapshot, type MergeResult, type Snapshot } from './backup';
import { store } from './store';

/** A problem worth telling the user about in its own words. */
export class SyncError extends Error {}

// Matches client_max_body_size in server/nginx-location.conf.
export const MAX_UPLOAD = 200 * 1024 * 1024;
const warnedTooBig = new Set<string>();

/** These files are skipped, so one of them does not stop every sync. Says so once per file. */
export function warnTooBig(ids: Iterable<string>) {
  const unwarned = [...ids].filter((id) => !warnedTooBig.has(id));
  unwarned.forEach((id) => warnedTooBig.add(id));
  if (unwarned.length) {
    store.getState().showToast({ message: 'A PDF or image is over 200 MB, too large to sync. It stays on this device.' });
  }
}

/** Whether a sync is writing what it received. Those writes must not schedule another sync and backup rewrite. */
export let merging = false;

export async function mergeQuietly(data: Snapshot): Promise<MergeResult> {
  merging = true;
  try {
    return await mergeSnapshot(data);
  } finally {
    merging = false;
  }
}
