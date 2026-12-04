import { create } from "zustand";

export type Toast = {
  id: number;
  title: string;
  description?: string;
  tone?: "default" | "success" | "error";
  href?: string;
};

let nextId = 1;

export const useToasts = create<{
  toasts: Toast[];
  push: (toast: Omit<Toast, "id">) => void;
  dismiss: (id: number) => void;
}>((set) => ({
  toasts: [],
  push: (toast) => set((s) => ({ toasts: [...s.toasts.slice(-3), { ...toast, id: nextId++ }] })),
  dismiss: (id) => set((s) => ({ toasts: s.toasts.filter((t) => t.id !== id) })),
}));
