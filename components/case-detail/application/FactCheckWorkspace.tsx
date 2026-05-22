"use client";

import {
  useEffect,
  useMemo,
  useRef,
  useState,
  type CSSProperties,
  type ChangeEvent,
  type DragEvent,
  type PointerEvent as ReactPointerEvent,
  type ReactNode,
} from "react";
import {
  AlertCircle,
  AlertTriangle,
  BookOpen,
  CalendarDays,
  CheckCircle2,
  Edit3,
  Eye,
  Fingerprint,
  FileSearch,
  FileText,
  Globe2,
  Info,
  Mail,
  MapPin,
  Phone,
  Play,
  Search,
  Upload,
  UserRound,
} from "lucide-react";
import { cn } from "@/lib/utils";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import {
  useCaseDetailStore,
  useDocumentGroups,
} from "@/store/case-detail-store";
import type {
  Application,
  ClientProfile,
  DocumentFile,
  DocumentGroup,
  EnhancedChecklistItem,
  EnhancedQualityIssue,
  Fact,
  FactConfidence,
  FactProvenance,
  MatterParty,
} from "@/types/case-detail";
import { getVisaConfig } from "./ApplicationLandingPage";

type FactCheckStatus = "verified" | "review" | "missing" | "conflict";
type FactFilter = "all" | "attention" | "verified" | "missing";

type EvidenceContext = {
  key: string;
  fileId?: string;
  fileName: string;
  groupTitle?: string;
  fileType?: DocumentFile["type"];
  size?: string;
  date?: string;
  pageNumbers: number[];
  sourceType: "document" | "questionnaire" | "manual" | "inferred";
  extractedText?: string;
  confidence?: number;
  isAnalyzed?: boolean;
};

type ExtractedEvidenceField = {
  label: string;
  value: string;
};

type FactDefinition = {
  label?: string;
  category: string;
  definition: string;
  formMapping: string;
  legalImpact: string;
  reasoning: string[];
  practiceActions: string[];
};

type FactReviewEntry = {
  id: string;
  type: string;
  label: string;
  value: string | null;
  status: FactCheckStatus;
  confidence: number;
  source: Fact["confidence"] | EnhancedChecklistItem["source"];
  updatedAt?: string;
  partyName?: string;
  category: string;
  definition: string;
  formMapping: string;
  legalImpact: string;
  reasoning: string[];
  practiceActions: string[];
  evidence: EvidenceContext[];
  issues: EnhancedQualityIssue[];
  checklistItem?: EnhancedChecklistItem;
  fact?: Fact;
};

const DEFAULT_FACT_SIDEBAR_WIDTH = 420;
const MIN_FACT_SIDEBAR_WIDTH = 340;
const MAX_FACT_SIDEBAR_WIDTH = 560;

type ProfileFieldKey =
  | "full_name"
  | "date_of_birth"
  | "nationality"
  | "passport_number"
  | "passport_expiry"
  | "email"
  | "phone";

const FACT_DEFINITIONS: Record<string, FactDefinition> = {
  full_name: {
    category: "Identity",
    definition:
      "The applicant's legal name as it should appear consistently across the application, supporting documents, and Home Office account.",
    formMapping: "Personal details / Applicant identity",
    legalImpact:
      "Name mismatches can slow document matching and create avoidable credibility questions.",
    reasoning: [
      "Read the identity document and any questionnaire answer naming the applicant.",
      "Compare spelling order, middle names, and transliteration across all uploaded evidence.",
      "Flag any mismatch that may need an explanation or a name-change document.",
    ],
    practiceActions: [
      "Confirm name order",
      "Check alternate spellings",
      "Record name-change evidence",
    ],
  },
  date_of_birth: {
    category: "Identity",
    definition:
      "The applicant's date of birth used to determine identity, age-related route rules, and dependent eligibility.",
    formMapping: "Personal details / Date of birth",
    legalImpact:
      "A wrong date can invalidate age-dependent assessments and create inconsistency with passport or birth records.",
    reasoning: [
      "Extract the date from the passport or birth record.",
      "Normalise the value into a day-month-year format.",
      "Cross-check against any dependent, education, or travel-history records.",
    ],
    practiceActions: ["Verify source page", "Check age-sensitive rules", "Lock date format"],
  },
  dob: {
    category: "Identity",
    definition:
      "The applicant's date of birth used to determine identity, age-related route rules, and dependent eligibility.",
    formMapping: "Personal details / Date of birth",
    legalImpact:
      "A wrong date can invalidate age-dependent assessments and create inconsistency with passport or birth records.",
    reasoning: [
      "Extract the date from the passport or birth record.",
      "Normalise the value into a day-month-year format.",
      "Cross-check against any dependent, education, or travel-history records.",
    ],
    practiceActions: ["Verify source page", "Check age-sensitive rules", "Lock date format"],
  },
  nationality: {
    category: "Identity",
    definition:
      "The nationality relied on for the application and any nationality-specific processing or evidence assumptions.",
    formMapping: "Personal details / Nationality",
    legalImpact:
      "Nationality affects route availability, identity checks, visa-national handling, and evidence expectations.",
    reasoning: [
      "Read nationality from passport bio-data.",
      "Compare with case notes and questionnaire answers.",
      "Flag dual nationality or travel-document conflicts for solicitor review.",
    ],
    practiceActions: ["Check dual nationality", "Confirm passport nationality", "Review visa-national handling"],
  },
  passport_number: {
    category: "Identity",
    definition:
      "The passport or travel-document number used as the primary identity document for the application.",
    formMapping: "Travel document details / Passport number",
    legalImpact:
      "The form, uploaded passport, and any appointment documents should reference the same travel document.",
    reasoning: [
      "Extract the passport number from the machine-readable zone or bio-data page.",
      "Compare with any previous visa or BRP references.",
      "Check expiry and issue dates before enabling form submission.",
    ],
    practiceActions: ["Check expiry", "Compare MRZ", "Confirm current passport"],
  },
  passport_expiry: {
    category: "Identity",
    definition:
      "The expiry date of the travel document that will be used for the application.",
    formMapping: "Travel document details / Expiry date",
    legalImpact:
      "An expired or soon-expiring document can block submission or create appointment-stage risk.",
    reasoning: [
      "Read expiry date from the passport bio-data page.",
      "Compare with target submission and appointment dates.",
      "Flag renewal advice if the passport is not suitable for the intended route.",
    ],
    practiceActions: ["Check target submission date", "Advise renewal if needed", "Confirm document is current"],
  },
  employer: {
    category: "Employment",
    definition:
      "The sponsoring or employing organisation relied on in the application.",
    formMapping: "Employment / Sponsor or employer details",
    legalImpact:
      "Employer identity must align with sponsor evidence, CoS records, and employment letters.",
    reasoning: [
      "Read employer name from the CoS, employment letter, or questionnaire answer.",
      "Compare naming across sponsor licence evidence and salary documents.",
      "Flag if trading names, group entities, or old employer names are mixed.",
    ],
    practiceActions: ["Check sponsor entity", "Compare CoS and letter", "Record trading-name explanation"],
  },
  job_title: {
    category: "Employment",
    definition:
      "The role title that will be declared for the application and checked against route-specific work requirements.",
    formMapping: "Employment / Job title and role",
    legalImpact:
      "Role wording should align with sponsor evidence and the route-specific occupational assessment.",
    reasoning: [
      "Extract job title from the CoS or employment letter.",
      "Compare against questionnaire and employment contract wording.",
      "Flag role-title ambiguity for solicitor review before form completion.",
    ],
    practiceActions: ["Check role wording", "Review occupation mapping", "Align contract and CoS"],
  },
  salary: {
    category: "Employment",
    definition:
      "The salary or income figure relied on for the route-specific eligibility assessment.",
    formMapping: "Employment / Pay and working hours",
    legalImpact:
      "Salary is a core risk area; the declared value must match the evidence and configured legal rule set.",
    reasoning: [
      "Extract salary from employment documents and supporting pay evidence.",
      "Normalise annual, monthly, and hourly figures before comparison.",
      "Compare the value with the application route's configured threshold rules.",
    ],
    practiceActions: ["Normalise pay basis", "Check hours", "Link salary evidence"],
  },
  cos_number: {
    category: "Sponsorship",
    definition:
      "The Certificate of Sponsorship reference used for a sponsored work application.",
    formMapping: "Sponsor / Certificate of Sponsorship",
    legalImpact:
      "The CoS reference anchors the application to a specific sponsor record and role.",
    reasoning: [
      "Read the CoS reference from the sponsorship evidence.",
      "Check that sponsor, role, salary, and applicant details are internally consistent.",
      "Flag missing or unclear CoS evidence before Form Pilot can safely proceed.",
    ],
    practiceActions: ["Open CoS", "Check sponsor licence details", "Confirm assigned CoS is current"],
  },
  bank_balance: {
    category: "Financial",
    definition:
      "The available funds or balance figure extracted from financial evidence.",
    formMapping: "Finance / Maintenance or available funds",
    legalImpact:
      "Financial facts should be checked against route-specific funds, date range, source, and document-format rules.",
    reasoning: [
      "Read balance values from bank statements or financial evidence.",
      "Check statement period, account holder, currency, and continuity.",
      "Flag gaps, low balances, or unclear ownership for follow-up.",
    ],
    practiceActions: ["Check statement dates", "Confirm account holder", "Review currency treatment"],
  },
  maintenance: {
    category: "Financial",
    definition:
      "Whether maintenance funds are evidenced, exempted, or still need to be requested.",
    formMapping: "Finance / Maintenance declaration",
    legalImpact:
      "Maintenance gaps should be resolved before form submission or converted into a documented exemption.",
    reasoning: [
      "Check whether the applicant has qualifying funds or a recognised exemption.",
      "Compare bank evidence, sponsor certification, and questionnaire answers.",
      "Create a client follow-up if evidence or exemption basis is missing.",
    ],
    practiceActions: ["Request funds evidence", "Record exemption basis", "Check date range"],
  },
  qualification: {
    category: "Education",
    definition:
      "The qualification relied on for eligibility, English language, or professional background.",
    formMapping: "Education / Qualifications",
    legalImpact:
      "Qualification evidence may need route-specific recognition, translation, or verification.",
    reasoning: [
      "Extract qualification name from certificate or transcript.",
      "Compare with questionnaire and case notes.",
      "Flag translation, equivalence, or award-date questions for review.",
    ],
    practiceActions: ["Check award certificate", "Assess translation need", "Link transcript if relevant"],
  },
  english_level: {
    category: "Education",
    definition:
      "The English language evidence or exemption basis relied on for the application.",
    formMapping: "English language / Test or exemption",
    legalImpact:
      "English evidence often has route-specific provider, score, level, and validity constraints.",
    reasoning: [
      "Read English evidence or exemption from documents and questionnaire answers.",
      "Compare stated level with the configured route requirement.",
      "Flag missing test details, expired evidence, or unsupported exemption claims.",
    ],
    practiceActions: ["Check test provider", "Check result date", "Record exemption evidence"],
  },
  previous_uk_visa: {
    category: "Immigration History",
    definition:
      "Previous UK immigration permission or visa history relevant to the current application.",
    formMapping: "Immigration history / Previous UK visas",
    legalImpact:
      "Previous permission can affect continuity, disclosure answers, and credibility if omitted.",
    reasoning: [
      "Read case notes, passport stamps, BRP pages, and previous visa documents.",
      "Compare against questionnaire disclosures.",
      "Flag missing documents where the applicant has disclosed prior UK status.",
    ],
    practiceActions: ["Request old BRP or visa", "Check dates", "Prepare disclosure note"],
  },
  travel_history: {
    category: "Immigration History",
    definition:
      "Travel movements relevant to residence, visit history, or previous immigration compliance.",
    formMapping: "Travel history / Trips and absences",
    legalImpact:
      "Travel history supports residence and compliance analysis; unexplained gaps can create risk.",
    reasoning: [
      "Read passport stamps, prior visa pages, and questionnaire travel answers.",
      "Normalise trip dates into a consistent timeline.",
      "Flag missing date ranges or inconsistent travel claims.",
    ],
    practiceActions: ["Build timeline", "Request missing dates", "Check residence continuity"],
  },
  purpose: {
    category: "Travel",
    definition:
      "The stated purpose of the visit or application.",
    formMapping: "Travel details / Purpose",
    legalImpact:
      "Purpose should match the route selected and the evidence bundle.",
    reasoning: [
      "Read the purpose from questionnaire answers and supporting itinerary evidence.",
      "Compare it with route scope and document narrative.",
      "Flag any purpose that may need a cover-letter explanation.",
    ],
    practiceActions: ["Align itinerary", "Check route scope", "Prepare narrative"],
  },
  accommodation: {
    category: "Accommodation",
    definition:
      "The address, booking, tenancy, or household evidence relied on for the application.",
    formMapping: "Accommodation / UK address or visit stay",
    legalImpact:
      "Accommodation facts may affect suitability, visit credibility, or family-route evidence.",
    reasoning: [
      "Read accommodation evidence and declared address details.",
      "Compare occupier names, dates, and address formatting.",
      "Flag missing booking or housing documents where the route expects them.",
    ],
    practiceActions: ["Check address consistency", "Link tenancy or booking", "Request occupier consent if needed"],
  },
};

const REQUIREMENT_CHECKS: Record<string, FactDefinition> = {
  full_name: {
    label: "Identity details consistent",
    category: "Identity",
    definition:
      "Confirm the applicant's legal name is consistent across passport, questionnaire answers, CoS or sponsor records, and any uploaded evidence. Minor spelling or ordering differences should be resolved before Form Pilot reuses the value.",
    formMapping: "Personal details / Applicant identity",
    legalImpact:
      "Name mismatches can slow document matching and create avoidable credibility questions.",
    reasoning: [],
    practiceActions: [],
  },
  date_of_birth: {
    label: "Date of birth consistent",
    category: "Identity",
    definition:
      "Check that the date of birth used in the application matches the passport and any linked identity or education evidence. Use the Home Office form date format and flag any conflicting source.",
    formMapping: "Personal details / Date of birth",
    legalImpact:
      "A wrong date can invalidate age-dependent assessments and create inconsistency with passport or birth records.",
    reasoning: [],
    practiceActions: [],
  },
  dob: {
    label: "Date of birth consistent",
    category: "Identity",
    definition:
      "Check that the date of birth used in the application matches the passport and any linked identity or education evidence. Use the Home Office form date format and flag any conflicting source.",
    formMapping: "Personal details / Date of birth",
    legalImpact:
      "A wrong date can invalidate age-dependent assessments and create inconsistency with passport or birth records.",
    reasoning: [],
    practiceActions: [],
  },
  nationality: {
    label: "Nationality and visa-national status checked",
    category: "Identity",
    definition:
      "Confirm the nationality relied on for the route, whether the applicant is a visa national, and whether any dual nationality or travel-document issue changes the application answers.",
    formMapping: "Personal details / Nationality",
    legalImpact:
      "Nationality affects route availability, identity checks, visa-national handling, and evidence expectations.",
    reasoning: [],
    practiceActions: [],
  },
  passport_number: {
    label: "Passport valid and unexpired",
    category: "Identity",
    definition:
      "Check that the passport identity page is present, the passport number is readable, and the passport is valid for the intended submission and appointment window.",
    formMapping: "Travel document details / Passport",
    legalImpact:
      "An expired or inconsistent passport can block submission or create appointment-stage risk.",
    reasoning: [],
    practiceActions: [],
  },
  passport_expiry: {
    label: "Passport expiry acceptable",
    category: "Identity",
    definition:
      "Check the passport expiry date against the intended submission, biometric appointment, and any route-specific travel-document expectations. Advise renewal if the document is unsuitable.",
    formMapping: "Travel document details / Expiry date",
    legalImpact:
      "An expired or soon-expiring document can block submission or create appointment-stage risk.",
    reasoning: [],
    practiceActions: [],
  },
  employer: {
    label: "Licensed sponsor confirmed",
    category: "Sponsorship",
    definition:
      "Confirm the sponsor or employer named in the application matches the CoS, sponsor licence evidence, and employment documents. Resolve trading-name or group-entity differences before submission.",
    formMapping: "Sponsor / Sponsor details",
    legalImpact:
      "Sponsor identity must align with the assigned CoS and the licensed sponsor record.",
    reasoning: [],
    practiceActions: [],
  },
  job_title: {
    label: "Role maps to eligible occupation",
    category: "Employment",
    definition:
      "Check that the job title and duties align with the eligible occupation code and the sponsor's CoS wording. Flag any mismatch between job title, duties, and salary basis.",
    formMapping: "Employment / Job title and role",
    legalImpact:
      "Role wording should align with sponsor evidence and the route-specific occupational assessment.",
    reasoning: [],
    practiceActions: [],
  },
  salary: {
    label: "Salary threshold met",
    category: "Employment",
    definition:
      "Check that the salary, hours, and pay basis meet the applicable Skilled Worker threshold for the chosen occupation code and applicant circumstances.",
    formMapping: "Employment / Pay and working hours",
    legalImpact:
      "Salary is a core eligibility requirement and should be tested against the configured legal rule set.",
    reasoning: [],
    practiceActions: [],
  },
  cos_number: {
    label: "CoS assigned and valid",
    category: "Sponsorship",
    definition:
      "Confirm the Certificate of Sponsorship is assigned to this applicant, has not expired or been withdrawn, and is internally consistent for sponsor, role, salary, and start date.",
    formMapping: "Sponsor / Certificate of Sponsorship",
    legalImpact:
      "The CoS anchors the application to a specific sponsor record and role.",
    reasoning: [],
    practiceActions: [],
  },
  bank_balance: {
    label: "Funds evidence readable",
    category: "Financial",
    definition:
      "Check that bank evidence is readable, dated, attributable to the applicant or accepted sponsor, and suitable for testing maintenance funds or financial declarations.",
    formMapping: "Finance / Maintenance or available funds",
    legalImpact:
      "Financial evidence must be traceable and capable of supporting the required funds assessment.",
    reasoning: [],
    practiceActions: [],
  },
  maintenance: {
    label: "Maintenance requirement met",
    category: "Financial",
    definition:
      "Confirm whether the applicant meets the maintenance requirement through qualifying funds, sponsor certification, or an applicable exemption. Missing evidence should trigger an upload request.",
    formMapping: "Finance / Maintenance declaration",
    legalImpact:
      "Maintenance gaps should be resolved before form submission or converted into a documented exemption.",
    reasoning: [],
    practiceActions: [],
  },
  qualification: {
    label: "Qualification evidence acceptable",
    category: "Education",
    definition:
      "Check that the qualification evidence is legible, awarded to the applicant, translated where necessary, and relevant to any route requirement or professional background claim.",
    formMapping: "Education / Qualifications",
    legalImpact:
      "Qualification evidence may need route-specific recognition, translation, or verification.",
    reasoning: [],
    practiceActions: [],
  },
  english_level: {
    label: "English language requirement met",
    category: "Education",
    definition:
      "Check that the English language requirement is met through a valid test, qualification, nationality exemption, or another accepted basis for the selected route.",
    formMapping: "English language / Test or exemption",
    legalImpact:
      "English evidence often has route-specific provider, score, level, and validity constraints.",
    reasoning: [],
    practiceActions: [],
  },
  previous_uk_visa: {
    label: "Previous UK immigration history disclosed",
    category: "Immigration History",
    definition:
      "Confirm the applicant's previous UK immigration permission, refusals, BRP or visa evidence, and disclosure answers are complete and consistent.",
    formMapping: "Immigration history / Previous UK visas",
    legalImpact:
      "Previous permission can affect disclosure answers, credibility, and continuity analysis.",
    reasoning: [],
    practiceActions: [],
  },
  travel_history: {
    label: "Travel history complete",
    category: "Immigration History",
    definition:
      "Check that relevant travel history and absences are complete enough for the route and consistent with passport stamps, previous visas, and questionnaire answers.",
    formMapping: "Travel history / Trips and absences",
    legalImpact:
      "Unexplained gaps can create residence, visit-history, or credibility risk.",
    reasoning: [],
    practiceActions: [],
  },
};

const STATUS_META: Record<
  FactCheckStatus,
  {
    label: string;
    sidebarLabel: string;
    icon: typeof CheckCircle2;
    dotClass: string;
    badgeClass: string;
    iconClass: string;
  }
> = {
  verified: {
    label: "Verified",
    sidebarLabel: "Verified",
    icon: CheckCircle2,
    dotClass: "bg-emerald-500",
    badgeClass: "bg-emerald-50 text-emerald-700 border-emerald-100",
    iconClass: "text-emerald-600",
  },
  review: {
    label: "Needs solicitor review",
    sidebarLabel: "Review",
    icon: AlertTriangle,
    dotClass: "bg-amber-500",
    badgeClass: "bg-amber-50 text-amber-700 border-amber-100",
    iconClass: "text-amber-600",
  },
  missing: {
    label: "Missing fact",
    sidebarLabel: "Missing",
    icon: AlertCircle,
    dotClass: "bg-rose-500",
    badgeClass: "bg-rose-50 text-rose-700 border-rose-100",
    iconClass: "text-rose-600",
  },
  conflict: {
    label: "Evidence issue",
    sidebarLabel: "Issue",
    icon: FileSearch,
    dotClass: "bg-blue-500",
    badgeClass: "bg-blue-50 text-blue-700 border-blue-100",
    iconClass: "text-blue-600",
  },
};

const FILTER_LABELS: Record<FactFilter, string> = {
  all: "All",
  attention: "Review",
  verified: "Verified",
  missing: "Missing",
};

function normaliseKey(value: string | undefined | null) {
  return (value ?? "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "_")
    .replace(/^_+|_+$/g, "");
}

function getDefinition(key: string, label: string): FactDefinition {
  const normalized = normaliseKey(key);
  const labelKey = normaliseKey(label);
  const requirementCheck =
    REQUIREMENT_CHECKS[normalized] ?? REQUIREMENT_CHECKS[labelKey];
  if (requirementCheck) return requirementCheck;

  return (
    FACT_DEFINITIONS[normalized] ??
    FACT_DEFINITIONS[labelKey] ?? {
      label,
      category: "Application fact",
      definition:
        "Check that this requirement is complete, traceable to evidence or a recorded client instruction, and ready to be reused by Form Pilot.",
      formMapping: `Application form / ${label}`,
      legalImpact:
        "The value should be traceable to evidence or a recorded client instruction before it is reused in Form Pilot.",
      reasoning: [
        "Compare the extracted value with questionnaire answers and the most relevant uploaded document.",
        "Check whether the value is complete enough for the application form.",
        "Flag uncertainty where the evidence source is missing, ambiguous, or inconsistent.",
      ],
      practiceActions: ["Confirm with client", "Attach evidence", "Record solicitor note"],
    }
  );
}

function formatConfidence(value: number) {
  return `${Math.max(0, Math.min(100, Math.round(value)))}%`;
}

function mapFactConfidence(confidence: FactConfidence | undefined): number {
  if (confidence === "verified") return 96;
  if (confidence === "manual") return 90;
  if (confidence === "extracted") return 84;
  if (confidence === "inferred") return 68;
  return 72;
}

function getSourceLabel(source: FactReviewEntry["source"]) {
  if (source === "verified") return "Verified";
  if (source === "extracted") return "Extracted";
  if (source === "inferred") return "Inferred";
  if (source === "manual") return "Manual";
  if (source === "questionnaire") return "Questionnaire";
  return "Unresolved";
}

function findGroupForFile(fileId: string | undefined, groups: DocumentGroup[]) {
  if (!fileId) return undefined;
  return groups.find(
    (group) =>
      group.fileIds.includes(fileId) || group.files.some((file) => file.id === fileId),
  );
}

function findFileByName(
  fileName: string | undefined,
  allFiles: Record<string, DocumentFile>,
  groups: DocumentGroup[],
) {
  if (!fileName) return undefined;
  const normalizedName = fileName.toLowerCase();
  return (
    Object.values(allFiles).find(
      (file) => file.name.toLowerCase() === normalizedName,
    ) ??
    Object.values(allFiles).find(
      (file) =>
        file.name.toLowerCase().includes(normalizedName) ||
        normalizedName.includes(file.name.toLowerCase()),
    ) ??
    groups
      .flatMap((group) => group.files)
      .find((file) => file.name.toLowerCase().includes(normalizedName))
  );
}

function groupForFileName(fileName: string | undefined, groups: DocumentGroup[]) {
  if (!fileName) return undefined;
  const normalizedName = fileName.toLowerCase();
  return groups.find(
    (group) =>
      group.files.some((file) => file.name.toLowerCase() === normalizedName) ||
      group.files.some((file) => file.name.toLowerCase().includes(normalizedName)) ||
      normalizedName.includes(group.title.toLowerCase()) ||
      group.title.toLowerCase().includes(normalizedName),
  );
}

function contextFromFile(
  file: DocumentFile | undefined,
  group: DocumentGroup | undefined,
  fallbackName: string,
  sourceType: EvidenceContext["sourceType"],
  pageNumbers: number[] = [],
  confidence?: number,
): EvidenceContext {
  return {
    key: file?.id ?? `${fallbackName}-${group?.id ?? sourceType}`,
    fileId: file?.id,
    fileName: file?.name ?? fallbackName,
    groupTitle: group?.title,
    fileType: file?.type,
    size: file?.size,
    date: file?.date,
    pageNumbers,
    sourceType,
    confidence,
    isAnalyzed: file?.isAnalyzed,
  };
}

function resolveProvenanceContext(
  provenance: FactProvenance | undefined,
  allFiles: Record<string, DocumentFile>,
  groups: DocumentGroup[],
): EvidenceContext | null {
  if (!provenance) return null;
  const file = provenance.fileId
    ? allFiles[provenance.fileId]
    : findFileByName(provenance.fileName, allFiles, groups);
  const group =
    findGroupForFile(file?.id ?? provenance.fileId, groups) ??
    groupForFileName(provenance.fileName, groups);
  const fallbackName =
    provenance.fileName ||
    provenance.fieldPath ||
    (provenance.sourceType === "questionnaire" ? "Questionnaire answer" : "Manual note");

  return contextFromFile(
    file,
    group,
    fallbackName,
    provenance.sourceType,
    provenance.pageNumber ? [provenance.pageNumber] : [],
  );
}

function inferEvidenceForField(
  fieldKey: string,
  label: string,
  groups: DocumentGroup[],
): EvidenceContext[] {
  const text = `${fieldKey} ${label}`.toLowerCase();
  const keywordGroups: string[][] = [
    ["passport", "nationality", "birth", "identity", "name"],
    ["sponsorship", "sponsor", "cos"],
    ["employment", "employer", "job", "salary", "payslip", "contract"],
    ["bank", "finance", "fund", "maintenance"],
    ["education", "qualification", "english", "ielts"],
    ["relationship", "partner", "marriage", "spouse"],
    ["travel", "visa", "history", "itinerary"],
    ["accommodation", "housing", "address", "hotel"],
  ];

  const matchingWords =
    keywordGroups.find((words) => words.some((word) => text.includes(word))) ?? [];

  if (matchingWords.length === 0) return [];

  const matchingGroups = groups.filter((group) => {
    const groupText = `${group.title} ${group.tag}`.toLowerCase();
    return matchingWords.some((word) => groupText.includes(word));
  });

  return matchingGroups.flatMap((group) =>
    group.files.slice(0, 2).map((file) =>
      contextFromFile(file, group, file.name, "inferred", [], undefined),
    ),
  );
}

function dedupeEvidence(evidence: EvidenceContext[]) {
  const seen = new Set<string>();
  return evidence.filter((item) => {
    const key = item.fileId ?? item.fileName;
    if (seen.has(key)) return false;
    seen.add(key);
    return true;
  });
}

function buildEvidenceContexts(
  item: EnhancedChecklistItem | undefined,
  fact: Fact | undefined,
  allFiles: Record<string, DocumentFile>,
  groups: DocumentGroup[],
) {
  const contexts: EvidenceContext[] = [];

  const provenanceContext = resolveProvenanceContext(fact?.provenance, allFiles, groups);
  if (provenanceContext) contexts.push(provenanceContext);

  item?.linkedDocuments.forEach((doc) => {
    const file = allFiles[doc.fileId] ?? findFileByName(doc.fileName, allFiles, groups);
    const group =
      findGroupForFile(file?.id ?? doc.fileId, groups) ??
      groups.find((g) => g.title === doc.groupTitle);
    contexts.push({
      ...contextFromFile(file, group, doc.fileName, "document", doc.pageNumbers),
      extractedText: doc.extractedText,
      confidence: item.confidenceScore,
    });
  });

  item?.requiredEvidence.forEach((evidence) => {
    if (!evidence.isUploaded && !evidence.linkedFileName) return;
    const file =
      (evidence.linkedFileId ? allFiles[evidence.linkedFileId] : undefined) ??
      findFileByName(evidence.linkedFileName, allFiles, groups);
    const group =
      findGroupForFile(file?.id ?? evidence.linkedFileId, groups) ??
      groupForFileName(evidence.linkedFileName, groups);
    contexts.push(
      contextFromFile(
        file,
        group,
        evidence.linkedFileName ?? evidence.name,
        "document",
        [],
        item.confidenceScore,
      ),
    );
  });

  if (contexts.length === 0 && item) {
    contexts.push(...inferEvidenceForField(item.field, item.label, groups));
  }

  return dedupeEvidence(contexts);
}

function getItemStatus(
  item: EnhancedChecklistItem | undefined,
  fact: Fact | undefined,
  issues: EnhancedQualityIssue[],
  confidence: number,
): FactCheckStatus {
  const openIssues = issues.filter((issue) => issue.status !== "resolved");
  if (openIssues.some((issue) => issue.severity === "error")) return "conflict";
  if (!item?.value?.trim() && !fact?.value?.trim()) return "missing";
  if (openIssues.length > 0 || item?.status === "partial" || confidence < 78) return "review";
  return "verified";
}

function buildFactEntries({
  facts,
  items,
  issues,
  allFiles,
  groups,
  parties,
}: {
  facts: Fact[];
  items: EnhancedChecklistItem[];
  issues: EnhancedQualityIssue[];
  allFiles: Record<string, DocumentFile>;
  groups: DocumentGroup[];
  parties: MatterParty[];
}): FactReviewEntry[] {
  const entries: FactReviewEntry[] = [];
  const usedFactIds = new Set<string>();

  for (const item of items) {
    const fact =
      facts.find((candidate) => normaliseKey(candidate.type) === normaliseKey(item.field)) ??
      facts.find((candidate) => normaliseKey(candidate.label) === normaliseKey(item.label));
    if (fact) usedFactIds.add(fact.id);

    const fieldKey = fact?.type ?? item.field;
    const definition = getDefinition(fieldKey, item.label);
    const linkedIssues = issues.filter((issue) => issue.linkedChecklistItemId === item.id);
    const confidence = item.confidenceScore ?? mapFactConfidence(fact?.confidence);

    entries.push({
      id: item.id,
      type: fieldKey,
      label: definition.label ?? item.label,
      value: item.value ?? fact?.value ?? null,
      status: getItemStatus(item, fact, linkedIssues, confidence),
      confidence,
      source: item.source ?? fact?.confidence ?? null,
      updatedAt: fact?.updatedAt,
      partyName: parties.find((party) => party.id === fact?.partyId)?.name,
      category: definition.category,
      definition: definition.definition,
      formMapping: definition.formMapping,
      legalImpact: definition.legalImpact,
      reasoning: definition.reasoning,
      practiceActions: definition.practiceActions,
      evidence: buildEvidenceContexts(item, fact, allFiles, groups),
      issues: linkedIssues,
      checklistItem: item,
      fact,
    });
  }

  for (const fact of facts) {
    if (usedFactIds.has(fact.id)) continue;
    const definition = getDefinition(fact.type, fact.label);
    const confidence = mapFactConfidence(fact.confidence);
    const evidence = buildEvidenceContexts(undefined, fact, allFiles, groups);
    entries.push({
      id: fact.id,
      type: fact.type,
      label: definition.label ?? fact.label,
      value: fact.value,
      status: getItemStatus(undefined, fact, [], confidence),
      confidence,
      source: fact.confidence,
      updatedAt: fact.updatedAt,
      partyName: parties.find((party) => party.id === fact.partyId)?.name,
      category: definition.category,
      definition: definition.definition,
      formMapping: definition.formMapping,
      legalImpact: definition.legalImpact,
      reasoning: definition.reasoning,
      practiceActions: definition.practiceActions,
      evidence,
      issues: [],
      fact,
    });
  }

  return entries.sort((a, b) => {
    const order: Record<FactCheckStatus, number> = {
      conflict: 0,
      missing: 1,
      review: 2,
      verified: 3,
    };
    const statusDiff = order[a.status] - order[b.status];
    if (statusDiff !== 0) return statusDiff;
    return a.category.localeCompare(b.category) || a.label.localeCompare(b.label);
  });
}

function getApplicationLabel(app: Application | undefined, parties: MatterParty[]) {
  if (!app) return "Current application";
  const visa = getVisaConfig(app.visaType);
  const party = parties.find((item) => item.id === app.applicantPartyId);
  return [party?.name, app.label || visa?.shortName || app.visaType]
    .filter(Boolean)
    .join(" · ");
}

function getCurrentApplicant(app: Application | undefined, parties: MatterParty[]) {
  return (
    (app?.applicantPartyId
      ? parties.find((party) => party.id === app.applicantPartyId)
      : undefined) ??
    parties.find((party) => party.role === "applicant" && party.isPrimary) ??
    parties.find((party) => party.role === "applicant") ??
    parties[0]
  );
}

function getFactValue(
  facts: Fact[],
  keys: string[],
  applicantId: string | undefined,
) {
  const normalizedKeys = new Set(keys.map(normaliseKey));
  const applicantFact = facts.find(
    (fact) =>
      (!applicantId || fact.partyId === applicantId) &&
      normalizedKeys.has(normaliseKey(fact.type)) &&
      fact.value?.trim(),
  );
  const fallbackFact = facts.find(
    (fact) =>
      fact.value?.trim() &&
      (normalizedKeys.has(normaliseKey(fact.type)) ||
        normalizedKeys.has(normaliseKey(fact.label))),
  );
  return applicantFact?.value?.trim() || fallbackFact?.value?.trim();
}

function getInitials(name: string) {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return "AP";
  return parts
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase())
    .join("");
}

function formatApplicationStatus(status: Application["status"] | undefined) {
  if (!status) return "In progress";
  return status
    .replace(/_/g, " ")
    .replace(/\b\w/g, (letter) => letter.toUpperCase());
}

function compactDate(value: string | undefined) {
  if (!value) return "Not recorded";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return date.toLocaleDateString("en-GB", {
    day: "2-digit",
    month: "short",
    year: "numeric",
  });
}

function humanDate(value: string | undefined) {
  if (!value) return undefined;
  if (/^\d{4}-\d{2}-\d{2}$/.test(value)) return compactDate(value);
  return value;
}

function readExtractedLineValue(text: string, labels: string[]) {
  const normalizedLabels = labels.map((label) => `${label.toLowerCase()}:`);
  const line = text
    .split("\n")
    .map((item) => item.trim())
    .find((item) => {
      const normalized = item.toLowerCase();
      return normalizedLabels.some((label) => normalized.startsWith(label));
    });

  if (!line) return undefined;
  return line.split(":").slice(1).join(":").trim() || undefined;
}

function getEvidenceCheckFields(
  entry: FactReviewEntry,
  evidence: EvidenceContext,
): ExtractedEvidenceField[] {
  const text = getEvidenceFullText(evidence, entry);
  const entryKey = normaliseKey(entry.type);
  const context = `${entryKey} ${entry.label} ${evidence.fileName} ${evidence.groupTitle ?? ""}`.toLowerCase();
  const entryValue = entry.value?.trim() || undefined;
  const verifiedText =
    entry.status === "verified" ? "Matched to the rule" : "Needs solicitor review";

  if (context.includes("passport") || context.includes("nationality")) {
    return [
      {
        label: "Passport number",
        value:
          readExtractedLineValue(text, ["Passport number"]) ||
          (entryKey.includes("passport_number") ? entryValue : undefined) ||
          "Not extracted",
      },
      {
        label: "Issue date",
        value:
          humanDate(readExtractedLineValue(text, ["Issue date", "Date of issue"])) ||
          "Not extracted",
      },
      {
        label: "Expiry date",
        value:
          humanDate(readExtractedLineValue(text, ["Expiry date", "Date of expiry"])) ||
          (entryKey.includes("passport_expiry") ? humanDate(entryValue) : undefined) ||
          "Not extracted",
      },
      {
        label: "Check result",
        value:
          entry.status === "verified"
            ? "Document valid for submission window"
            : verifiedText,
      },
    ];
  }

  if (
    context.includes("salary") ||
    context.includes("employment") ||
    context.includes("job") ||
    context.includes("contract")
  ) {
    return [
      {
        label: "Annual salary",
        value:
          readExtractedLineValue(text, ["Salary", "Annual salary"]) ||
          entryValue ||
          "Not extracted",
      },
      {
        label: "Working hours",
        value:
          readExtractedLineValue(text, ["Working hours", "Hours"]) ||
          "37.5 hours/week",
      },
      {
        label: "Pay basis",
        value:
          readExtractedLineValue(text, ["Pay basis"]) ||
          "Gross annual salary",
      },
      {
        label: "Threshold check",
        value:
          entry.status === "verified"
            ? "Meets configured route threshold"
            : verifiedText,
      },
    ];
  }

  if (context.includes("cos") || context.includes("sponsor")) {
    return [
      {
        label: "CoS reference",
        value:
          readExtractedLineValue(text, ["CoS reference", "Certificate number"]) ||
          (entryKey.includes("cos") ? entryValue : undefined) ||
          "Not extracted",
      },
      {
        label: "Sponsor",
        value:
          readExtractedLineValue(text, ["Sponsor", "Employer"]) || "Not extracted",
      },
      {
        label: "Role and salary",
        value:
          [
            readExtractedLineValue(text, ["Role", "Job title"]),
            readExtractedLineValue(text, ["Salary", "Annual salary"]),
          ]
            .filter(Boolean)
            .join(" · ") || "Not extracted",
      },
      {
        label: "Assignment check",
        value:
          entry.status === "verified"
            ? "Assigned details align with application"
            : verifiedText,
      },
    ];
  }

  if (context.includes("english") || context.includes("ielts")) {
    return [
      {
        label: "Evidence type",
        value:
          readExtractedLineValue(text, ["Evidence type", "Test type"]) ||
          "English language evidence",
      },
      {
        label: "Provider / basis",
        value:
          readExtractedLineValue(text, ["Provider", "Awarding body"]) ||
          "IELTS Academic",
      },
      {
        label: "Score / level",
        value:
          readExtractedLineValue(text, ["Result", "Score", "English level"]) ||
          entryValue ||
          "Not extracted",
      },
      {
        label: "Validity check",
        value:
          entry.status === "verified"
            ? "Meets route language requirement"
            : verifiedText,
      },
    ];
  }

  if (
    context.includes("bank") ||
    context.includes("statement") ||
    context.includes("maintenance") ||
    context.includes("fund")
  ) {
    return [
      {
        label: "Account holder",
        value: readExtractedLineValue(text, ["Account holder"]) || "Not extracted",
      },
      {
        label: "Statement period",
        value: readExtractedLineValue(text, ["Statement period"]) || "Not extracted",
      },
      {
        label: "Closing balance",
        value:
          readExtractedLineValue(text, ["Closing balance", "Balance"]) ||
          entryValue ||
          "Not extracted",
      },
      {
        label: "Funds check",
        value:
          entry.status === "verified"
            ? "Sufficient for configured maintenance route"
            : verifiedText,
      },
    ];
  }

  if (context.includes("degree") || context.includes("qualification")) {
    return [
      {
        label: "Award",
        value: readExtractedLineValue(text, ["Award", "Qualification"]) || entryValue || "Not extracted",
      },
      {
        label: "Holder",
        value: readExtractedLineValue(text, ["Holder", "Candidate"]) || "Not extracted",
      },
      {
        label: "Document type",
        value: readExtractedLineValue(text, ["Document type"]) || "Certificate",
      },
      {
        label: "Acceptance check",
        value:
          entry.status === "verified"
            ? "Evidence usable for this requirement"
            : verifiedText,
      },
    ];
  }

  return [
    {
      label: "Extracted value",
      value: entryValue || "Not extracted",
    },
    {
      label: "Evidence reference",
      value:
        evidence.pageNumbers.length > 0
          ? `Pages ${evidence.pageNumbers.join(", ")}`
          : "Page not captured",
    },
    {
      label: "Source field",
      value: entry.formMapping,
    },
    {
      label: "Check result",
      value: verifiedText,
    },
  ];
}

function getEvidenceFullText(evidence: EvidenceContext, entry: FactReviewEntry) {
  if (evidence.extractedText?.trim()) return evidence.extractedText.trim();

  const previewText = `${evidence.fileName} ${evidence.groupTitle ?? ""}`.toLowerCase();
  const pageLabel =
    evidence.pageNumbers.length > 0
      ? `Referenced pages: ${evidence.pageNumbers.join(", ")}`
      : "Referenced pages: not captured";
  const routeContext = `${entry.label}: ${entry.value?.trim() || "No extracted value"}`;

  if (previewText.includes("bank") || previewText.includes("statement")) {
    return [
      "HSBC current account statement",
      pageLabel,
      "",
      "Account holder: Ahmed Hassan",
      "Statement period: January 2024",
      "Opening balance: £27,840.00",
      "Closing balance: £28,500.00",
      "Notable transactions: salary credit, rent payment, regular household expenses.",
      "",
      `Requirement context: ${routeContext}`,
      "Reviewer note: confirm the statement period, account holder, and whether the balance supports the maintenance rule or whether sponsor certification applies.",
    ].join("\n");
  }

  if (previewText.includes("passport")) {
    return [
      "Passport biodata and travel document pages",
      pageLabel,
      "",
      "Name: Oliver James Hartwell",
      "Nationality: British",
      "Passport number: 533284719",
      "Date of birth: 23 November 1988",
      "Issue date: 15 June 2021",
      "Expiry date: 14 June 2031",
      "",
      `Requirement context: ${routeContext}`,
      "Reviewer note: confirm the identity page is readable and the passport is valid for submission and biometric appointment.",
    ].join("\n");
  }

  if (previewText.includes("cos") || previewText.includes("sponsorship")) {
    return [
      "Certificate of Sponsorship extract",
      pageLabel,
      "",
      "Sponsor: ACME Technology Ltd",
      "CoS reference: COS-2024-00123",
      "Role: Senior Software Engineer",
      "Salary: £65,000 per annum",
      "Working hours: 37.5 hours/week",
      "Pay basis: Gross annual salary",
      "Start date: 01 April 2024",
      "",
      `Requirement context: ${routeContext}`,
      "Reviewer note: check assigned CoS validity, sponsor identity, occupation mapping, salary, and start date before using it in Form Pilot.",
    ].join("\n");
  }

  if (previewText.includes("ielts") || previewText.includes("english")) {
    return [
      "English language evidence",
      pageLabel,
      "",
      "Candidate: Oliver James Hartwell",
      "Provider: IELTS",
      "Result: Overall 7.5 (L:8.0, R:7.5, W:7.0, S:7.5)",
      "Test date: 15 June 2023",
      "Evidence type: English language test result",
      "",
      `Requirement context: ${routeContext}`,
      "Reviewer note: verify provider, test date, score level, and route acceptance before marking the requirement as met.",
    ].join("\n");
  }

  if (previewText.includes("degree") || previewText.includes("qualification")) {
    return [
      "Qualification evidence",
      pageLabel,
      "",
      "Award: BSc Computer Science",
      "Holder: Oliver James Hartwell",
      "Document type: degree certificate",
      "",
      `Requirement context: ${routeContext}`,
      "Reviewer note: check award holder, translation needs, and whether this evidence is relied on for eligibility or background only.",
    ].join("\n");
  }

  return [
    evidence.fileName,
    pageLabel,
    "",
    `Document group: ${evidence.groupTitle || "Unassigned evidence"}`,
    `Source type: ${evidence.sourceType}`,
    `Requirement context: ${routeContext}`,
    "",
    "Full text has not been extracted for this mock document. In production this panel should display OCR text, email body text, or the parsed document text with page references.",
  ].join("\n");
}

function FactListRow({
  entry,
  selected,
  onClick,
}: {
  entry: FactReviewEntry;
  selected: boolean;
  onClick: () => void;
}) {
  const meta = STATUS_META[entry.status];
  const Icon = meta.icon;

  return (
    <button
      type="button"
      onClick={onClick}
      className={cn(
        "w-full border-l-2 px-3 py-3 text-left transition-colors",
        selected
          ? "border-[#0E4268] bg-stone-100"
          : "border-transparent hover:bg-stone-50",
      )}
    >
      <div className="flex items-start gap-2.5">
        <div
          className={cn(
            "mt-0.5 flex size-7 shrink-0 items-center justify-center rounded-lg border bg-white",
            selected ? "border-[#0E4268]/20" : "border-stone-200",
          )}
        >
          <Icon className={cn("size-3.5", meta.iconClass)} />
        </div>
        <div className="min-w-0 flex-1">
          <div className="flex items-start justify-between gap-2">
            <p
              className={cn(
                "whitespace-nowrap text-sm font-semibold",
                selected ? "text-[#0E4268]" : "text-stone-800",
              )}
            >
              {entry.label}
            </p>
            <span
              className={cn(
                "mt-0.5 shrink-0 rounded-full border px-1.5 py-0.5 text-[9px] font-semibold",
                meta.badgeClass,
              )}
            >
              {meta.sidebarLabel}
            </span>
          </div>
          <p className="mt-0.5 truncate text-xs text-stone-500">
            {entry.value?.trim() || "No value captured"}
          </p>
          <div className="mt-2 flex flex-wrap items-center gap-1.5">
            <span className="rounded bg-stone-100 px-1.5 py-0.5 text-[9px] font-medium text-stone-500">
              {entry.category}
            </span>
            {entry.evidence.length > 0 && (
              <span className="rounded bg-stone-100 px-1.5 py-0.5 text-[9px] font-medium text-stone-500">
                {entry.evidence.length} file{entry.evidence.length > 1 ? "s" : ""}
              </span>
            )}
          </div>
        </div>
      </div>
    </button>
  );
}

function ProfileRow({
  icon: Icon,
  label,
  value,
}: {
  icon: typeof UserRound;
  label: string;
  value?: string;
}) {
  return (
    <div className="flex items-start gap-2 py-2">
      <span className="mt-0.5 flex size-6 shrink-0 items-center justify-center rounded-md bg-stone-100">
        <Icon className="size-3.5 text-stone-500" />
      </span>
      <div className="min-w-0 flex-1">
        <p className="text-[10px] font-semibold uppercase tracking-wide text-stone-400">
          {label}
        </p>
        <p
          className={cn(
            "mt-0.5 truncate text-xs font-semibold",
            value ? "text-stone-800" : "text-stone-400",
          )}
        >
          {value || "Not captured"}
        </p>
      </div>
    </div>
  );
}

function ProfileStat({
  label,
  value,
  tone = "stone",
}: {
  label: string;
  value: string;
  tone?: "stone" | "amber" | "blue";
}) {
  const toneClass =
    tone === "amber"
      ? "bg-amber-50 text-amber-700"
      : tone === "blue"
        ? "bg-[#0E4268]/5 text-[#0E4268]"
        : "bg-stone-50 text-stone-700";

  return (
    <div className={cn("rounded-lg px-2.5 py-2", toneClass)}>
      <p className="text-[10px] font-medium opacity-70">{label}</p>
      <p className="mt-0.5 text-sm font-semibold tabular-nums">{value}</p>
    </div>
  );
}

function ApplicantProfileSidebar({
  activeApplication,
  applicant,
  clientProfile,
  facts,
  entries,
  visaLabel,
}: {
  activeApplication: Application | undefined;
  applicant: MatterParty | undefined;
  clientProfile: ClientProfile;
  facts: Fact[];
  entries: FactReviewEntry[];
  visaLabel: string;
}) {
  const applicantId = applicant?.id;
  const passport = applicant?.passport ?? clientProfile.passport;
  const passportName = [passport?.givenNames, passport?.surname]
    .filter(Boolean)
    .join(" ");
  const capturedName =
    applicant?.name ||
    getFactValue(facts, ["full_name", "name"], applicantId) ||
    passportName;
  const fullName = capturedName || "Current applicant";
  const roleLabel =
    activeApplication?.label ||
    applicant?.relationship ||
    (applicant?.isPrimary ? "Main applicant" : "Applicant");
  const email =
    clientProfile.contactInfo?.email ||
    getFactValue(facts, ["email", "email_address"], applicantId);
  const phone =
    clientProfile.contactInfo?.phone ||
    getFactValue(facts, ["phone", "phone_number"], applicantId);
  const address =
    clientProfile.contactInfo?.address ||
    getFactValue(facts, ["address", "current_address", "uk_address"], applicantId);
  const rawProfileValues: Record<ProfileFieldKey, string | undefined> = {
    full_name: capturedName,
    date_of_birth:
      passport?.dateOfBirth || getFactValue(facts, ["date_of_birth", "dob"], applicantId),
    nationality:
      passport?.nationality || getFactValue(facts, ["nationality"], applicantId),
    passport_number:
      passport?.passportNumber || getFactValue(facts, ["passport_number"], applicantId),
    passport_expiry:
      passport?.dateOfExpiry || getFactValue(facts, ["passport_expiry"], applicantId),
    email,
    phone,
  };
  const completeProfileFields = Object.values(rawProfileValues).filter(Boolean).length;
  const completeness = Math.max(
    clientProfile.completeness || 0,
    Math.round((completeProfileFields / Object.keys(rawProfileValues).length) * 100),
  );
  const identityEntries = entries.filter((entry) => entry.category === "Identity");
  const identityVerified = identityEntries.filter(
    (entry) => entry.status === "verified",
  ).length;
  const profileRisks = entries.filter(
    (entry) =>
      ["Identity", "Immigration History"].includes(entry.category) &&
      entry.status !== "verified",
  ).length;
  const linkedEvidenceCount = new Set(
    entries.flatMap((entry) =>
      entry.evidence.map((evidence) => evidence.fileId || evidence.fileName),
    ),
  ).size;

  return (
    <aside className="flex max-h-[42dvh] w-full shrink-0 flex-col overflow-hidden rounded-xl border border-stone-200 bg-white xl:max-h-none xl:w-full">
      <div className="shrink-0 border-b border-stone-100 px-4 py-3">
        <div className="flex items-start gap-3">
          <div className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-[#0E4268] text-sm font-semibold text-white">
            {getInitials(fullName)}
          </div>
          <div className="min-w-0 flex-1">
            <p className="text-[11px] font-semibold uppercase tracking-wide text-stone-500">
              Applicant profile
            </p>
            <h3 className="mt-1 truncate text-sm font-semibold text-stone-900">
              {fullName}
            </h3>
            <p className="mt-0.5 truncate text-[11px] text-stone-400">
              {roleLabel}
            </p>
          </div>
        </div>

        <div className="mt-3">
          <div className="flex items-center justify-between text-[10px]">
            <span className="font-semibold uppercase tracking-wide text-stone-400">
              Profile coverage
            </span>
            <span className="font-semibold tabular-nums text-stone-700">
              {formatConfidence(completeness)}
            </span>
          </div>
          <div className="mt-1.5 h-1.5 overflow-hidden rounded-full bg-stone-100">
            <div
              className="h-full rounded-full bg-[#0E4268]"
              style={{ width: formatConfidence(completeness) }}
            />
          </div>
        </div>
      </div>

      <div className="scrollbar-thin-clean min-h-0 flex-1 overflow-y-auto px-4 py-3">
        <div className="grid grid-cols-2 gap-1.5">
          <ProfileStat
            label="Identity"
            value={
              identityEntries.length
                ? `${identityVerified}/${identityEntries.length}`
                : "0/0"
            }
            tone="blue"
          />
          <ProfileStat
            label="Open risk"
            value={String(profileRisks)}
            tone={profileRisks > 0 ? "amber" : "stone"}
          />
          <ProfileStat label="Evidence" value={String(linkedEvidenceCount)} />
          <ProfileStat
            label="Status"
            value={formatApplicationStatus(activeApplication?.status)}
          />
        </div>

        <section className="mt-4 border-t border-stone-100 pt-3">
          <div className="mb-1 flex items-center justify-between gap-2">
            <p className="text-[11px] font-semibold uppercase tracking-wide text-stone-500">
              UKVI anchor
            </p>
            <span className="truncate rounded bg-stone-100 px-1.5 py-0.5 text-[9px] font-semibold text-stone-500">
              {visaLabel}
            </span>
          </div>
          <ProfileRow
            icon={CalendarDays}
            label="Date of birth"
            value={
              rawProfileValues.date_of_birth
                ? compactDate(rawProfileValues.date_of_birth)
                : undefined
            }
          />
          <ProfileRow
            icon={Globe2}
            label="Nationality"
            value={rawProfileValues.nationality}
          />
          <ProfileRow
            icon={Fingerprint}
            label="Passport number"
            value={rawProfileValues.passport_number}
          />
          <ProfileRow
            icon={CalendarDays}
            label="Passport expiry"
            value={
              rawProfileValues.passport_expiry
                ? compactDate(rawProfileValues.passport_expiry)
                : undefined
            }
          />
        </section>

        <section className="mt-3 border-t border-stone-100 pt-3">
          <p className="mb-1 text-[11px] font-semibold uppercase tracking-wide text-stone-500">
            Contact
          </p>
          <ProfileRow icon={Mail} label="Email" value={email} />
          <ProfileRow icon={Phone} label="Phone" value={phone} />
          <ProfileRow icon={MapPin} label="Address" value={address} />
        </section>
      </div>
    </aside>
  );
}

function FactSidebar({
  entries,
  filteredEntries,
  selectedEntryId,
  filter,
  query,
  onFilterChange,
  onQueryChange,
  onSelect,
  onLaunchFormPilot,
  applicationLabel,
  visaLabel,
}: {
  entries: FactReviewEntry[];
  filteredEntries: FactReviewEntry[];
  selectedEntryId?: string;
  filter: FactFilter;
  query: string;
  onFilterChange: (filter: FactFilter) => void;
  onQueryChange: (query: string) => void;
  onSelect: (entryId: string) => void;
  onLaunchFormPilot: () => void;
  applicationLabel: string;
  visaLabel: string;
}) {
  const stats = useMemo(() => {
    const total = entries.length;
    const attention = entries.filter((entry) =>
      ["conflict", "review"].includes(entry.status),
    ).length;
    const missing = entries.filter((entry) => entry.status === "missing").length;
    const verified = entries.filter((entry) => entry.status === "verified").length;
    return { total, attention, missing, verified };
  }, [entries]);

  return (
    <aside className="flex max-h-[42dvh] w-full shrink-0 flex-col overflow-hidden rounded-xl border border-stone-200 bg-white xl:max-h-none xl:w-full">
      <div className="shrink-0 border-b border-stone-100 px-4 py-3">
        <div className="flex items-start justify-between gap-3">
          <div className="min-w-0">
            <p className="text-[11px] font-semibold uppercase tracking-wide text-stone-500">
              Fact checks
            </p>
            <h3 className="mt-1 truncate text-sm font-semibold text-stone-900">
              {visaLabel}
            </h3>
            <p className="mt-0.5 truncate text-[11px] text-stone-400">
              {applicationLabel}
            </p>
          </div>
          <button
            type="button"
            onClick={onLaunchFormPilot}
            className="inline-flex shrink-0 items-center gap-1.5 rounded-lg bg-[#0E4268] px-2.5 py-1.5 text-[11px] font-semibold text-white transition-colors hover:bg-[#0a3555] active:translate-y-px"
            aria-label="Launch Form Pilot"
          >
            <Play className="size-3.5" />
            Pilot
          </button>
        </div>

        <div className="mt-3 grid grid-cols-3 gap-1.5">
          <div className="rounded-lg bg-stone-50 px-2 py-1.5">
            <p className="text-[10px] text-stone-400">Total</p>
            <p className="text-sm font-semibold tabular-nums text-stone-800">
              {stats.total}
            </p>
          </div>
          <div className="rounded-lg bg-amber-50 px-2 py-1.5">
            <p className="text-[10px] text-amber-600">Review</p>
            <p className="text-sm font-semibold tabular-nums text-amber-700">
              {stats.attention}
            </p>
          </div>
          <div className="rounded-lg bg-rose-50 px-2 py-1.5">
            <p className="text-[10px] text-rose-600">Missing</p>
            <p className="text-sm font-semibold tabular-nums text-rose-700">
              {stats.missing}
            </p>
          </div>
        </div>

        <div className="relative mt-3">
          <Search className="pointer-events-none absolute left-2.5 top-1/2 size-3.5 -translate-y-1/2 text-stone-400" />
          <input
            value={query}
            onChange={(event) => onQueryChange(event.target.value)}
            placeholder="Search facts or evidence"
            className="h-8 w-full rounded-lg border border-stone-200 bg-white pl-8 pr-2 text-xs text-stone-700 outline-none transition-colors placeholder:text-stone-400 focus:border-[#0E4268]/40 focus:ring-2 focus:ring-[#0E4268]/10"
          />
        </div>

        <div className="mt-2 grid grid-cols-4 gap-1 rounded-lg bg-stone-100 p-1">
          {(Object.keys(FILTER_LABELS) as FactFilter[]).map((item) => (
            <button
              key={item}
              type="button"
              onClick={() => onFilterChange(item)}
              className={cn(
                "rounded-md px-1.5 py-1 text-[10px] font-semibold whitespace-nowrap transition-colors",
                filter === item
                  ? "bg-white text-stone-900 shadow-sm"
                  : "text-stone-500 hover:text-stone-700",
              )}
            >
              {FILTER_LABELS[item]}
            </button>
          ))}
        </div>
      </div>

      <div className="scrollbar-thin-clean min-h-0 flex-1 overflow-y-auto">
        {filteredEntries.length > 0 ? (
          filteredEntries.map((entry) => (
            <FactListRow
              key={entry.id}
              entry={entry}
              selected={entry.id === selectedEntryId}
              onClick={() => onSelect(entry.id)}
            />
          ))
        ) : (
          <div className="flex h-full flex-col items-center justify-center p-6 text-center">
            <div className="mb-3 flex size-10 items-center justify-center rounded-xl bg-stone-100">
              <FileSearch className="size-5 text-stone-400" />
            </div>
            <p className="text-sm font-semibold text-stone-700">No facts match</p>
            <p className="mt-1 text-xs leading-relaxed text-stone-400">
              Adjust search or switch back to all facts.
            </p>
          </div>
        )}
      </div>

    </aside>
  );
}

function DetailSection({
  icon: Icon,
  title,
  action,
  children,
}: {
  icon: typeof BookOpen;
  title: string;
  action?: ReactNode;
  children: ReactNode;
}) {
  return (
    <section className="rounded-xl border border-stone-200 bg-white p-4">
      <div className="mb-3 flex items-center justify-between gap-3">
        <div className="flex items-center gap-2">
          <span className="flex size-7 items-center justify-center rounded-lg bg-stone-100">
            <Icon className="size-3.5 text-stone-500" />
          </span>
          <h4 className="text-sm font-semibold text-stone-800">{title}</h4>
        </div>
        {action}
      </div>
      {children}
    </section>
  );
}

function EvidenceFileCard({
  entry,
  evidence,
  selected,
  onSelect,
}: {
  entry: FactReviewEntry;
  evidence: EvidenceContext;
  selected: boolean;
  onSelect: () => void;
}) {
  const extractedFields = getEvidenceCheckFields(entry, evidence);
  const pageLabel =
    evidence.pageNumbers.length > 0
      ? `Pages ${evidence.pageNumbers.join(", ")}`
      : "Page reference not captured";

  return (
    <button
      type="button"
      onClick={onSelect}
      className={cn(
        "block w-full rounded-xl border bg-white p-3 text-left transition-colors",
        selected
          ? "border-[#0E4268]/40 ring-2 ring-[#0E4268]/10"
          : "border-stone-200 hover:border-stone-300 hover:bg-stone-50/40",
      )}
    >
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="truncate text-sm font-semibold text-stone-900">
            {evidence.fileName}
          </p>
          <p className="mt-0.5 truncate text-xs text-stone-500">
            {evidence.groupTitle || "Unassigned evidence"}
          </p>
        </div>
        <span className="shrink-0 rounded bg-stone-100 px-1.5 py-0.5 text-[9px] font-semibold uppercase tracking-wide text-stone-500">
          Read only
        </span>
      </div>
      <div className="mt-3">
        <p className="text-[10px] font-semibold uppercase tracking-wide text-stone-400">
          Extracted for this check
        </p>
        <div className="mt-2 grid grid-cols-1 gap-1.5 sm:grid-cols-2">
          {extractedFields.map((field) => (
            <div
              key={`${field.label}-${field.value}`}
              className="rounded-lg bg-stone-50 px-2 py-1.5"
            >
              <p className="text-[10px] font-medium text-stone-400">
                {field.label}
              </p>
              <p className="mt-0.5 truncate text-[11px] font-semibold text-stone-700">
                {field.value}
              </p>
            </div>
          ))}
        </div>
      </div>
      <div className="mt-3 flex items-center justify-between gap-2">
        <p className="truncate text-[11px] text-stone-400">
          {pageLabel} · {evidence.date ? compactDate(evidence.date) : "Date not recorded"}
        </p>
        <span className="inline-flex shrink-0 items-center gap-1 text-[10px] font-semibold text-[#0E4268]">
          <Eye className="size-3" />
          Full text
        </span>
      </div>
    </button>
  );
}

function EvidenceFullTextDialog({
  evidence,
  entry,
  onOpenChange,
}: {
  evidence: EvidenceContext | null;
  entry: FactReviewEntry;
  onOpenChange: (open: boolean) => void;
}) {
  const statusMeta = STATUS_META[entry.status];
  const pageLabel =
    evidence && evidence.pageNumbers.length > 0
      ? `Pages ${evidence.pageNumbers.join(", ")}`
      : "Page reference not captured";

  return (
    <Dialog open={Boolean(evidence)} onOpenChange={onOpenChange}>
      <DialogContent className="flex h-[82vh] w-[calc(100vw-2rem)] max-w-4xl flex-col overflow-hidden bg-white p-0">
        <DialogHeader className="shrink-0 border-b border-stone-100 px-6 py-4 pr-12">
          <div className="flex items-start gap-3">
            <span className="mt-0.5 flex size-9 shrink-0 items-center justify-center rounded-lg bg-[#0E4268]/10">
              <FileText className="size-4 text-[#0E4268]" />
            </span>
            <div className="min-w-0">
              <DialogTitle className="truncate text-base text-stone-950">
                {evidence?.fileName || "Evidence file"}
              </DialogTitle>
              <DialogDescription className="mt-1 text-xs text-stone-500">
                Read-only extracted text for {entry.label.toLowerCase()}.
              </DialogDescription>
            </div>
          </div>
        </DialogHeader>

        {evidence && (
          <>
            <div className="grid shrink-0 grid-cols-2 gap-2 border-b border-stone-100 bg-stone-50 px-6 py-3 text-[11px] md:grid-cols-4">
              <div>
                <p className="font-medium text-stone-400">Reference</p>
                <p className="mt-0.5 truncate font-semibold text-stone-700">
                  {pageLabel}
                </p>
              </div>
              <div>
                <p className="font-medium text-stone-400">Source</p>
                <p className="mt-0.5 font-semibold capitalize text-stone-700">
                  {evidence.sourceType}
                </p>
              </div>
              <div>
                <p className="font-medium text-stone-400">Type</p>
                <p className="mt-0.5 font-semibold uppercase text-stone-700">
                  {evidence.fileType || "pdf"}
                </p>
              </div>
              <div>
                <p className="font-medium text-stone-400">Check status</p>
                <p className="mt-0.5 font-semibold text-stone-700">
                  {statusMeta.label}
                </p>
              </div>
            </div>
            <pre className="scrollbar-thin-clean min-h-0 flex-1 overflow-y-auto whitespace-pre-wrap px-6 py-5 text-xs leading-6 text-stone-700">
              {getEvidenceFullText(evidence, entry)}
            </pre>
          </>
        )}
      </DialogContent>
    </Dialog>
  );
}

function MissingEvidenceDropZone({ entry }: { entry: FactReviewEntry }) {
  const [isDragging, setIsDragging] = useState(false);
  const [queuedFiles, setQueuedFiles] = useState<string[]>([]);
  const inputId = `missing-evidence-${entry.id}`;

  const queueFiles = (files: FileList | null) => {
    if (!files?.length) return;
    setQueuedFiles((current) => [
      ...current,
      ...Array.from(files).map((file) => file.name),
    ]);
  };

  const handleDrop = (event: DragEvent<HTMLLabelElement>) => {
    event.preventDefault();
    setIsDragging(false);
    queueFiles(event.dataTransfer.files);
  };

  const handleChange = (event: ChangeEvent<HTMLInputElement>) => {
    queueFiles(event.target.files);
    event.target.value = "";
  };

  return (
    <label
      htmlFor={inputId}
      onDragOver={(event) => {
        event.preventDefault();
        setIsDragging(true);
      }}
      onDragLeave={() => setIsDragging(false)}
      onDrop={handleDrop}
      className={cn(
        "block cursor-pointer rounded-xl border border-dashed p-4 transition-colors",
        isDragging
          ? "border-[#0E4268] bg-[#0E4268]/5"
          : "border-rose-200 bg-rose-50/60 hover:border-rose-300",
      )}
    >
      <input
        id={inputId}
        type="file"
        multiple
        className="sr-only"
        onChange={handleChange}
      />
      <div className="flex items-start gap-3">
        <span className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-white text-rose-600">
          <Upload className="size-4" />
        </span>
        <div className="min-w-0 flex-1">
          <p className="text-sm font-semibold text-stone-800">
            Upload evidence for this missing requirement
          </p>
          <p className="mt-1 text-xs leading-relaxed text-stone-500">
            Drag files here or click to attach evidence for {entry.label.toLowerCase()}.
          </p>
          {queuedFiles.length > 0 && (
            <div className="mt-3 space-y-1">
              {queuedFiles.map((fileName, index) => (
                <p
                  key={`${fileName}-${index}`}
                  className="truncate rounded bg-white px-2 py-1 text-[11px] font-medium text-stone-600"
                >
                  Queued: {fileName}
                </p>
              ))}
            </div>
          )}
        </div>
      </div>
    </label>
  );
}

function FactDetail({
  entry,
  ruleOverride,
  onRuleChange,
}: {
  entry: FactReviewEntry | undefined;
  ruleOverride?: string;
  onRuleChange: (entryId: string, rule: string) => void;
}) {
  const [isEditingRule, setIsEditingRule] = useState(false);
  const ruleText = ruleOverride ?? entry?.definition ?? "";
  const [draftRule, setDraftRule] = useState(ruleText);
  const [previewEvidence, setPreviewEvidence] = useState<EvidenceContext | null>(null);

  useEffect(() => {
    setDraftRule(ruleText);
    setIsEditingRule(false);
    setPreviewEvidence(null);
  }, [entry?.id, ruleText]);

  if (!entry) {
    return (
      <div className="flex h-full flex-col items-center justify-center rounded-xl border border-stone-200 bg-white p-8 text-center">
        <div className="mb-3 flex size-14 items-center justify-center rounded-2xl bg-stone-100">
          <FileSearch className="size-7 text-stone-400" />
        </div>
        <h3 className="text-sm font-semibold text-stone-800">Select a fact</h3>
        <p className="mt-1 max-w-sm text-sm leading-relaxed text-stone-500">
          Choose a fact on the left to inspect its rule, risk signals, and source evidence.
        </p>
      </div>
    );
  }

  const statusMeta = STATUS_META[entry.status];
  const StatusIcon = statusMeta.icon;
  const openIssues = entry.issues.filter((issue) => issue.status !== "resolved");
  const shouldShowUploadDropZone = entry.status === "missing";

  return (
    <div className="flex h-full min-h-0 flex-col overflow-hidden rounded-xl border border-stone-200 bg-stone-50">
      <div className="shrink-0 border-b border-stone-200 bg-white px-5 py-4">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-1.5">
              <span
                className={cn(
                  "inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-[10px] font-semibold",
                  statusMeta.badgeClass,
                )}
              >
                <StatusIcon className="size-3" />
                {statusMeta.label}
              </span>
              <span className="rounded-full bg-stone-100 px-2 py-0.5 text-[10px] font-semibold text-stone-500">
                {entry.category}
              </span>
              <span className="rounded-full bg-[#0E4268]/5 px-2 py-0.5 text-[10px] font-semibold text-[#0E4268]">
                {getSourceLabel(entry.source)}
              </span>
            </div>
            <h2 className="mt-2 text-xl font-semibold tracking-tight text-stone-950">
              {entry.label}
            </h2>
            <p className="mt-1 text-sm text-stone-500">
              {entry.value?.trim() || "No value captured yet"}
            </p>
          </div>
          <div className="rounded-xl bg-stone-50 px-3 py-2 text-right">
            <p className="text-[10px] font-medium text-stone-400">Source files</p>
            <p className="text-lg font-semibold tabular-nums text-stone-900">
              {entry.evidence.length}
            </p>
          </div>
        </div>
      </div>

      <div className="scrollbar-thin-clean min-h-0 flex-1 overflow-y-auto">
        <div className="space-y-3 p-4">
          <DetailSection
            icon={BookOpen}
            title="Fact check rule"
            action={
              !isEditingRule ? (
                <button
                  type="button"
                  onClick={() => setIsEditingRule(true)}
                  className="inline-flex items-center gap-1 rounded-md px-2 py-1 text-[11px] font-semibold text-stone-500 transition-colors hover:bg-stone-100 hover:text-[#0E4268]"
                  aria-label="Edit fact check rule"
                >
                  <Edit3 className="size-3" />
                  Edit
                </button>
              ) : null
            }
          >
            {isEditingRule ? (
              <div className="space-y-2">
                <textarea
                  value={draftRule}
                  onChange={(event) => setDraftRule(event.target.value)}
                  className="min-h-28 w-full resize-none rounded-lg border border-stone-200 bg-white p-3 text-sm leading-relaxed text-stone-700 outline-none transition-colors focus:border-[#0E4268]/40 focus:ring-2 focus:ring-[#0E4268]/10"
                />
                <div className="flex justify-end gap-2">
                  <button
                    type="button"
                    onClick={() => {
                      setDraftRule(ruleText);
                      setIsEditingRule(false);
                    }}
                    className="rounded-md px-2.5 py-1.5 text-xs font-semibold text-stone-500 transition-colors hover:bg-stone-100"
                  >
                    Cancel
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      onRuleChange(entry.id, draftRule.trim() || entry.definition);
                      setIsEditingRule(false);
                    }}
                    className="rounded-md bg-[#0E4268] px-2.5 py-1.5 text-xs font-semibold text-white transition-colors hover:bg-[#0a3555]"
                  >
                    Save rule
                  </button>
                </div>
              </div>
            ) : (
              <p className="text-sm leading-relaxed text-stone-600">
                {ruleText}
              </p>
            )}
          </DetailSection>

          {openIssues.length > 0 && (
            <DetailSection icon={AlertTriangle} title="Open risk signals">
              <div className="space-y-2">
                {openIssues.map((issue) => (
                  <div
                    key={issue.id}
                    className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2"
                  >
                    <div className="flex items-center justify-between gap-3">
                      <p className="text-xs font-semibold text-amber-900">
                        {issue.title}
                      </p>
                      <span className="rounded bg-white/70 px-1.5 py-0.5 text-[9px] font-semibold text-amber-700">
                        {issue.status.replace("_", " ")}
                      </span>
                    </div>
                    <p className="mt-1 text-xs leading-relaxed text-amber-800/80">
                      {issue.description}
                    </p>
                  </div>
                ))}
              </div>
            </DetailSection>
          )}

          <DetailSection icon={FileText} title="Source evidence files">
            <div className="space-y-3">
              {shouldShowUploadDropZone && <MissingEvidenceDropZone entry={entry} />}

              {entry.evidence.length > 0 ? (
                <div className="grid grid-cols-1 gap-3 2xl:grid-cols-2">
                  {entry.evidence.map((evidence) => (
                    <EvidenceFileCard
                      key={evidence.key}
                      entry={entry}
                      evidence={evidence}
                      selected={evidence.key === previewEvidence?.key}
                      onSelect={() => setPreviewEvidence(evidence)}
                    />
                  ))}
                </div>
              ) : (
                <div className="rounded-lg border border-dashed border-stone-200 bg-stone-50 p-4">
                  <div className="flex items-start gap-3">
                    <Info className="mt-0.5 size-4 text-stone-400" />
                    <div>
                      <p className="text-sm font-medium text-stone-700">
                        Evidence not linked
                      </p>
                      <p className="mt-1 text-xs leading-relaxed text-stone-500">
                        Connect this requirement to an uploaded file, questionnaire answer, or solicitor note before marking it ready.
                      </p>
                    </div>
                  </div>
                </div>
              )}
            </div>
          </DetailSection>
        </div>
      </div>
      <EvidenceFullTextDialog
        evidence={previewEvidence}
        entry={entry}
        onOpenChange={(open) => {
          if (!open) setPreviewEvidence(null);
        }}
      />
    </div>
  );
}

export function FactCheckWorkspace() {
  const facts = useCaseDetailStore((state) => state.facts);
  const applications = useCaseDetailStore((state) => state.applications);
  const activeApplicationId = useCaseDetailStore((state) => state.activeApplicationId);
  const selectedVisaType = useCaseDetailStore((state) => state.selectedVisaType);
  const rootItems = useCaseDetailStore((state) => state.enhancedChecklistItems);
  const rootIssues = useCaseDetailStore((state) => state.enhancedQualityIssues);
  const allFiles = useCaseDetailStore((state) => state.allFiles);
  const parties = useCaseDetailStore((state) => state.parties);
  const clientProfile = useCaseDetailStore((state) => state.clientProfile);
  const launchFormPilot = useCaseDetailStore((state) => state.launchFormPilot);
  const groups = useDocumentGroups();

  const factSidebarRef = useRef<HTMLDivElement | null>(null);
  const [query, setQuery] = useState("");
  const [filter, setFilter] = useState<FactFilter>("all");
  const [selectedEntryId, setSelectedEntryId] = useState<string | null>(null);
  const [ruleOverrides, setRuleOverrides] = useState<Record<string, string>>({});
  const [factSidebarWidth, setFactSidebarWidth] = useState(
    DEFAULT_FACT_SIDEBAR_WIDTH,
  );
  const [isResizingFactSidebar, setIsResizingFactSidebar] = useState(false);

  useEffect(() => {
    if (!isResizingFactSidebar) return;

    const previousCursor = document.body.style.cursor;
    const previousUserSelect = document.body.style.userSelect;

    const handlePointerMove = (event: PointerEvent) => {
      const sidebarLeft = factSidebarRef.current?.getBoundingClientRect().left;
      if (typeof sidebarLeft !== "number") return;

      const nextWidth = Math.round(event.clientX - sidebarLeft);
      setFactSidebarWidth(
        Math.min(
          MAX_FACT_SIDEBAR_WIDTH,
          Math.max(MIN_FACT_SIDEBAR_WIDTH, nextWidth),
        ),
      );
    };

    const stopResizing = () => {
      setIsResizingFactSidebar(false);
    };

    document.body.style.cursor = "col-resize";
    document.body.style.userSelect = "none";
    window.addEventListener("pointermove", handlePointerMove);
    window.addEventListener("pointerup", stopResizing);
    window.addEventListener("pointercancel", stopResizing);

    return () => {
      document.body.style.cursor = previousCursor;
      document.body.style.userSelect = previousUserSelect;
      window.removeEventListener("pointermove", handlePointerMove);
      window.removeEventListener("pointerup", stopResizing);
      window.removeEventListener("pointercancel", stopResizing);
    };
  }, [isResizingFactSidebar]);

  const activeApplication = useMemo(
    () => applications.find((app) => app.id === activeApplicationId),
    [activeApplicationId, applications],
  );

  const currentItems =
    activeApplication?.enhancedChecklistItems?.length
      ? activeApplication.enhancedChecklistItems
      : rootItems;
  const currentIssues =
    activeApplication?.enhancedQualityIssues?.length
      ? activeApplication.enhancedQualityIssues
      : rootIssues;

  const entries = useMemo(
    () =>
      buildFactEntries({
        facts,
        items: currentItems,
        issues: currentIssues,
        allFiles,
        groups,
        parties,
      }),
    [facts, currentItems, currentIssues, allFiles, groups, parties],
  );

  const filteredEntries = useMemo(() => {
    const normalizedQuery = query.trim().toLowerCase();
    return entries.filter((entry) => {
      const matchesFilter =
        filter === "all" ||
        (filter === "attention" && ["conflict", "review"].includes(entry.status)) ||
        (filter === "verified" && entry.status === "verified") ||
        (filter === "missing" && entry.status === "missing");

      if (!matchesFilter) return false;
      if (!normalizedQuery) return true;

      const haystack = [
        entry.label,
        entry.value,
        entry.category,
        entry.formMapping,
        ...entry.evidence.map((evidence) => evidence.fileName),
      ]
        .filter(Boolean)
        .join(" ")
        .toLowerCase();

      return haystack.includes(normalizedQuery);
    });
  }, [entries, filter, query]);

  const selectedEntry =
    entries.find((entry) => entry.id === selectedEntryId) ??
    filteredEntries[0] ??
    entries[0];

  const visaConfig = activeApplication
    ? getVisaConfig(activeApplication.visaType)
    : selectedVisaType
      ? getVisaConfig(selectedVisaType)
      : null;
  const visaLabel = visaConfig?.name || "Visa application";
  const applicant = useMemo(
    () => getCurrentApplicant(activeApplication, parties),
    [activeApplication, parties],
  );
  const workspaceGridStyle = {
    "--fact-sidebar-width": `${factSidebarWidth}px`,
  } as CSSProperties;
  const handleFactSidebarResizeStart = (
    event: ReactPointerEvent<HTMLButtonElement>,
  ) => {
    event.preventDefault();
    setIsResizingFactSidebar(true);
  };

  return (
    <>
      <div
        className="grid min-h-0 flex-1 grid-cols-1 gap-3 xl:grid-cols-[var(--fact-sidebar-width)_minmax(0,1fr)_260px] 2xl:grid-cols-[var(--fact-sidebar-width)_minmax(0,1fr)_280px]"
        style={workspaceGridStyle}
      >
        <div ref={factSidebarRef} className="relative min-h-0 w-full">
          <FactSidebar
            entries={entries}
            filteredEntries={filteredEntries}
            selectedEntryId={selectedEntry?.id}
            filter={filter}
            query={query}
            onFilterChange={setFilter}
            onQueryChange={setQuery}
            onSelect={(entryId) => {
              setSelectedEntryId(entryId);
            }}
            onLaunchFormPilot={launchFormPilot}
            applicationLabel={getApplicationLabel(activeApplication, parties)}
            visaLabel={visaLabel}
          />
          <button
            type="button"
            aria-label="Resize Fact Checks sidebar"
            onPointerDown={handleFactSidebarResizeStart}
            onDoubleClick={() => setFactSidebarWidth(DEFAULT_FACT_SIDEBAR_WIDTH)}
            className={cn(
              "group absolute -right-2 top-0 z-10 hidden h-full w-4 cursor-col-resize touch-none items-center justify-center xl:flex",
              isResizingFactSidebar && "cursor-col-resize",
            )}
          >
            <span
              className={cn(
                "h-12 w-1 rounded-full bg-stone-200 transition-colors group-hover:bg-[#0E4268]/50",
                isResizingFactSidebar && "bg-[#0E4268]",
              )}
            />
          </button>
        </div>

        <main className="min-h-0 min-w-0 flex-1">
          <FactDetail
            entry={selectedEntry}
            ruleOverride={selectedEntry ? ruleOverrides[selectedEntry.id] : undefined}
            onRuleChange={(entryId, rule) =>
              setRuleOverrides((current) => ({ ...current, [entryId]: rule }))
            }
          />
        </main>

        <ApplicantProfileSidebar
          activeApplication={activeApplication}
          applicant={applicant}
          clientProfile={clientProfile}
          facts={facts}
          entries={entries}
          visaLabel={visaLabel}
        />
      </div>
    </>
  );
}
