import { create } from "zustand";
import { devtools } from "zustand/middleware";
import { MOCK_INTAKES } from "@/data/intake-mock-data";
import type {
  IntakeItem,
  IntakeStatus,
  IntakeFilterTab,
  IntakeSortOrder,
  IntakeStats,
} from "@/types/intake";

interface IntakeStore {
  intakes: IntakeItem[];
  filterTab: IntakeFilterTab;
  sortOrder: IntakeSortOrder;
  selectedIds: string[];
  activeIntakeId: string | null;

  setFilterTab: (tab: IntakeFilterTab) => void;
  setSortOrder: (order: IntakeSortOrder) => void;
  setActiveIntakeId: (id: string | null) => void;
  toggleSelected: (id: string) => void;
  selectAll: () => void;
  clearSelection: () => void;
  batchAssignLawyer: (lawyerId: string) => void;
  updateNotes: (intakeId: string, notes: string) => void;
  convertToMatter: (intakeId: string) => void;
  requestClarification: (intakeId: string) => void;
  rejectEnquiry: (intakeId: string) => void;

  getFilteredIntakes: () => IntakeItem[];
  getStats: () => IntakeStats;
}

export const useIntakeStore = create<IntakeStore>()(
  devtools((set, get) => ({
    intakes: [...MOCK_INTAKES],
    filterTab: "all",
    sortOrder: "newest",
    selectedIds: [],
    activeIntakeId: null,

    setFilterTab: (tab) => set({ filterTab: tab, selectedIds: [] }),
    setSortOrder: (order) => set({ sortOrder: order }),
    setActiveIntakeId: (id) => set({ activeIntakeId: id }),

    toggleSelected: (id) =>
      set((state) => {
        const exists = state.selectedIds.includes(id);
        return {
          selectedIds: exists
            ? state.selectedIds.filter((sid) => sid !== id)
            : [...state.selectedIds, id],
        };
      }),

    selectAll: () => {
      const filtered = get().getFilteredIntakes();
      set({ selectedIds: filtered.map((i) => i.id) });
    },

    clearSelection: () => set({ selectedIds: [] }),

    batchAssignLawyer: (lawyerId) =>
      set((state) => ({
        intakes: state.intakes.map((i) =>
          state.selectedIds.includes(i.id)
            ? { ...i, assignedLawyerId: lawyerId }
            : i,
        ),
        selectedIds: [],
      })),

    updateNotes: (intakeId, notes) =>
      set((state) => ({
        intakes: state.intakes.map((i) =>
          i.id === intakeId ? { ...i, notes } : i,
        ),
      })),

    convertToMatter: (intakeId) =>
      set((state) => ({
        intakes: state.intakes.filter((i) => i.id !== intakeId),
        activeIntakeId:
          state.activeIntakeId === intakeId ? null : state.activeIntakeId,
      })),

    requestClarification: (intakeId) =>
      set((state) => ({
        intakes: state.intakes.map((i) =>
          i.id === intakeId
            ? { ...i, status: "clarifying" as IntakeStatus, updatedAt: new Date().toISOString() }
            : i,
        ),
      })),

    rejectEnquiry: (intakeId) =>
      set((state) => ({
        intakes: state.intakes.filter((i) => i.id !== intakeId),
        activeIntakeId:
          state.activeIntakeId === intakeId ? null : state.activeIntakeId,
      })),

    getFilteredIntakes: () => {
      const { intakes, filterTab, sortOrder } = get();
      let filtered = filterTab === "all"
        ? intakes
        : intakes.filter((i) => i.status === filterTab);
      filtered = [...filtered].sort((a, b) => {
        const dateA = new Date(a.enquiry.receivedAt).getTime();
        const dateB = new Date(b.enquiry.receivedAt).getTime();
        return sortOrder === "newest" ? dateB - dateA : dateA - dateB;
      });
      return filtered;
    },

    getStats: () => {
      const { intakes } = get();
      return {
        pending: intakes.filter((i) => i.status === "pending").length,
        clarifying: intakes.filter((i) => i.status === "clarifying").length,
        overdue: intakes.filter((i) => i.status === "overdue").length,
        total: intakes.length,
      };
    },
  })),
);
