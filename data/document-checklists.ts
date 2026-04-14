import type { VisaType } from "@/types";

// A single required document in the per-visa document checklist.
// `matchTags` lists the DocumentGroup.tag values that satisfy this item —
// matching is normalized (lowercase, whitespace/dash/underscore stripped)
// via `normalizeChecklistTag` so minor casing differences don't break it.
export interface DocumentChecklistItem {
  id: string;
  label: string;
  description?: string;
  isRequired: boolean;
  matchTags: string[];
}

// A grouping of related checklist items (e.g., "Identity", "Relationship Evidence").
export interface DocumentChecklistSection {
  id: string;
  title: string;
  items: DocumentChecklistItem[];
}

// Shared tag normalization — mirrors the pattern used in case-detail-store
// so checklist matching stays consistent with the rest of the codebase.
export function normalizeChecklistTag(s: string): string {
  return s.toLowerCase().replace(/[\s\-_&]/g, "");
}

// AU Partner Visa (subclass 820/801) — onshore partner visa checklist.
// 5 sections, 14 items. Tags map to the existing DOCUMENT_CATEGORY_SUGGESTIONS
// vocabulary so matching works out of the box when paralegals classify files
// into the standard categories.
const AU_PARTNER_CHECKLIST: DocumentChecklistSection[] = [
  {
    id: "identity",
    title: "Identity",
    items: [
      {
        id: "au-partner.applicant-passport",
        label: "Applicant passport",
        description: "Bio page + any pages with visas or stamps",
        isRequired: true,
        matchTags: ["Passport"],
      },
      {
        id: "au-partner.applicant-national-id",
        label: "National identity document",
        description: "Government-issued ID from country of citizenship",
        isRequired: true,
        matchTags: ["Identity Documents"],
      },
      {
        id: "au-partner.applicant-birth-certificate",
        label: "Birth certificate",
        description: "Full birth certificate showing both parents",
        isRequired: true,
        matchTags: ["Birth & Name Records"],
      },
    ],
  },
  {
    id: "relationship",
    title: "Relationship Evidence",
    items: [
      {
        id: "au-partner.marriage-or-registration-cert",
        label: "Marriage / relationship registration certificate",
        description: "Or de facto relationship registration if unmarried",
        isRequired: true,
        matchTags: ["Relationship Evidence"],
      },
      {
        id: "au-partner.cohabitation-proof",
        label: "Joint lease, mortgage or utility bills",
        description: "Evidence you share a residence",
        isRequired: true,
        matchTags: ["Housing Evidence", "Utility Bill"],
      },
      {
        id: "au-partner.joint-finances",
        label: "Joint bank statements",
        description: "Shared financial commitments or joint accounts",
        isRequired: true,
        matchTags: ["Bank Statements", "Bank Statement"],
      },
      {
        id: "au-partner.communication-records",
        label: "Communication history",
        description: "Messages, call logs, or emails across separations",
        isRequired: false,
        matchTags: ["Email Correspondence"],
      },
      {
        id: "au-partner.form-888-witness",
        label: "Form 888 statutory declarations",
        description: "At least 2 witnesses (Australian citizens or PRs)",
        isRequired: false,
        matchTags: ["Supporting Statement", "Legal Correspondence"],
      },
    ],
  },
  {
    id: "sponsor",
    title: "Sponsor Documents",
    items: [
      {
        id: "au-partner.sponsor-passport-or-citizenship",
        label: "Sponsor passport or citizenship certificate",
        description: "Proof of Australian citizenship or PR status",
        isRequired: true,
        matchTags: ["Sponsorship Documents"],
      },
      {
        id: "au-partner.sponsor-residence-proof",
        label: "Sponsor proof of Australian residence",
        description: "Driver licence, utility bills or rental agreement",
        isRequired: true,
        matchTags: ["Sponsorship Documents", "Housing Evidence"],
      },
    ],
  },
  {
    id: "health-character",
    title: "Health & Character",
    items: [
      {
        id: "au-partner.police-clearance",
        label: "Police clearance certificates",
        description: "From every country lived in for 12+ months in the last 10 years",
        isRequired: true,
        matchTags: ["Police & Character"],
      },
      {
        id: "au-partner.medical-examination",
        label: "Medical examination (Form 26 / 160)",
        description: "Panel doctor examination via Bupa Medical Visa Services",
        isRequired: true,
        matchTags: ["Medical Evidence"],
      },
    ],
  },
  {
    id: "forms",
    title: "Forms",
    items: [
      {
        id: "au-partner.form-47sp",
        label: "Form 47SP",
        description: "Application for migration to Australia by a partner",
        isRequired: true,
        matchTags: ["Other Documents"],
      },
      {
        id: "au-partner.form-40sp",
        label: "Form 40SP",
        description: "Sponsorship for a partner to migrate to Australia",
        isRequired: true,
        matchTags: ["Other Documents"],
      },
    ],
  },
];

// Per-visa checklist registry. Only AU Partner is populated in v1;
// other visa types fall back to the current unclassified-only sidebar layout.
export const DOCUMENT_CHECKLISTS: Partial<Record<VisaType, DocumentChecklistSection[]>> = {
  "au-partner": AU_PARTNER_CHECKLIST,
};

export function getDocumentChecklistForVisa(
  visaType: VisaType | null,
): DocumentChecklistSection[] | undefined {
  if (!visaType) return undefined;
  return DOCUMENT_CHECKLISTS[visaType];
}

// Count total items in a checklist (for the header "N/M" counter).
export function countChecklistItems(
  sections: DocumentChecklistSection[] | undefined,
): number {
  if (!sections) return 0;
  return sections.reduce((sum, s) => sum + s.items.length, 0);
}
