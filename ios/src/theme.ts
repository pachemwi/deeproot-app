// Light or dark: from the reader's choice, or the phone's own setting when "Follow phone" is on.
import { computed, effect, signal } from '@preact/signals';
import { settings } from './settings';

const query = window.matchMedia('(prefers-color-scheme: dark)');
const systemDark = signal(query.matches);
query.addEventListener('change', e => { systemDark.value = e.matches; });

export const isDark = computed(() => {
  const mode = settings.themeMode.value;
  return mode === 'dark' || (mode === 'system' && systemDark.value);
});

effect(() => {
  document.documentElement.dataset.scheme = `${settings.palette.value}-${isDark.value ? 'dark' : 'light'}`;
  const bg = getComputedStyle(document.documentElement).getPropertyValue('--bg').trim();
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', bg);
});
