import type { TFunction } from "i18next";
import { ApiError } from "./api";

/** Maps RFC 9457 problem types from the backend to translated messages. */
export function problemMessage(error: unknown, t: TFunction): string {
  if (!(error instanceof ApiError)) return t("errors.generic");
  switch (error.problem?.type) {
    case "urn:slice:order:catalog-unavailable":
    case "urn:slice:gateway:service-unavailable":
      return t("errors.unavailable");
    case "urn:slice:order:pizza-unavailable":
      return t("errors.pizzaUnavailable");
  }
  if (error.status === 401) return t("errors.loginRequired");
  if (error.status === 403) return t("errors.forbidden");
  return t("errors.generic");
}
