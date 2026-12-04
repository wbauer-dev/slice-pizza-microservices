import { useQuery } from "@tanstack/react-query";
import { api } from "./api";

/** Runtime configuration from the gateway (GET /api/config), e.g. which map tiles to use. */
export type AppConfig = { map: { tileUrl: string; attribution: string } };

export function useAppConfig() {
  return useQuery({ queryKey: ["config"], queryFn: () => api<AppConfig>("/api/config"), staleTime: Infinity, retry: 1 });
}
