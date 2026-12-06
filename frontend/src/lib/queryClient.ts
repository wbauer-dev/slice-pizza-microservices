import { MutationCache, QueryCache, QueryClient } from "@tanstack/react-query";
import { ApiError } from "./api";

/** Retrying these cannot help: not logged in, not allowed, or not there. */
const FINAL_STATUSES = new Set([401, 403, 404]);

/**
 * The app's QueryClient. Any 401 means the gateway session is gone (gateway restarted, Keycloak session ended,
 * session expired): re-check /api/me, so the UI switches to "logged out" and role-gated polling stops, instead
 * of failing quietly with a stream of 401s.
 */
export function createQueryClient(): QueryClient {
  const onError = (error: unknown) => {
    if (error instanceof ApiError && error.status === 401) {
      client.invalidateQueries({ queryKey: ["me"] });
    }
  };
  const client: QueryClient = new QueryClient({
    queryCache: new QueryCache({ onError }),
    mutationCache: new MutationCache({ onError }),
    defaultOptions: {
      queries: {
        refetchOnWindowFocus: false,
        retry: (failureCount, error) => !(error instanceof ApiError && FINAL_STATUSES.has(error.status)) && failureCount < 2,
      },
    },
  });
  return client;
}
