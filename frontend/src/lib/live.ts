import { useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef, useState } from "react";
import { create } from "zustand";

/** SSE event names = message types from the backend (libs/contracts MessageTypes). */
const EVENT_TYPES = [
  "hello",
  "order.status-changed",
  "payment.authorized",
  "payment.declined",
  "payment.refunded",
  "kitchen.accepted",
  "kitchen.rejected",
  "kitchen.started",
  "kitchen.ready",
  "kitchen.stock.changed",
  "delivery.assigned",
  "delivery.picked-up",
  "delivery.position",
  "delivery.delivered",
] as const;

export type EventType = (typeof EVENT_TYPES)[number];

const RECONNECT_AFTER_MS = 10_000;

/**
 * Subscribes to a Server-Sent Events stream of the notification service (through the gateway, with the
 * session cookie). EventSource reconnects on its own after network errors. If the server refuses the stream
 * (e.g. 401 after a gateway restart), the browser gives up: we then re-check the session and, if still logged
 * in, try again a little later. Pass null to disconnect.
 */
export function useEventStream(path: string | null, onEvent: (type: EventType, data: unknown) => void): boolean {
  const queryClient = useQueryClient();
  const [connected, setConnected] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const handler = useRef(onEvent);
  useEffect(() => {
    handler.current = onEvent;
  });

  useEffect(() => {
    if (!path) return;
    const source = new EventSource(path, { withCredentials: true });
    let retry: ReturnType<typeof setTimeout> | undefined;
    source.onopen = () => setConnected(true);
    source.onerror = () => {
      setConnected(source.readyState === EventSource.OPEN);
      if (source.readyState === EventSource.CLOSED) {
        queryClient.invalidateQueries({ queryKey: ["me"] }); // logged out → path becomes null and we stop
        retry = setTimeout(() => setAttempt((n) => n + 1), RECONNECT_AFTER_MS);
      }
    };
    for (const type of EVENT_TYPES) {
      source.addEventListener(type, (e) => handler.current(type, JSON.parse((e as MessageEvent<string>).data)));
    }
    return () => {
      clearTimeout(retry);
      source.close();
      setConnected(false);
    };
  }, [path, attempt, queryClient]);

  return connected;
}

/** Whether the customer's live stream is connected (shown as the "Live" dot in the header). */
export const useLiveStatus = create<{ connected: boolean; setConnected: (c: boolean) => void }>((set) => ({
  connected: false,
  setConnected: (connected) => set({ connected }),
}));
