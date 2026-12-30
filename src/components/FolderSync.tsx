import { useLiveQuery } from 'dexie-react-hooks';
import { Check, Copy, FolderSync as FolderIcon, QrCode, RefreshCw } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import type { Permissions } from '../lib/backup';
import { relativeTime } from '../lib/dates';
import { getMeta } from '../lib/db';
import { browserFolder, changeFolder, folderSupported, turnOffFolder, turnOnFolder, usableFolder } from '../lib/folderSync';
import { store } from '../lib/store';
import { syncNow } from '../lib/sync';
import { SyncError } from '../lib/syncShared';
import { newWords, parseWords } from '../lib/words';
import { Modal } from './Overlay';

type Handle = FileSystemDirectoryHandle & Permissions;
type Step = { kind: 'empty'; handle: Handle } | { kind: 'synced'; handle: Handle } | { kind: 'save'; handle: Handle; words: string } | { kind: 'share'; words: string; qr: string };

const problem = (e: unknown) => {
  if (e instanceof SyncError) return e.message;
  console.error(e);
  return "That folder can't be opened. Choose another one.";
};

/** Asks for access first if the browser took it back, since the Resume message may be gone. */
async function syncFromClick() {
  const handle = await getMeta<Handle>('folderHandle');
  if (handle && (await handle.queryPermission({ mode: 'readwrite' })) !== 'granted') {
    if ((await handle.requestPermission({ mode: 'readwrite' })) !== 'granted') return;
    store.getState().dismissToast();
  }
  await syncNow();
}

/** Null when the picker was cancelled. */
async function pickFolder(): Promise<Handle | null> {
  const picker = (window as unknown as { showDirectoryPicker(o: object): Promise<Handle> }).showDirectoryPicker;
  try {
    return await picker({ id: 'sheaf-sync', mode: 'readwrite' });
  } catch (e) {
    if ((e as Error).name === 'AbortError') return null;
    throw e;
  }
}

function CopyWords({ words }: { words: string }) {
  const [copied, setCopied] = useState(false);
  return (
    <button
      type="button"
      className="btn"
      data-focus
      onClick={() =>
        void navigator.clipboard.writeText(words).then(
          () => setCopied(true),
          () => store.getState().showToast({ message: 'The words could not be copied. Select them instead.' }),
        )}
    >
      {copied ? <Check size={14} /> : <Copy size={14} />} <span aria-live="polite">{copied ? 'Copied' : 'Copy words'}</span>
    </button>
  );
}

const WordGrid = ({ words }: { words: string }) => (
  <ol className="word-grid">{words.split(' ').map((w, i) => <li key={i}>{w}</li>)}</ol>
);

function EnterWords({ handle, close, done }: { handle: Handle; close: () => void; done: () => void }) {
  const [text, setText] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  return (
    <Modal title="Enter your 24 words" onClose={close}>
      <form
        onSubmit={async (e) => {
          e.preventDefault();
          if (busy) return;
          setBusy(true);
          setError(null);
          try {
            const words = await parseWords(text);
            if (!words) return setError("Those words aren't right. Check the spelling and order.");
            await turnOnFolder(handle, words);
            done();
          } catch (err) {
            setError(problem(err));
          } finally {
            setBusy(false);
          }
        }}
      >
        <p className="dialog-hint">"{handle.name}" already has synced notes. On a device that syncs with it, the words are under Settings, Sync, Add a device.</p>
        <label className="field">
          <span>The 24 words, in order</span>
          <textarea data-focus rows={4} autoComplete="off" autoCapitalize="none" spellCheck={false} value={text} onChange={(e) => setText(e.target.value)} />
        </label>
        {error && <p className="dialog-error" role="alert">{error}</p>}
        <footer>
          <button type="button" className="btn" onClick={close}>Cancel</button>
          <button type="submit" className="btn primary" disabled={!text.trim() || busy}>{busy ? 'Checking…' : 'Turn on sync'}</button>
        </footer>
      </form>
    </Modal>
  );
}

function SaveWords({ handle, words, close, done }: { handle: Handle; words: string; close: () => void; done: () => void }) {
  const [error, setError] = useState<string | null>(null);
  return (
    <Modal title="Save these 24 words" onClose={close}>
      <WordGrid words={words} />
      <p>Anyone with these words and the folder can read your notes. Keep them in a password manager, not in the same cloud storage.</p>
      <p className="dialog-hint">If you lose them and every device, the folder can't be opened.</p>
      {error && <p className="dialog-error" role="alert">{error}</p>}
      <footer>
        <CopyWords words={words} />
        <button type="button" className="btn primary" onClick={() => void turnOnFolder(handle, words).then(done, (e) => setError(problem(e)))}>I've saved them</button>
      </footer>
    </Modal>
  );
}

/** The folder part of Settings, Sync. Shows nothing while a server is used instead. */
export function FolderSync() {
  const [step, setStep] = useState<Step | null>(null);
  const [error, setError] = useState<string | null>(null);
  const main = useRef<HTMLButtonElement>(null);
  const state = useLiveQuery(async () => ({
    server: Boolean(await getMeta('syncToken')),
    folder: (await getMeta<Handle>('folderHandle'))?.name,
    at: await getMeta<number>('syncedAt'),
    unread: (await getMeta<number>('folderUnread')) ?? 0,
  }), []);
  const on = state && state.folder !== undefined;

  // Turning sync on or off replaces the button that had focus.
  const was = useRef(on);
  useEffect(() => {
    if (was.current !== undefined && was.current !== on) main.current?.focus();
    was.current = on;
  }, [on]);

  const close = () => setStep(null);
  const done = () => {
    close();
    void syncNow();
  };
  const choose = async () => {
    setError(null);
    try {
      const handle = await pickFolder();
      if (!handle) return;
      if (on) {
        await changeFolder(handle);
        return void syncNow();
      }
      setStep({ kind: await usableFolder(browserFolder(handle)), handle });
    } catch (e) {
      setError(problem(e));
    }
  };
  const share = async () => {
    const words = (await getMeta<string>('folderWords'))!;
    const { toDataURL } = await import('qrcode');
    setStep({ kind: 'share', words, qr: await toDataURL(JSON.stringify({ words }), { margin: 1, width: 240 }) });
  };

  if (!state || state.server) return null;
  if (!folderSupported) {
    return <p className="dialog-hint">Folder sync needs the desktop app, or Chrome or Edge on a computer.</p>;
  }
  return (
    <>
      {on ? (
        <>
          <p>Syncing with the folder "{state.folder}". {state.at ? `Last synced ${relativeTime(state.at)}.` : 'Not synced yet.'}</p>
          {state.unread > 0 && <p>{state.unread === 1 ? "1 file can't be read yet." : `${state.unread} files can't be read yet.`}</p>}
          <div className="settings-row settings-actions">
            <button ref={main} type="button" className="btn" onClick={() => void syncFromClick()}><RefreshCw size={14} /> Sync now</button>
            <button type="button" className="btn" onClick={() => void share()}><QrCode size={14} /> Add a device</button>
            <button type="button" className="btn" onClick={() => void choose()}><FolderIcon size={14} /> Change folder</button>
            <button type="button" className="btn" onClick={() => void turnOffFolder().then(() => setError(null))}>Turn off</button>
          </div>
          <p className="dialog-hint">"Last synced" is when this device last read and wrote the folder. Your cloud app may still be copying it.</p>
        </>
      ) : (
        <div className="setting settings-apart">
          <span>Or sync through a folder that Syncthing, Google Drive or another app copies between your devices. Everything in it is encrypted.</span>
          <button ref={main} type="button" className="btn" onClick={() => void choose()}><FolderIcon size={14} /> Use a folder</button>
        </div>
      )}
      {error && <p className="dialog-error" role="alert">{error}</p>}
      {step && createPortal(
        step.kind === 'empty' ? (
          <Modal title={`Sync with "${step.handle.name}"`} onClose={close}>
            <p>No synced notes here yet. If another device already uses this folder, wait until its files arrive.</p>
            <footer>
              <button type="button" className="btn" onClick={close}>Cancel</button>
              <button type="button" className="btn primary" data-focus onClick={() => void newWords().then((words) => setStep({ kind: 'save', handle: step.handle, words }))}>Start syncing here</button>
            </footer>
          </Modal>
        ) : step.kind === 'save' ? (
          <SaveWords handle={step.handle} words={step.words} close={close} done={done} />
        ) : step.kind === 'synced' ? (
          <EnterWords handle={step.handle} close={close} done={done} />
        ) : (
          <Modal title="Add a device" onClose={close}>
            <p>On a computer, choose the same folder in Settings, Sync and enter these words. On Android, choose the folder and scan the code.</p>
            <WordGrid words={step.words} />
            <img className="pair-qr" src={step.qr} alt="Code with the 24 words" width={240} height={240} />
            <p className="dialog-hint">Anyone with these words and the folder can read your notes.</p>
            <footer>
              <CopyWords words={step.words} />
              <button type="button" className="btn primary" onClick={close}>Done</button>
            </footer>
          </Modal>
        ),
        document.body,
      )}
    </>
  );
}
