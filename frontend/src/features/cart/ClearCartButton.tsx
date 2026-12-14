import { Trash2 } from "lucide-react";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Button } from "../../components/ui/button";
import { cn } from "../../lib/utils";
import { useCart } from "./cartStore";

/** "Empty cart" with an inline confirmation, so one stray click does not throw the order away. */
export function ClearCartButton({ disabled, className }: { disabled?: boolean; className?: string }) {
  const { t } = useTranslation();
  const clear = useCart((s) => s.clear);
  const [confirming, setConfirming] = useState(false);

  if (confirming && !disabled) {
    return (
      <div className={cn("flex items-center justify-between gap-2 text-sm", className)}>
        <span className="font-semibold text-crust">{t("cart.clearConfirm")}</span>
        <div className="flex gap-1">
          <Button variant="ghost" size="sm" onClick={() => setConfirming(false)}>
            {t("cart.clearKeep")}
          </Button>
          <Button
            variant="ghost"
            size="sm"
            className="text-brand-700"
            onClick={() => {
              clear();
              setConfirming(false);
            }}
          >
            <Trash2 />
            {t("cart.clearYes")}
          </Button>
        </div>
      </div>
    );
  }

  return (
    <Button
      variant="ghost"
      size="sm"
      className={cn("w-full text-stone-500", className)}
      disabled={disabled}
      onClick={() => setConfirming(true)}
    >
      <Trash2 />
      {t("cart.clear")}
    </Button>
  );
}
