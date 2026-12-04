import { useQuery } from "@tanstack/react-query";
import { api } from "../../lib/api";
import type { Localized } from "../../lib/utils";

export type TicketStatus = "QUEUED" | "BAKING" | "READY" | "PICKED_UP";

export type Ticket = {
  id: string;
  orderId: string;
  items: { pizzaId: string; name: Localized; toppings: string[]; quantity: number }[];
  status: TicketStatus;
  oven: number | null;
  bakeMillis: number;
  receivedAt: string;
  startedAt: string | null;
  readyAt: string | null;
  pickedUpAt: string | null;
};

export type KitchenBoard = { ovens: number; serverTime: string; tickets: Ticket[] };

export function useKitchenBoard(enabled: boolean) {
  return useQuery({
    queryKey: ["kitchen"],
    queryFn: () => api<KitchenBoard>("/api/kitchen/tickets"),
    enabled,
    refetchInterval: 15_000, // safety net in case an event was missed
  });
}
