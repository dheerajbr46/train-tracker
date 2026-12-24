import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { watchTrain } from './trains';

class FakeEventSource {
  static CLOSED = 2;
  static opened: FakeEventSource[] = [];
  readyState = 1;
  onopen = () => {};
  onerror = () => {};
  onmessage = () => {};
  constructor(readonly url: string) {
    FakeEventSource.opened.push(this);
  }
  close() {
    this.readyState = FakeEventSource.CLOSED;
  }
  fail(readyState: number) {
    this.readyState = readyState;
    this.onerror();
  }
}

beforeEach(() => {
  FakeEventSource.opened = [];
  vi.useFakeTimers();
  vi.stubGlobal('EventSource', FakeEventSource);
});
afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

it('opens a new stream when the browser has given up', () => {
  const connection = vi.fn();
  watchTrain('1', vi.fn(), connection);
  FakeEventSource.opened[0]!.fail(FakeEventSource.CLOSED);
  vi.advanceTimersByTime(3_000);
  expect(connection).toHaveBeenLastCalledWith(false);
  expect(FakeEventSource.opened).toHaveLength(2);
});

it('leaves the retry to the browser when it is still trying', () => {
  watchTrain('1', vi.fn(), vi.fn());
  FakeEventSource.opened[0]!.fail(0);
  vi.advanceTimersByTime(10_000);
  expect(FakeEventSource.opened).toHaveLength(1);
});

it('does not reconnect after the viewer has left', () => {
  const stop = watchTrain('1', vi.fn(), vi.fn());
  FakeEventSource.opened[0]!.fail(FakeEventSource.CLOSED);
  stop();
  vi.advanceTimersByTime(10_000);
  expect(FakeEventSource.opened).toHaveLength(1);
});
