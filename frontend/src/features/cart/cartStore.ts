import { create } from "zustand";
import { persist } from "zustand/middleware";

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
      add: (pizzaId) => set((s) => ({ items: { ...s.items, [pizzaId]: (s.items[pizzaId] ?? 0) + 1 } })),
      decrement: (pizzaId) =>
        set((s) => {
          const { [pizzaId]: quantity = 0, ...rest } = s.items;
          return { items: quantity > 1 ? { ...rest, [pizzaId]: quantity - 1 } : rest };
        }),
      clear: () => set({ items: {} }),
      setOpen: (open) => set({ open }),
    }),
    { name: "slice.cart", partialize: (s) => ({ items: s.items }) },
  ),
);

export function useCartCount() {
  return useCart((s) => Object.values(s.items).reduce((sum, n) => sum + n, 0));
}
