# Deeproot Bible App for iOS

The iPhone version of Deeproot Bible App. It is a web app: people open its link in
Safari, tap **Share → Add to Home Screen**, and it then opens like an app and works
without internet. It also runs on Android phones and laptops.

**Live link:** https://deeproot-bible.deeproot-ios.workers.dev (hosted free on Cloudflare)

The Android app lives in [`app/`](../app). This version reuses the same content.

## Working on it

```
npm install          # once
npm run data         # rebuild the content from the Android app's files
npm run build        # build into dist/
npm test             # automatic checks in the iPhone browser engine
npx vite preview     # try it at http://localhost:4173
npm run deploy       # put the new version online (needs `npx wrangler login` once)
```

Differences from Android: no alarms, audio stops when the screen locks, and backups
are made with a button instead of automatically.
