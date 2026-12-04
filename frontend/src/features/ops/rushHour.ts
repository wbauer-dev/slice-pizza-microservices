import { api } from "../../lib/api";
import { DEMO_ADDRESSES } from "../checkout/addresses";
import type { Pizza } from "../menu/menuApi";
import type { PlaceOrder } from "../orders/ordersApi";

const pickOne = <T,>(items: T[]) => items[Math.floor(Math.random() * items.length)];

/**
 * Fires a burst of orders through the normal API (as the logged-in admin): random pizzas and addresses,
 * every sixth one with the declined test card. Watch queues, ovens and couriers saturate.
 */
export async function rushHour(menu: Pizza[], count: number, onProgress: (sent: number) => void) {
  const available = menu.filter((p) => p.available);
  if (available.length === 0) return;
  for (let i = 0; i < count; i++) {
    const items = Array.from({ length: 1 + Math.floor(Math.random() * 3) }, () => ({ pizzaId: pickOne(available).id, quantity: 1 }));
    const { district, ...address } = pickOne(DEMO_ADDRESSES);
    const order: PlaceOrder = {
      items,
      address: { ...address, label: `${address.label}, ${district}` },
      paymentMethod: i % 6 === 5 ? "CARD_DECLINED" : "CARD_OK",
    };
    await api("/api/orders", { method: "POST", body: JSON.stringify(order) });
    onProgress(i + 1);
  }
}
