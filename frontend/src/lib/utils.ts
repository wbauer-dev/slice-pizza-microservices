import { clsx, type ClassValue } from "clsx";
import { twMerge } from "tailwind-merge";
import type { Lang } from "../i18n";

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs));
}

/** A text the backend delivers in several languages, e.g. {"de": "…", "en": "…"}. */
export type Localized = Record<string, string>;

export function pick(text: Localized, lang: Lang): string {
  return text[lang] ?? text.en ?? Object.values(text)[0] ?? "";
}

const LOCALE: Record<Lang, string> = { de: "de-AT", en: "en-GB" };

export function formatPrice(cents: number, lang: Lang): string {
  return new Intl.NumberFormat(LOCALE[lang], { style: "currency", currency: "EUR" }).format(cents / 100);
}
