// A short message at the bottom of the screen, such as "Copied John 3:16".
import { signal } from '@preact/signals';

const message = signal('');
let timer: ReturnType<typeof setTimeout> | undefined;

export function toast(text: string) {
  message.value = text;
  clearTimeout(timer);
  timer = setTimeout(() => { message.value = ''; }, 2200);
}

export function Toast() {
  return message.value ? <div class="toast" role="status">{message.value}</div> : null;
}

/** Shares text with the phone's share sheet, or copies it where sharing is not available. */
export async function shareText(text: string, label: string) {
  if (navigator.share) {
    try { await navigator.share({ text }); return; } catch (e) {
      if ((e as DOMException).name === 'AbortError') return; // the reader closed the share sheet
    }
  }
  await copyText(text, label);
}

export async function copyText(text: string, label: string) {
  try {
    await navigator.clipboard.writeText(text);
    toast(`Copied ${label}`);
  } catch {
    toast('Copying is not allowed here');
  }
}
