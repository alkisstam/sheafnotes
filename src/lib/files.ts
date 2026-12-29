// Kept apart from pdf.ts, which brings in all of pdf.js.
export function looksLikePdf(file: File) {
  return file.type === 'application/pdf' || /\.pdf$/i.test(file.name);
}

export function formatBytes(n: number) {
  if (n < 1024) return `${n} B`;
  if (n < 1024 * 1024) return `${Math.round(n / 1024)} KB`;
  if (n < 1024 * 1024 * 1024) return `${(n / 1024 / 1024).toFixed(1)} MB`;
  return `${(n / 1024 / 1024 / 1024).toFixed(2)} GB`;
}

/** Set by the Android app, whose WebView ignores download links; it hands the file to other apps instead. */
export const blobSaver: { save: ((blob: Blob, name: string) => void) | null } = { save: null };

export function saveBlob(blob: Blob, name: string) {
  if (blobSaver.save) return blobSaver.save(blob, name);
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = name;
  document.body.append(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 10_000);
}
