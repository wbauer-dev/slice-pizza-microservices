import i18n from "i18next";
import LanguageDetector from "i18next-browser-languagedetector";
import { initReactI18next, useTranslation } from "react-i18next";
import de from "./de.json";
import en from "./en.json";

export const LANGUAGES = ["de", "en"] as const;
export type Lang = (typeof LANGUAGES)[number];

i18n
  .use(LanguageDetector)
  .use(initReactI18next)
  .init({
    resources: { de: { translation: de }, en: { translation: en } },
    supportedLngs: LANGUAGES,
    nonExplicitSupportedLngs: true, // de-AT, de-DE → de
    load: "languageOnly",
    fallbackLng: "en",
    detection: {
      order: ["localStorage", "navigator"],
      lookupLocalStorage: "slice.lang",
      caches: ["localStorage"],
    },
    interpolation: { escapeValue: false }, // React escapes already
  });

const syncDocument = (lng: string) => {
  document.documentElement.lang = lng;
  document.title = i18n.t("meta.title");
};
i18n.on("languageChanged", syncDocument);
syncDocument(i18n.resolvedLanguage ?? "en");

/** The active app language, narrowed to the languages we ship. */
export function useLang(): Lang {
  const { i18n: instance } = useTranslation();
  return instance.resolvedLanguage === "de" ? "de" : "en";
}

export default i18n;
