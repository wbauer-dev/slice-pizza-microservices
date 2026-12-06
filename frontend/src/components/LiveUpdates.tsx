import { useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef } from "react";
import { useTranslation } from "react-i18next";
import { useLocation, useNavigate } from "react-router";
import { useCourierPositions, type DeliveryPositionEvent } from "../features/delivery/deliveryApi";
import type { OrderStatusChanged } from "../features/orders/ordersApi";
import { takeReturnTo, useMe } from "../lib/auth";
import { useEventStream, useLiveStatus } from "../lib/live";
import { shortId } from "../lib/time";
import { useToasts } from "../lib/toast";

/**
 * One app-wide SSE connection for the logged-in customer. Status changes refresh the affected queries and,
 * unless the user is looking at that order already, pop up a toast.
 */
export function CustomerLiveUpdates() {
  const { t } = useTranslation();
  const me = useMe();
  const queryClient = useQueryClient();
  const location = useLocation();
  const push = useToasts((s) => s.push);
  const setConnected = useLiveStatus((s) => s.setConnected);

  const updatePosition = useCourierPositions((s) => s.update);

  const connected = useEventStream(me.data?.authenticated ? "/sse/me" : null, (type, data) => {
    if (type === "delivery.position") {
      updatePosition(data as DeliveryPositionEvent);
      return;
    }
    if (type === "delivery.assigned" || type === "delivery.picked-up" || type === "delivery.delivered") {
      queryClient.invalidateQueries({ queryKey: ["delivery", (data as { orderId: string }).orderId] });
      return;
    }
    if (type !== "order.status-changed") return;
    const event = data as OrderStatusChanged;
    queryClient.invalidateQueries({ queryKey: ["order", event.orderId] });
    queryClient.invalidateQueries({ queryKey: ["orders"] });
    const href = `/orders/${event.orderId}`;
    // no toast for the order on screen, nor on the ops panel (rush hour would flood it)
    if (event.previousStatus && location.pathname !== href && location.pathname !== "/ops") {
      push({
        title: t(`status.${event.status}`),
        description: t("order.title", { id: shortId(event.orderId) }),
        tone: event.status === "CANCELLED" ? "error" : "default",
        href,
      });
    }
  });

  useEffect(() => setConnected(connected), [connected, setConnected]);
  return null;
}

/** Tells the user once when the server ended the session (instead of silently failing requests). */
export function SessionWatcher() {
  const { t } = useTranslation();
  const me = useMe();
  const push = useToasts((s) => s.push);
  const wasLoggedIn = useRef<boolean | undefined>(undefined);
  const authenticated = me.data?.authenticated;
  useEffect(() => {
    if (wasLoggedIn.current === true && authenticated === false) {
      push({ title: t("auth.sessionEnded"), description: t("auth.sessionEndedHint"), tone: "error" });
    }
    if (authenticated !== undefined) wasLoggedIn.current = authenticated;
  }, [authenticated, push, t]);
  return null;
}

/** After the login round trip the gateway lands on "/"; go back to where the user started (e.g. checkout). */
export function ReturnAfterLogin() {
  const me = useMe();
  const navigate = useNavigate();
  useEffect(() => {
    if (!me.data?.authenticated) return;
    const path = takeReturnTo();
    if (path) navigate(path, { replace: true });
  }, [me.data?.authenticated, navigate]);
  return null;
}
