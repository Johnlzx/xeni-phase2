"use client";

import { useState, useMemo } from "react";
import { Plus, ChevronRight } from "lucide-react";
import { CaseProfileCard } from "./CaseProfileCard";
import { FileUploadZone } from "./FileUploadZone";
import { ApplicationCard } from "./ApplicationCard";
import { VisaTypeDialog, getVisaConfig } from "./ApplicationCard/VisaTypeDialog";
import { useCaseDetailStore } from "@/store/case-detail-store";
import { cn } from "@/lib/utils";
import type { Application } from "@/types/case-detail";

// Compact application card for multi-app grid view
function CompactApplicationCard({ app, isActive }: { app: Application; isActive: boolean }) {
  const setActiveApplicationId = useCaseDetailStore((state) => state.setActiveApplicationId);
  const setActiveNav = useCaseDetailStore((state) => state.setActiveNav);
  const visaConfig = getVisaConfig(app.visaType);

  const completePercent = useMemo(() => {
    if (app.enhancedChecklistItems.length === 0) return 0;
    const completed = app.enhancedChecklistItems.filter((i) => i.status === "complete").length;
    return Math.round((completed / app.enhancedChecklistItems.length) * 100);
  }, [app.enhancedChecklistItems]);

  const handleClick = () => {
    setActiveApplicationId(app.id);
    setActiveNav("application");
  };

  const phaseLabel = app.lastAnalysisAt
    ? Object.keys(app.questionnaireAnswers).length > 0
      ? "Ready"
      : "Assessment needed"
    : "Draft";

  const phaseColor = app.lastAnalysisAt
    ? Object.keys(app.questionnaireAnswers).length > 0
      ? "text-emerald-600"
      : "text-amber-600"
    : "text-stone-500";

  return (
    <button
      onClick={handleClick}
      className={cn(
        "flex flex-col border rounded-xl p-4 text-left transition-all group",
        isActive
          ? "border-stone-300 bg-stone-50/50"
          : "border-stone-200 hover:border-stone-300 hover:bg-stone-50/30",
      )}
    >
      <div className="flex items-center gap-2 mb-3">
        {visaConfig && (
          <div className={cn("size-8 rounded-lg flex items-center justify-center", visaConfig.bgColor)}>
            <visaConfig.icon size={16} className={visaConfig.color} />
          </div>
        )}
        <div className="min-w-0">
          <div className="text-sm font-semibold text-stone-800 truncate">
            {visaConfig?.shortName || app.visaType}
          </div>
          {app.label && (
            <div className="text-xs text-stone-500 truncate">{app.label}</div>
          )}
        </div>
      </div>

      {/* Progress */}
      <div className="mt-auto">
        <div className="flex items-center justify-between mb-1.5">
          <span className={cn("text-xs font-medium", phaseColor)}>{phaseLabel}</span>
          {completePercent > 0 && (
            <span className="text-xs text-stone-500 tabular-nums">{completePercent}%</span>
          )}
        </div>
        {completePercent > 0 && (
          <div className="h-1.5 rounded-full overflow-hidden bg-stone-200">
            <div
              className="h-full bg-emerald-500 rounded-full transition-all"
              style={{ width: `${completePercent}%` }}
            />
          </div>
        )}
      </div>
    </button>
  );
}

// New Application card - the "+" card in the grid
function NewApplicationCard({ onClick }: { onClick: () => void }) {
  return (
    <button
      onClick={onClick}
      className="flex flex-col items-center justify-center border-2 border-dashed border-stone-200 rounded-xl p-4 text-center hover:border-stone-300 hover:bg-stone-50/50 transition-all group"
    >
      <div className="size-10 rounded-xl bg-stone-100 flex items-center justify-center mb-2 group-hover:bg-stone-200 transition-colors">
        <Plus className="size-5 text-stone-400 group-hover:text-stone-600" />
      </div>
      <span className="text-xs font-medium text-stone-500 group-hover:text-stone-700">
        New Application
      </span>
    </button>
  );
}

export function OverviewPage() {
  const [analysisDialogOpen, setAnalysisDialogOpen] = useState(false);
  const applications = useCaseDetailStore((state) => state.applications);
  const activeApplicationId = useCaseDetailStore((state) => state.activeApplicationId);

  const handleOpenAnalysisDialog = () => {
    setAnalysisDialogOpen(true);
  };

  const showMultiAppGrid = applications.length >= 2;

  return (
    <div className="h-full flex flex-col overflow-hidden">
      <div className="flex-1 flex flex-col px-6 lg:px-10 py-4 gap-4 min-h-0">
        {/* Top Row - Case Notes & Documents (side by side, fixed height) */}
        <div className="shrink-0 grid grid-cols-1 lg:grid-cols-2 gap-4 h-[280px]">
          {/* Case Notes Card */}
          <CaseProfileCard />

          {/* Documents Card */}
          <FileUploadZone />
        </div>

        {/* Bottom Section - Application(s) */}
        <div className="h-1/2 min-h-0">
          {showMultiAppGrid ? (
            /* Multi-application grid */
            <div className="h-full grid grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 gap-3 content-start">
              {applications.map((app) => (
                <CompactApplicationCard
                  key={app.id}
                  app={app}
                  isActive={app.id === activeApplicationId}
                />
              ))}
              <NewApplicationCard onClick={handleOpenAnalysisDialog} />
            </div>
          ) : (
            /* Single application card (current behavior) */
            <ApplicationCard
              onStartAnalysis={handleOpenAnalysisDialog}
              className="h-full"
            />
          )}
        </div>
      </div>

      {/* Analysis / Visa Type Selection Dialog */}
      <VisaTypeDialog open={analysisDialogOpen} onOpenChange={setAnalysisDialogOpen} />
    </div>
  );
}
