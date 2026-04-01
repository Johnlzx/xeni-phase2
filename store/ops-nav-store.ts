import { create } from "zustand";

export type OpsMenuItem = "workspaces" | "form-accuracy";

interface OpsNavState {
  activeMenu: OpsMenuItem;
  setActiveMenu: (item: OpsMenuItem) => void;
}

export const useOpsNavStore = create<OpsNavState>()((set) => ({
  activeMenu: "workspaces",
  setActiveMenu: (item) => set({ activeMenu: item }),
}));
