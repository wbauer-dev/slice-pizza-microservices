import type { TFunction } from "i18next";
import type { Lang } from "../i18n";

/** "Mozzarella und Basilikum" / "mozzarella and basil" – translated ingredient names as a natural list. */
export function ingredientList(names: string[] | null | undefined, t: TFunction, lang: Lang): string {
  const translated = (names ?? []).map((name) => t(`ingredients.${name}`, { defaultValue: name }));
  return new Intl.ListFormat(lang === "de" ? "de-AT" : "en-GB", { type: "conjunction" }).format(translated);
}
