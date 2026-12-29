import { fetchPushKey, removePushSubscription, savePushSubscription } from '../api/trips';

/** Whether this browser can show alerts while the app is closed. */
export type PushState = 'on' | 'off' | 'blocked' | 'install' | 'unsupported';

const isIPhone = () => /iPhone|iPad/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
const isInstalled = () => window.matchMedia('(display-mode: standalone)').matches;

export async function pushState(): Promise<PushState> {
  if (!('serviceWorker' in navigator) || !('PushManager' in window) || !('Notification' in window)) {
    // iPhones only offer this to apps on the Home Screen.
    return isIPhone() && !isInstalled() && window.isSecureContext ? 'install' : 'unsupported';
  }
  if (Notification.permission === 'denied') return 'blocked';
  const subscription = await (await navigator.serviceWorker.getRegistration())?.pushManager.getSubscription();
  return subscription ? 'on' : 'off';
}

/** Has to be called from a click, or the browser won't ask. */
export async function turnOnPush(): Promise<PushState> {
  if ((await Notification.requestPermission()) !== 'granted') return pushState();
  await navigator.serviceWorker.register('/sw.js');
  const { pushManager } = await navigator.serviceWorker.ready;
  const { publicKey } = await fetchPushKey();
  const key = fromBase64(publicKey);
  let subscription = await pushManager.getSubscription();
  if (subscription && !sameKey(subscription, key)) {
    await subscription.unsubscribe();
    subscription = null;
  }
  subscription ??= await pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: key });
  await savePushSubscription(subscription);
  return 'on';
}

export async function turnOffPush(): Promise<PushState> {
  const subscription = await (await navigator.serviceWorker.getRegistration())?.pushManager.getSubscription();
  if (subscription) {
    await removePushSubscription(subscription.endpoint);
    await subscription.unsubscribe();
  }
  return pushState();
}

/** The server forgets subscriptions if its database is lost, so they are sent again whenever the app opens. */
export async function renewPush(): Promise<void> {
  if ((await pushState()) === 'on') await turnOnPush();
}

function sameKey(subscription: PushSubscription, key: Uint8Array): boolean {
  const used = subscription.options.applicationServerKey;
  return used !== null && new Uint8Array(used).every((byte, index) => byte === key[index]);
}

function fromBase64(text: string): Uint8Array<ArrayBuffer> {
  const binary = atob(text.replace(/-/g, '+').replace(/_/g, '/'));
  return Uint8Array.from(binary, (char) => char.charCodeAt(0));
}
