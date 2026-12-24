/** An error from the server. The message is only set when it was written for the user. */
export class ApiError extends Error {
  constructor(readonly status: number, readonly userMessage: string | null) {
    super(`Request failed with ${status}`);
  }
}

export async function request(url: string, options: RequestInit = {}): Promise<Response> {
  const response = await fetch(url, options);
  if (!response.ok) {
    const problem = (await response.json().catch(() => null)) as { detail?: string } | null;
    throw new ApiError(response.status, response.status === 400 ? (problem?.detail ?? null) : null);
  }
  return response;
}

export async function getJson<T>(url: string, options?: RequestInit): Promise<T> {
  return (await (await request(url, options)).json()) as T;
}
