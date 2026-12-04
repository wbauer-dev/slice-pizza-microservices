import { useTranslation } from "react-i18next";
import { Link } from "react-router";
import { cn } from "../lib/utils";
import { PizzaIllustration } from "./PizzaIllustration";
import { buttonVariants } from "./ui/button";

export function NotFound() {
  const { t } = useTranslation();
  return (
    <div className="mx-auto flex max-w-md flex-col items-center px-4 py-24 text-center">
      <PizzaIllustration toppings={["cream"]} seed="404" className="size-32 opacity-80" />
      <h1 className="mt-6 font-display text-3xl font-bold text-crust">{t("notFound.title")}</h1>
      <Link to="/" className={cn(buttonVariants({ variant: "secondary" }), "mt-6")}>
        {t("notFound.back")}
      </Link>
    </div>
  );
}
