"use client";

import { useMemo, useState, useRef, useEffect } from "react";
import Link from "next/link";
import {
  Plus,
  FolderOpen,
  Clock,
  Layers,
  ArrowUpDown,
  MoreVertical,
  Trash2,
  Settings,
} from "lucide-react";
import { useMatterStore } from "@/store/matter-store";
import { Badge } from "@/components/ui/custom-badge";
import { MATTER_STATUSES, ROUTES } from "@/data/constants";
import { MOCK_USERS } from "@/data/users";
import { formatDate } from "@/lib/utils";
import { CreateMatterModal } from "@/components/matters/CreateMatterModal";
import type { Matter, MatterFilterTab } from "@/types/matter";

const FILTER_TABS: { value: MatterFilterTab; label: string }[] = [
  { value: "all", label: "All" },
  { value: "open", label: "Open" },
  { value: "in-progress", label: "In Progress" },
  { value: "pending-docs", label: "Pending Docs" },
  { value: "submitted", label: "Submitted" },
];

export default function MattersPage() {
  const filterTab = useMatterStore((s) => s.filterTab);
  const sortOrder = useMatterStore((s) => s.sortOrder);
  const setFilterTab = useMatterStore((s) => s.setFilterTab);
  const setSortOrder = useMatterStore((s) => s.setSortOrder);
  const deleteMatter = useMatterStore((s) => s.deleteMatter);
  const getFilteredMatters = useMatterStore((s) => s.getFilteredMatters);
  const getStats = useMatterStore((s) => s.getStats);

  const filteredMatters = useMemo(() => getFilteredMatters(), [getFilteredMatters]);
  const stats = useMemo(() => getStats(), [getStats]);

  const [showCreateModal, setShowCreateModal] = useState(false);

  return (
    <div className="h-full bg-[#F8FAFC]">
      {/* Header */}
      <div className="sticky top-0 z-10 bg-[#F8FAFC] border-b border-gray-100">
        <div className="px-8 py-4">
          <div className="flex items-center justify-between">
            <h1 className="text-xl font-semibold text-gray-900">Matters</h1>
            <button
              onClick={() => setShowCreateModal(true)}
              className="flex items-center gap-2 px-4 py-2.5 bg-[#0E4369] hover:bg-[#0B3654] text-white text-sm font-medium rounded-lg transition-colors shadow-sm"
            >
              <Plus className="w-4 h-4" />
              New Matter
            </button>
          </div>
        </div>
      </div>

      <div className="px-8 py-6 space-y-6">
        {/* Stats Row */}
        <div className="grid grid-cols-3 gap-4">
          <StatCard
            icon={<FolderOpen className="size-5 text-amber-600" />}
            label="Open"
            value={stats.open}
            bgColor="bg-amber-50"
          />
          <StatCard
            icon={<Clock className="size-5 text-blue-600" />}
            label="In Progress"
            value={stats.inProgress}
            bgColor="bg-blue-50"
          />
          <StatCard
            icon={<Layers className="size-5 text-violet-600" />}
            label="Total Matters"
            value={stats.total}
            bgColor="bg-violet-50"
          />
        </div>

        {/* Filter & Sort */}
        <div className="flex items-center justify-between">
          <div className="flex items-center gap-1 bg-stone-100 rounded-lg p-1">
            {FILTER_TABS.map((tab) => (
              <button
                key={tab.value}
                onClick={() => setFilterTab(tab.value)}
                className={`px-3 py-1.5 text-sm font-medium rounded-md transition-colors ${
                  filterTab === tab.value
                    ? "bg-white text-stone-900 shadow-sm"
                    : "text-stone-500 hover:text-stone-700"
                }`}
              >
                {tab.label}
              </button>
            ))}
          </div>

          <button
            onClick={() =>
              setSortOrder(sortOrder === "newest" ? "oldest" : "newest")
            }
            className="flex items-center gap-1.5 text-sm text-stone-500 hover:text-stone-700 transition-colors"
          >
            <ArrowUpDown className="size-4" />
            {sortOrder === "newest" ? "Newest first" : "Oldest first"}
          </button>
        </div>

        {/* Matter Cards */}
        {filteredMatters.length === 0 ? (
          <EmptyState onCreateMatter={() => setShowCreateModal(true)} />
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
            {filteredMatters.map((matter) => (
              <MatterCard
                key={matter.id}
                matter={matter}
                onDelete={deleteMatter}
              />
            ))}
          </div>
        )}
      </div>

      <CreateMatterModal
        isOpen={showCreateModal}
        onClose={() => setShowCreateModal(false)}
      />
    </div>
  );
}

function StatCard({
  icon,
  label,
  value,
  bgColor,
}: {
  icon: React.ReactNode;
  label: string;
  value: number;
  bgColor: string;
}) {
  return (
    <div className="bg-white rounded-xl border border-stone-200 p-4 flex items-center gap-4">
      <div
        className={`size-10 rounded-lg ${bgColor} flex items-center justify-center`}
      >
        {icon}
      </div>
      <div>
        <p className="text-xs text-stone-500">{label}</p>
        <p className="text-2xl font-semibold text-stone-800 tabular-nums">
          {value}
        </p>
      </div>
    </div>
  );
}

function MatterCard({
  matter,
  onDelete,
}: {
  matter: Matter;
  onDelete: (id: string) => void;
}) {
  const [showMenu, setShowMenu] = useState(false);
  const menuRef = useRef<HTMLDivElement>(null);
  const statusConfig = MATTER_STATUSES[matter.status];
  const lawyer = matter.assignedLawyerId
    ? MOCK_USERS.find((u) => u.id === matter.assignedLawyerId)
    : null;

  useEffect(() => {
    function handleClickOutside(event: MouseEvent) {
      if (menuRef.current && !menuRef.current.contains(event.target as Node)) {
        setShowMenu(false);
      }
    }
    document.addEventListener("mousedown", handleClickOutside);
    return () => document.removeEventListener("mousedown", handleClickOutside);
  }, []);

  return (
    <Link href={ROUTES.MATTER_DETAIL(matter.id)} className="group bg-white rounded-xl border border-stone-200 hover:border-stone-300 hover:shadow-sm transition-all p-5 flex flex-col min-h-[160px]">
      {/* Top: Badges + Menu */}
      <div className="flex items-center justify-between mb-auto">
        <div className="flex items-center gap-2">
          <Badge variant={statusConfig.variant as "warning" | "info" | "success" | "default"}>
            {statusConfig.label}
          </Badge>
          <span className="text-[11px] font-mono text-stone-400">
            {matter.reference}
          </span>
        </div>
        <div className="relative" ref={menuRef}>
          <button
            onClick={() => setShowMenu(!showMenu)}
            className="p-1.5 rounded-lg hover:bg-gray-50 transition-colors"
          >
            <MoreVertical className="w-4 h-4 text-stone-400" />
          </button>
          {showMenu && (
            <div className="absolute right-0 top-full mt-1 w-40 bg-white rounded-lg shadow-lg border border-gray-100 py-1 z-50">
              <button
                onClick={() => {
                  setShowMenu(false);
                  if (confirm("Delete this matter?")) onDelete(matter.id);
                }}
                className="w-full px-4 py-2 text-left text-sm text-red-600 hover:bg-red-50 flex items-center gap-2 transition-colors"
              >
                <Trash2 className="w-4 h-4" />
                Delete
              </button>
            </div>
          )}
        </div>
      </div>

      {/* Applicant Name */}
      <div className="mt-4">
        <h3 className="text-base font-semibold text-gray-900 truncate">
          {matter.applicantName}
        </h3>
        <p className="text-sm text-stone-500 truncate mt-0.5">
          {matter.caseType}
          {matter.sponsorName && ` · ${matter.sponsorName}`}
        </p>
      </div>

      {/* Footer */}
      <div className="flex items-center justify-between mt-4 pt-3 border-t border-gray-50 text-xs text-stone-400">
        <span>
          {lawyer ? lawyer.name : <span className="text-amber-500">Unassigned</span>}
        </span>
        <span>{formatDate(matter.createdAt, "short")}</span>
      </div>
    </Link>
  );
}

function EmptyState({ onCreateMatter }: { onCreateMatter: () => void }) {
  return (
    <div className="text-center py-16">
      <div className="size-12 rounded-xl bg-stone-100 flex items-center justify-center mx-auto mb-3">
        <Layers className="size-6 text-stone-400" />
      </div>
      <p className="text-sm font-medium text-stone-700">No matters yet</p>
      <p className="text-xs text-stone-400 mt-1 mb-4">
        Create a matter manually or convert from the intake queue
      </p>
      <button
        onClick={onCreateMatter}
        className="inline-flex items-center gap-2 px-4 py-2.5 bg-[#0E4369] hover:bg-[#0B3654] text-white text-sm font-medium rounded-lg transition-colors"
      >
        <Plus className="w-4 h-4" />
        New Matter
      </button>
    </div>
  );
}
