import { useQuery } from "@tanstack/react-query";
import { create } from "zustand";
import { api, ApiError } from "../../lib/api";

export type GeoPoint = { lat: number; lng: number };
export type CourierView = { id: string; name: string; status: "IDLE" | "ASSIGNED" | "DELIVERING" | "RETURNING"; position: GeoPoint };
export type DeliveryView = {
  orderId: string;
  status: "WAITING" | "ASSIGNED" | "ON_THE_WAY" | "DELIVERED";
  addressLabel: string;
  destination: GeoPoint;
  pizzeria: GeoPoint;
  courier: CourierView | null;
  route: GeoPoint[] | null;
  etaSeconds: number | null;
  deliveredAt: string | null;
};

/** Payload of the "delivery.position" event. */
export type DeliveryPositionEvent = {
  orderId: string | null;
  courierId: string;
  customerId: string | null;
  lat: number;
  lng: number;
  etaSeconds: number;
};

/** Where the pizzeria is – public, used to centre maps and draw the delivery area. */
export function usePizzeria() {
  return useQuery({ queryKey: ["pizzeria"], queryFn: () => api<GeoPoint>("/api/delivery/pizzeria"), staleTime: Infinity });
}

/** The delivery of an order; null while the order has not been handed to delivery yet. */
export function useDelivery(orderId: string, enabled: boolean) {
  return useQuery({
    queryKey: ["delivery", orderId],
    queryFn: async () => {
      try {
        return await api<DeliveryView>(`/api/delivery/orders/${orderId}`);
      } catch (e) {
        if (e instanceof ApiError && e.status === 404) return null;
        throw e;
      }
    },
    enabled,
  });
}

/** Latest courier position per order, fed by the live event stream (about once per second). */
export const useCourierPositions = create<{
  positions: Record<string, DeliveryPositionEvent>;
  update: (event: DeliveryPositionEvent) => void;
}>((set) => ({
  positions: {},
  update: (event) => {
    if (!event.orderId) return;
    set((s) => ({ positions: { ...s.positions, [event.orderId!]: event } }));
  },
}));

export const DELIVERY_RADIUS_M = 4000;

export function distanceMeters(a: GeoPoint, b: GeoPoint): number {
  const rad = Math.PI / 180;
  const dLat = (b.lat - a.lat) * rad;
  const dLng = (b.lng - a.lng) * rad;
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(a.lat * rad) * Math.cos(b.lat * rad) * Math.sin(dLng / 2) ** 2;
  return 2 * 6_371_000 * Math.asin(Math.sqrt(h));
}
