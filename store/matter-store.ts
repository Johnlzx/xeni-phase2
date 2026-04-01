import { create } from "zustand";
import { devtools } from "zustand/middleware";
import { MOCK_MATTERS } from "@/data/matter-mock-data";
import type { Matter, MatterStatus, MatterFilterTab, MatterSortOrder } from "@/types/matter";

interface MatterStore {
  matters: Matter[];
  filterTab: MatterFilterTab;
  sortOrder: MatterSortOrder;

  setFilterTab: (tab: MatterFilterTab) => void;
  setSortOrder: (order: MatterSortOrder) => void;
  addMatter: (matter: Matter) => void;
  deleteMatter: (matterId: string) => void;
  updateMatterStatus: (matterId: string, status: MatterStatus) => void;

  getFilteredMatters: () => Matter[];
  getStats: () => { open: number; inProgress: number; total: number };
}

let matterSeq = 150;

export function generateMatterReference(): string {
  matterSeq++;
  return `MTR-2026-0${matterSeq}`;
}

export const useMatterStore = create<MatterStore>()(
  devtools((set, get) => ({
    matters: [...MOCK_MATTERS],
    filterTab: "all",
    sortOrder: "newest",

    setFilterTab: (tab) => set({ filterTab: tab }),
    setSortOrder: (order) => set({ sortOrder: order }),

    addMatter: (matter) =>
      set((state) => ({ matters: [matter, ...state.matters] })),

    deleteMatter: (matterId) =>
      set((state) => ({
        matters: state.matters.filter((m) => m.id !== matterId),
      })),

    updateMatterStatus: (matterId, status) =>
      set((state) => ({
        matters: state.matters.map((m) =>
          m.id === matterId ? { ...m, status, updatedAt: new Date().toISOString() } : m,
        ),
      })),

    getFilteredMatters: () => {
      const { matters, filterTab, sortOrder } = get();
      let filtered = filterTab === "all"
        ? matters
        : matters.filter((m) => m.status === filterTab);
      filtered = [...filtered].sort((a, b) => {
        const dateA = new Date(a.createdAt).getTime();
        const dateB = new Date(b.createdAt).getTime();
        return sortOrder === "newest" ? dateB - dateA : dateA - dateB;
      });
      return filtered;
    },

    getStats: () => {
      const { matters } = get();
      return {
        open: matters.filter((m) => m.status === "open").length,
        inProgress: matters.filter((m) => m.status === "in-progress").length,
        total: matters.length,
      };
    },
  })),
);
