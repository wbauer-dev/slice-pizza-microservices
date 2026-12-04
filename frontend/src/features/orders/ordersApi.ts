import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api } from "../../lib/api";
import type { Localized } from "../../lib/utils";

export type OrderStatus =
  | "PAYMENT_PENDING"
  | "PAID"
  | "PREPARING"
  | "BAKED"
  | "OUT_FOR_DELIVERY"
  | "DELIVERED"
  | "REFUND_PENDING"
  | "CANCELLED";

export type CancelReason = "PAYMENT_DECLINED" | "KITCHEN_REJECTED";
export type PaymentMethod = "CARD_OK" | "CARD_DECLINED";
export type Address = { label: string; lat: number; lng: number };

export type Order = {
  id: string;
  status: OrderStatus;
  cancelReason: CancelReason | null;
  missingIngredients: string[] | null;
  customerName: string;
  items: { pizzaId: string; name: Localized; toppings: string[]; unitPriceCents: number; quantity: number }[];
  totalCents: number;
  paymentMethod: PaymentMethod;
  address: Address;
  courierName: string | null;
  createdAt: string;
  history: { status: OrderStatus; at: string }[];
};

/** Payload of the "order.status-changed" event. */
export type OrderStatusChanged = {
  orderId: string;
  customerId: string;
  status: OrderStatus;
  previousStatus: OrderStatus | null;
  cancelReason: CancelReason | null;
  at: string;
};

export type PlaceOrder = {
  items: { pizzaId: string; quantity: number }[];
  address: Address;
  paymentMethod: PaymentMethod;
};

export function useOrder(id: string | undefined) {
  return useQuery({
    queryKey: ["order", id],
    queryFn: () => api<Order>(`/api/orders/${id}`),
    enabled: !!id,
  });
}

export function useOrders(enabled: boolean) {
  return useQuery({ queryKey: ["orders"], queryFn: () => api<Order[]>("/api/orders"), enabled });
}

export function usePlaceOrder() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (order: PlaceOrder) => api<Order>("/api/orders", { method: "POST", body: JSON.stringify(order) }),
    onSuccess: (order) => {
      queryClient.setQueryData(["order", order.id], order);
      queryClient.invalidateQueries({ queryKey: ["orders"] });
    },
  });
}

export const ACTIVE_STATUSES: OrderStatus[] = ["PAYMENT_PENDING", "PAID", "PREPARING", "BAKED", "OUT_FOR_DELIVERY", "REFUND_PENDING"];
