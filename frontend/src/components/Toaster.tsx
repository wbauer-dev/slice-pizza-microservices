import { X } from "lucide-react";
import { useEffect } from "react";
import { useTranslation } from "react-i18next";
import { Link } from "react-router";
import { cn } from "../lib/utils";
import { useToasts, type Toast } from "../lib/toast";

export function Toaster() {
  const toasts = useToasts((s) => s.toasts);
  return (
    <div aria-live="polite" className="pointer-events-none fixed bottom-4 right-4 z-[60] flex w-80 flex-col gap-2">
      {toasts.map((toast) => (
        <ToastItem key={toast.id} toast={toast} />
      ))}
    </div>
  );
}

function ToastItem({ toast }: { toast: Toast }) {
  const { t } = useTranslation();
  const dismiss = useToasts((s) => s.dismiss);
  useEffect(() => {
    const timer = setTimeout(() => dismiss(toast.id), 5000);
    return () => clearTimeout(timer);
  }, [toast.id, dismiss]);

  const body = (
    <>
      <p className="font-semibold">{toast.title}</p>
      {toast.description && <p className="text-sm opacity-75">{toast.description}</p>}
    </>
  );
  return (
    <div
      className={cn(
        "pointer-events-auto flex animate-toast-in items-start gap-3 rounded-2xl px-4 py-3 shadow-xl ring-1",
        toast.tone === "error" ? "bg-brand-700 text-white ring-brand-800" : "bg-crust text-cream ring-black/10",
      )}
    >
      <div className="min-w-0 flex-1">
        {toast.href ? (
          <Link to={toast.href} onClick={() => dismiss(toast.id)} className="block hover:underline">
            {body}
          </Link>
        ) : (
          body
        )}
      </div>
      <button type="button" onClick={() => dismiss(toast.id)} className="opacity-60 hover:opacity-100" aria-label={t("common.close")}>
        <X className="size-4" />
      </button>
    </div>
  );
}
