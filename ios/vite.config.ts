import { defineConfig, type Plugin } from 'vite';
import preact from '@preact/preset-vite';
import { createHash } from 'node:crypto';
import { readFileSync, readdirSync } from 'node:fs';

/**
 * Writes sw.js (from src/sw.js) into the build, with the list of the app's own files to save for
 * use without internet, and a version that changes whenever any of them changes.
 */
function serviceWorker(): Plugin {
  return {
    name: 'deeproot-service-worker',
    apply: 'build',
    generateBundle(_, bundle) {
      const icons = readdirSync('public/icons').map(f => `icons/${f}`);
      const files = ['index.html', 'manifest.webmanifest', ...icons, ...Object.keys(bundle).filter(f => f !== 'index.html')].sort();
      const hash = createHash('sha256');
      for (const f of files) {
        const item = bundle[f];
        hash.update(f);
        if (item?.type === 'asset') hash.update(typeof item.source === 'string' ? item.source : Buffer.from(item.source));
        if (item?.type === 'chunk') hash.update(item.code);
      }
      const source = readFileSync('src/sw.js', 'utf8')
        .replace('__VERSION__', hash.digest('hex').slice(0, 12))
        .replace('__SHELL__', JSON.stringify(files));
      this.emitFile({ type: 'asset', fileName: 'sw.js', source });
    },
  };
}

// base './' so the app works from any folder or host it is placed on.
export default defineConfig({
  base: './',
  plugins: [preact(), serviceWorker()],
});
