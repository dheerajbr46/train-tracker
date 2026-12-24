const STORAGE_KEY = 'traveller-key';
const BYTES = 24;

let inMemory: string | null = null;

/**
 * A long random key that stands in for an account. Whoever has it can see the trips saved with it, so it
 * stays in this browser and is only ever sent to our own server.
 */
export function travellerKey(): string {
  try {
    const saved = localStorage.getItem(STORAGE_KEY);
    if (saved) return saved;
    const created = createKey();
    localStorage.setItem(STORAGE_KEY, created);
    return created;
  } catch {
    // Storage is blocked. Trips still work until the page is closed.
    return (inMemory ??= createKey());
  }
}

function createKey(): string {
  // Not crypto.randomUUID, which is missing when a phone opens the app over plain http on a home network.
  const bytes = crypto.getRandomValues(new Uint8Array(BYTES));
  return Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');
}
