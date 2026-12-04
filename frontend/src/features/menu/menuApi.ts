import { useQuery } from "@tanstack/react-query";
import { api } from "../../lib/api";
import type { Localized } from "../../lib/utils";

export type Pizza = {
  id: string;
  name: Localized;
  description: Localized;
  priceCents: number;
  toppings: string[];
  tags: string[];
  available: boolean;
  /** Toppings the kitchen ran out of (the reason a pizza is sold out). */
  missingIngredients: string[];
};

export function useMenu() {
  return useQuery({
    queryKey: ["menu"],
    queryFn: () => api<Pizza[]>("/api/menu"),
    staleTime: 15_000, // stock changes reach the menu through the catalog; refetch fairly often
    retry: 1,
  });
}
