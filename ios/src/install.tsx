// How to put the app on the Home Screen, shown (under More, and on the Today card) until the app
// is opened from there.
import { isInstalled, isIos } from './offline';

/** How to put the app on the Home Screen, shown until it is opened from there. */
export function InstallCard() {
  if (isInstalled()) return null;
  return (
    <div class="install-card">
      <strong>Put Deeproot on your Home Screen</strong>
      {isIos() && <p style={{ margin: '4px 0 0' }}>Do this before you start writing: on an iPhone, notes, highlights and plans made in Safari stay in Safari and do not move to the Home Screen app.</p>}
      {isIos() ? (
        <ol>
          <li>In Safari, tap the Share button (the square with an arrow pointing up).</li>
          <li>Scroll down and tap Add to Home Screen, then Add.</li>
          <li>Open Deeproot from its new icon. It then opens like an app, without Safari's bars.</li>
        </ol>
      ) : (
        <ol>
          <li>In Chrome, tap the menu (⋮) at the top right.</li>
          <li>Tap Add to Home screen or Install app.</li>
          <li>Open Deeproot from its new icon.</li>
        </ol>
      )}
    </div>
  );
}
