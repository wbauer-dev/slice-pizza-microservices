import { useTranslation } from "react-i18next";
import { Badge, type BadgeProps } from "../../components/ui/badge";
import type { OrderStatus } from "./ordersApi";

const TONES: Record<OrderStatus, BadgeProps["tone"]> = {
  PAYMENT_PENDING: "neutral",
  PAID: "lime",
  PREPARING: "hot",
  BAKED: "brand",
  OUT_FOR_DELIVERY: "brand",
  DELIVERED: "green",
  REFUND_PENDING: "neutral",
  CANCELLED: "dark",
};

export function OrderStatusBadge({ status }: { status: OrderStatus }) {
  const { t } = useTranslation();
  const active = status !== "DELIVERED" && status !== "CANCELLED";
  return (
    <Badge tone={TONES[status]}>
      {active && <span className="size-1.5 animate-pulse rounded-full bg-current" aria-hidden />}
      {t(`status.${status}`)}
    </Badge>
  );
}
