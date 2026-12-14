import { create } from "zustand";
import { persist } from "zustand/middleware";

/** Per pizza; the order service rejects larger quantities (PlaceOrderRequest.Line @Max(10)). */
export const MAX_PER_PIZZA = 10;

type CartState = {
  /** pizzaId → quantity */
  items: Record<string, number>;
  open: boolean;
  add: (pizzaId: string) => void;
  decrement: (pizzaId: string) => void;
  clear: () => void;
  setOpen: (open: boolean) => void;
};

/** The cart lives in the browser (localStorage); prices always come from the current menu. */
export const useCart = create<CartState>()(
  persist(
    (set) => ({
      items: {},
      open: false,
      add: (pizzaId) =>
        set((s) => ({ items: { ...s.items, [pizzaId]: Math.min((s.items[pizzaId] ?? 0) + 1, MAX_PER_PIZZA) } })),
      decrement: (pizzaId) =>
        set((s) => {
          const { [pizzaId]: quantity = 0, ...rest } = s.items;
          return { items: quantity > 1 ? { ...rest, [pizzaId]: quantity - 1 } : rest };
        }),
      clear: () => set({ items: {} }),
      setOpen: (open) => set({ open }),
    }),
    {
      name: "slice.cart",
      partialize: (s) => ({ items: s.items }),
      // carts saved before the cap existed may hold more than the order service accepts
      merge: (persisted, current) => {
        const items = (persisted as Partial<CartState> | undefined)?.items ?? {};
        const capped = Object.fromEntries(Object.entries(items).map(([id, n]) => [id, Math.min(n, MAX_PER_PIZZA)]));
        return { ...current, items: capped };
      },
    },
  ),
);

export function useCartCount() {
  return useCart((s) => Object.values(s.items).reduce((sum, n) => sum + n, 0));
}
