import { expect, it } from 'vitest';
import source from '../../public/sw.js?raw';

type Handler = (event: Record<string, unknown>) => void;

/** Runs the service worker with stand-ins for what a browser gives it. */
function start(windows: object[]) {
  const handlers: Record<string, Handler> = {};
  const shown: unknown[][] = [];
  const opened: string[] = [];
  const self = {
    addEventListener: (name: string, handler: Handler) => (handlers[name] = handler),
    registration: { showNotification: async (...args: unknown[]) => shown.push(args) },
    clients: { matchAll: async () => windows, openWindow: async (url: string) => opened.push(url) },
  };
  new Function('self', source)(self);
  const send = async (name: string, event: object) => {
    let work: unknown;
    handlers[name]!({ ...event, waitUntil: (promise: unknown) => (work = promise) });
    await work;
  };
  return { send, shown, opened };
}

it('shows an alert as the server wrote it', async () => {
  const { send, shown } = start([]);
  await send('push', { data: { json: () => ({ title: 'Platform changed to 4', body: 'Check the boards.', tag: 'a' }) } });
  expect(shown[0]![0]).toBe('Platform changed to 4');
  expect(shown[0]![1]).toMatchObject({ body: 'Check the boards.', tag: 'a' });
});

it('opens the trips from an alert, in the open app if there is one', async () => {
  const notification = { close: () => {} };
  const closed = start([]);
  await closed.send('notificationclick', { notification });
  expect(closed.opened).toEqual(['/?view=trips']);

  const visited: string[] = [];
  const open = start([{ focus: async () => {}, navigate: async (url: string) => visited.push(url) }]);
  await open.send('notificationclick', { notification });
  expect(visited).toEqual(['/?view=trips']);
  expect(open.opened).toEqual([]);
});
