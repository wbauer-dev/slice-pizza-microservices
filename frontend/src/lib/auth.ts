import { useQuery } from "@tanstack/react-query";
import { api, xsrfToken } from "./api";
import type { Lang } from "../i18n";

export type Role = "customer" | "kitchen" | "admin";

export type Me = {
  authenticated: boolean;
  id: string | null;
  username: string | null;
  name: string | null;
  email: string | null;
  roles: Role[];
};

/** Who is logged in, according to the gateway session. */
export function useMe() {
  return useQuery({
    queryKey: ["me"],
    queryFn: () => api<Me>("/api/me"),
    staleTime: 5 * 60_000,
    refetchOnWindowFocus: true, // back in the tab: is the session still there?
  });
}

const RETURN_TO = "slice.returnTo";

/**
 * Full-page navigation: the gateway runs the OIDC code flow and redirects back to "/". The page to come
 * back to is remembered in sessionStorage and restored by {@link takeReturnTo}.
 */
export function login(lang: Lang, returnTo?: string) {
  if (returnTo) sessionStorage.setItem(RETURN_TO, returnTo);
  window.location.assign(`/oauth2/authorization/keycloak?lang=${lang}`);
}

export function takeReturnTo(): string | null {
  const path = sessionStorage.getItem(RETURN_TO);
  sessionStorage.removeItem(RETURN_TO);
  return path && path.startsWith("/") && !path.startsWith("//") ? path : null; // app-internal paths only
}

export function hasRole(me: Me | undefined, ...roles: Role[]): boolean {
  return !!me?.authenticated && roles.some((role) => me.roles.includes(role));
}

/** Logout is a POST (CSRF-protected) that ends the gateway session and the Keycloak session. */
export function logout() {
  const form = document.createElement("form");
  form.method = "POST";
  form.action = "/logout";
  const token = xsrfToken();
  if (token) {
    const input = document.createElement("input");
    input.type = "hidden";
    input.name = "_csrf";
    input.value = token;
    form.appendChild(input);
  }
  document.body.appendChild(form);
  form.submit();
}
