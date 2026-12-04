import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api } from "../../lib/api";
import type { Localized } from "../../lib/utils";

export type TicketStatus = "QUEUED" | "BAKING" | "READY" | "PICKED_UP" | "REJECTED";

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
  missingIngredients: string[] | null;
  rejectedAt: string | null;
};

export type Ingredient = { name: string; available: boolean; changedAt: string };

export type KitchenBoard = { ovens: number; serverTime: string; tickets: Ticket[] };

export function useKitchenBoard(enabled: boolean) {
  return useQuery({
    queryKey: ["kitchen"],
    queryFn: () => api<KitchenBoard>("/api/kitchen/tickets"),
    enabled,
    refetchInterval: 15_000, // safety net in case an event was missed
  });
}

export function useIngredients(enabled: boolean) {
  return useQuery({
    queryKey: ["ingredients"],
    queryFn: () => api<Ingredient[]>("/api/kitchen/ingredients"),
    enabled,
  });
}

export function useSetIngredient() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ name, available }: { name: string; available: boolean }) =>
      api<Ingredient>(`/api/kitchen/ingredients/${name}`, { method: "PUT", body: JSON.stringify({ available }) }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["ingredients"] }),
  });
}
