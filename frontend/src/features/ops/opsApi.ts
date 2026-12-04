import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api } from "../../lib/api";
import type { CourierView } from "../delivery/deliveryApi";

export type ServiceHealth = { name: string; status: "UP" | "DOWN"; millis: number; outboxPending: number | null };
export type QueueView = {
  name: string;
  messages: number;
  ready: number;
  unacked: number;
  consumers: number;
  exclusive: boolean;
  publishRate: number;
  deliverRate: number;
  deadLetter: boolean;
};

export function useHealth() {
  return useQuery({ queryKey: ["ops", "health"], queryFn: () => api<ServiceHealth[]>("/api/ops/health"), refetchInterval: 5000 });
}

export function useQueues() {
  return useQuery({ queryKey: ["ops", "queues"], queryFn: () => api<QueueView[]>("/api/ops/queues"), refetchInterval: 3000 });
}

export function usePurge() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (queue: string) => api<void>(`/api/ops/queues/${queue}/purge`, { method: "POST" }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["ops", "queues"] }),
  });
}

export function useCouriers() {
  return useQuery({ queryKey: ["ops", "couriers"], queryFn: () => api<CourierView[]>("/api/delivery/couriers"), refetchInterval: 30_000 });
}
