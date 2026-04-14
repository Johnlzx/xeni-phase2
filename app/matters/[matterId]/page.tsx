"use client";

import { notFound, useParams } from "next/navigation";
import { getCaseById } from "@/data/cases";
import { CaseDetailLayout } from "@/components/case-detail";

export default function MatterDetailPage() {
  const params = useParams();
  const matterId = params.matterId as string;

  // Validate matter exists (for non-new matters)
  const caseData = getCaseById(matterId);
  if (!caseData && !matterId.startsWith("case-new-")) {
    notFound();
  }

  return <CaseDetailLayout caseId={matterId} />;
}
