// ── Matter Status ──
export type MatterStatus =
  | "open"
  | "in-progress"
  | "pending-docs"
  | "ready"
  | "submitted"
  | "closed";

// ── Party Roles ──
export type MatterPartyRole =
  | "primary_applicant"
  | "sponsor"
  | "sponsor_contact"
  | "billing_contact"
  | "legal_representative"
  | "caseworker"
  | "referring_agent";

export type ApplicationPartyRole =
  | "applicant"
  | "sponsor"
  | "dependant"
  | "financial_sponsor"
  | "host"
  | "referee";

export type DependantRelationship =
  | "spouse"
  | "child_under_18"
  | "child_over_18"
  | "parent"
  | "other";

export interface MatterParty {
  role: MatterPartyRole;
  personName?: string;
  personEmail?: string;
  orgName?: string;
}

export interface ApplicationParty {
  role: ApplicationPartyRole;
  personName?: string;
  personEmail?: string;
  orgName?: string;
  relationship?: DependantRelationship;
}

// ── Application ──
export type ApplicationType =
  | "initial"
  | "extension"
  | "switch"
  | "change_of_employment";

export type ApplicationStatus =
  | "draft"
  | "in-progress"
  | "pending-docs"
  | "ready"
  | "submitted"
  | "approved"
  | "refused";

export interface Application {
  id: string;
  reference: string;
  applicationType: ApplicationType;
  visaRoute: string;
  status: ApplicationStatus;
  applicantName: string;
  leadApplicationId: string | null;
  parties: ApplicationParty[];
  createdAt: string;
  updatedAt: string;
}

// ── Matter ──
export interface Matter {
  id: string;
  reference: string;
  caseType: string;
  immigrationRoute: string;
  applicantName: string;
  applicantEmail: string;
  sponsorName?: string;
  status: MatterStatus;
  assignedLawyerId: string | null;
  assignedCaseworkerId: string | null;
  notes: string;
  parties: MatterParty[];
  applications: Application[];
  createdAt: string;
  updatedAt: string;
}

export type MatterFilterTab = "all" | MatterStatus;
export type MatterSortOrder = "newest" | "oldest";
