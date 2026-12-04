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
};

export function useMenu() {
  return useQuery({
    queryKey: ["menu"],
    queryFn: () => api<Pizza[]>("/api/menu"),
    staleTime: 60_000,
    retry: 1,
  });
}
