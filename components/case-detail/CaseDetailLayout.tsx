"use client";

import { useEffect } from "react";
import { CaseDetailContentHeader } from "./CaseDetailContentHeader";
import { CaseDetailContent } from "./CaseDetailContent";
import { useCaseDetailStore } from "@/store/case-detail-store";

interface CaseDetailLayoutProps {
  caseId: string;
}

export function CaseDetailLayout({ caseId }: CaseDetailLayoutProps) {
  const setCaseId = useCaseDetailStore((state) => state.setCaseId);

  useEffect(() => {
    setCaseId(caseId);
  }, [caseId, setCaseId]);

  return (
    <div className="h-full w-full flex flex-col bg-stone-50">
      <CaseDetailContentHeader />
      <main className="flex-1 overflow-auto">
        <CaseDetailContent />
      </main>
    </div>
  );
}
