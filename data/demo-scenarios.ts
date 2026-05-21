/**
 * Demo scenarios for reviewing all Matter/Application/Party features.
 *
 * Scenario matrix:
 * ┌─────────────────┬──────────────┬──────────────┬────────┬───────────┐
 * │ Case ID         │ Visa Type    │ Applications │ Parties│ Phase     │
 * ├─────────────────┼──────────────┼──────────────┼────────┼───────────┤
 * │ case-001 Hassan │ Skilled Work │ 1 (checklist)│ 1      │ checklist │
 * │ case-002 Garcia │ null (fresh) │ 0            │ 1      │ n/a       │
 * │ case-003 Tanaka │ Visitor      │ 1 (ready)    │ 1      │ form_pilot│
 * │ case-004 Patel  │ Partner      │ 3 (family)   │ 4      │ mixed     │
 * │ case-005 Müller │ Skilled Work │ 1 (assessing)│ 2      │ questnr   │
 * └─────────────────┴──────────────┴──────────────┴────────┴───────────┘
 */

import type { PassportInfo } from "@/types";
import type {
  Application,
  MatterParty,
  Fact,
  EnhancedChecklistItem,
  EnhancedQualityIssue,
  RequiredEvidence,
  DocumentFile,
  DocumentGroup,
  CaseNotesSummary,
  ApplicationPhase,
} from "@/types/case-detail";

// ─── Helpers ────────────────────────────────────────────

function makeFile(id: string, name: string, opts?: Partial<DocumentFile>): DocumentFile {
  return {
    id,
    name,
    size: "1.2 MB",
    pages: opts?.pages ?? 2,
    date: "2024-01-15",
    type: "pdf",
    containerIds: opts?.containerIds ?? [],
    isNew: false,
    isAnalyzed: opts?.isAnalyzed ?? false,
    ...opts,
  };
}

function makeGroup(id: string, title: string, tag: string, fileIds: string[], status: "pending" | "reviewed" = "reviewed"): DocumentGroup {
  return {
    id,
    title,
    originalTitle: title,
    tag,
    status,
    fileIds,
    files: [],
  };
}

function makeFact(type: string, label: string, value: string, source: "document" | "questionnaire" | "manual" = "document"): Fact {
  return {
    id: `fact_${type}_${Math.random().toString(36).slice(2, 7)}`,
    type,
    label,
    value,
    confidence: source === "document" ? "extracted" : "manual",
    provenance: { sourceType: source, fileName: source === "document" ? "Passport" : undefined },
    createdAt: "2024-01-15T10:00:00Z",
    updatedAt: "2024-01-15T10:00:00Z",
  };
}

function makeParty(role: MatterParty["role"], name: string, passport?: PassportInfo, opts?: Partial<MatterParty>): MatterParty {
  return {
    id: `party_${name.toLowerCase().replace(/\s/g, "_")}`,
    role,
    name,
    passport,
    isPrimary: role === "applicant" && !opts?.relationship,
    createdAt: "2024-01-15T10:00:00Z",
    ...opts,
  };
}

function makeEvidence(id: string, name: string, isUploaded: boolean, linkedFileName?: string): RequiredEvidence {
  return {
    id,
    name,
    isUploaded,
    linkedFileName,
    linkedFileId: isUploaded ? `file_${id}` : undefined,
    isMandatory: true,
  };
}

function makeChecklistItem(
  id: string,
  section: EnhancedChecklistItem["section"],
  field: string,
  label: string,
  value: string,
  status: EnhancedChecklistItem["status"],
  source: EnhancedChecklistItem["source"] = "extracted",
): EnhancedChecklistItem {
  return {
    id,
    section,
    field,
    label,
    value,
    status,
    source,
    isRequired: true,
    isEditable: true,
    linkedDocuments: [],
    requiredEvidence: [],
  };
}

function makeApplication(
  id: string,
  visaType: Application["visaType"],
  phase: ApplicationPhase,
  opts?: Partial<Application>,
): Application {
  return {
    id,
    visaType,
    status: phase === "form_pilot" ? "ready" : "in_progress",
    createdAt: "2024-01-15T10:00:00Z",
    applicationPhase: phase,
    questionnaireAnswers: {},
    isAnalyzingDocuments: false,
    analysisProgress: 0,
    lastAnalysisAt: null,
    analyzedFileIds: [],
    analyzedFiles: [],
    formSchema: null,
    formPilotStatus: { totalSessions: 0, lastRunAt: null, lastRunStatus: null },
    applicationChecklistItems: [],
    enhancedChecklistItems: [],
    enhancedQualityIssues: [],
    qualityIssues: [],
    selectedChecklistItemId: null,
    selectedIssueId: null,
    forwardModalOpen: false,
    forwardModalIssueId: null,
    checklistSectionExpanded: {},
    assessmentReferenceDocIds: [],
    sectionReferenceDocIds: {},
    sectionsPendingReanalysis: [],
    ...opts,
  };
}

// ─── Scenario Data ──────────────────────────────────────

export interface DemoScenario {
  caseNotesSummary: CaseNotesSummary;
  allFiles: Record<string, DocumentFile>;
  documentGroups: DocumentGroup[];
  facts: Fact[];
  parties: MatterParty[];
  applications: Application[];
  activeApplicationId: string | null;
  selectedVisaType: Application["visaType"] | null;
  applicationPhase: ApplicationPhase;
  questionnaireAnswers: Record<string, string>;
  enhancedChecklistItems: EnhancedChecklistItem[];
  enhancedQualityIssues: EnhancedQualityIssue[];
  lastAnalysisAt: string | null;
  clientProfile: {
    passport?: PassportInfo;
    contactInfo?: { email?: string; phone?: string; address?: string };
    completeness: number;
  };
}

// ─────────────────────────────────────────────────────────
// SCENARIO 1: Hassan — Single App, Checklist Phase
// A Skilled Worker application mid-review with checklist populated
// ─────────────────────────────────────────────────────────

const hassanPassport: PassportInfo = {
  givenNames: "Ahmed",
  surname: "Hassan",
  nationality: "Egyptian",
  countryOfBirth: "Egypt",
  dateOfBirth: "1988-05-15",
  sex: "M",
  dateOfIssue: "2020-03-01",
  dateOfExpiry: "2030-03-01",
  passportNumber: "A12345678",
  mrzLine1: "P<EGYHASSAN<<AHMED<<<<<<<<<<<<<<<<<<<<<<<<<<",
  mrzLine2: "A123456782EGY8805159M3003015<<<<<<<<<<<<<<06",
};

const hassanFiles: Record<string, DocumentFile> = {
  h_pp1: makeFile("h_pp1", "Passport_Cover.pdf", { containerIds: ["h_passport"], pages: 1, isAnalyzed: true }),
  h_pp2: makeFile("h_pp2", "Passport_Bio_Page.pdf", { containerIds: ["h_passport"], pages: 1, isAnalyzed: true }),
  h_pp3: makeFile("h_pp3", "Passport_Visa_Page_2015.pdf", { containerIds: ["h_passport"], pages: 1, isAnalyzed: true }),
  h_pp4: makeFile("h_pp4", "Passport_Entry_Stamp_2018.pdf", { containerIds: ["h_passport"], pages: 1, isAnalyzed: true }),
  h_pp5: makeFile("h_pp5", "Passport_Blank_Page.pdf", { containerIds: ["h_passport"], pages: 1, isAnalyzed: true }),
  h_pp6: makeFile("h_pp6", "Passport_Back_Cover.pdf", { containerIds: ["h_passport"], pages: 1, isAnalyzed: true }),
  h_bank1: makeFile("h_bank1", "HSBC_Statement_Jan_Page_1.pdf", { containerIds: ["h_bank"], pages: 1, isAnalyzed: true }),
  h_bank2: makeFile("h_bank2", "HSBC_Statement_Jan_Page_2.pdf", { containerIds: ["h_bank"], pages: 1, isAnalyzed: true }),
  h_bank3: makeFile("h_bank3", "HSBC_Statement_Feb_Page_1.pdf", { containerIds: ["h_bank"], pages: 1, isAnalyzed: true }),
  h_bank4: makeFile("h_bank4", "HSBC_Statement_Feb_Page_2.pdf", { containerIds: ["h_bank"], pages: 1, isAnalyzed: true }),
  h_bank5: makeFile("h_bank5", "HSBC_Statement_Mar_Page_1.pdf", { containerIds: ["h_bank"], pages: 1, isAnalyzed: true }),
  h_bank6: makeFile("h_bank6", "HSBC_Statement_Mar_Page_2.pdf", { containerIds: ["h_bank"], pages: 1, isAnalyzed: true }),
  h_bank7: makeFile("h_bank7", "HSBC_Statement_Apr_Page_1.pdf", { containerIds: ["h_bank"], pages: 1, isAnalyzed: true }),
  h_bank8: makeFile("h_bank8", "HSBC_Statement_Apr_Page_2.pdf", { containerIds: ["h_bank"], pages: 1, isAnalyzed: true }),
  h_bank9: makeFile("h_bank9", "HSBC_Statement_May_Page_1.pdf", { containerIds: ["h_bank"], pages: 1, isAnalyzed: true }),
  h_bank10: makeFile("h_bank10", "HSBC_Statement_May_Page_2.pdf", { containerIds: ["h_bank"], pages: 1, isAnalyzed: true }),
  h_bank11: makeFile("h_bank11", "HSBC_Statement_Jun_Page_1.pdf", { containerIds: ["h_bank"], pages: 1, isAnalyzed: true }),
  h_bank12: makeFile("h_bank12", "HSBC_Statement_Jun_Page_2.pdf", { containerIds: ["h_bank"], pages: 1, isAnalyzed: true }),
  h_payslip1: makeFile("h_payslip1", "Payslip_Apr_Misclassified.pdf", { containerIds: ["h_bank"], pages: 1, isAnalyzed: true }),
  h_payslip2: makeFile("h_payslip2", "Payslip_May_Misclassified.pdf", { containerIds: ["h_bank"], pages: 1, isAnalyzed: true }),
  h_payslip3: makeFile("h_payslip3", "Payslip_Jun_Misclassified.pdf", { containerIds: ["h_bank"], pages: 1, isAnalyzed: true }),
  h_emp1: makeFile("h_emp1", "Employment_Letter_Page_1.pdf", { containerIds: ["h_employment"], pages: 1, isAnalyzed: true }),
  h_emp2: makeFile("h_emp2", "Employment_Letter_Page_2.pdf", { containerIds: ["h_employment"], pages: 1, isAnalyzed: true }),
  h_emp3: makeFile("h_emp3", "Employment_Contract_Extract.pdf", { containerIds: ["h_employment"], pages: 1, isAnalyzed: true }),
  h_cos1: makeFile("h_cos1", "Certificate_of_Sponsorship_Page_1.pdf", { containerIds: ["h_cos"], pages: 1, isAnalyzed: true }),
  h_cos2: makeFile("h_cos2", "Certificate_of_Sponsorship_Page_2.pdf", { containerIds: ["h_cos"], pages: 1, isAnalyzed: true }),
  h_cos3: makeFile("h_cos3", "Sponsor_Licence_Extract.pdf", { containerIds: ["h_cos"], pages: 1, isAnalyzed: true }),
  h_edu1: makeFile("h_edu1", "BSc_Degree_Certificate.pdf", { containerIds: ["h_education"], isAnalyzed: true }),
  h_edu2: makeFile("h_edu2", "IELTS_Result.pdf", { containerIds: ["h_education"], isAnalyzed: true }),
  h_cn1: makeFile("h_cn1", "Case_Notes_Hassan.pdf", { containerIds: ["h_casenotes"], pages: 5 }),
};

const hassanChecklistItems: EnhancedChecklistItem[] = [
  { ...makeChecklistItem("hc_1", "personal", "full_name", "Full Name", "Ahmed Hassan", "complete"),
    requiredEvidence: [makeEvidence("hev_passport", "Valid Passport", true, "Passport_Bio_Page.pdf")] },
  makeChecklistItem("hc_2", "personal", "dob", "Date of Birth", "15 May 1988", "complete"),
  makeChecklistItem("hc_3", "personal", "nationality", "Nationality", "Egyptian", "complete"),
  makeChecklistItem("hc_4", "personal", "passport_number", "Passport Number", "A12345678", "complete"),
  { ...makeChecklistItem("hc_5", "employment", "employer", "Employer Name", "ACME Technology Ltd", "complete", "questionnaire"),
    requiredEvidence: [
      makeEvidence("hev_emp_letter", "Employment Letter", true, "Employment_Letter.pdf"),
      makeEvidence("hev_cos", "Certificate of Sponsorship", true, "Certificate_of_Sponsorship.pdf"),
    ] },
  makeChecklistItem("hc_6", "employment", "job_title", "Job Title", "Senior Software Engineer", "complete", "questionnaire"),
  { ...makeChecklistItem("hc_7", "employment", "salary", "Annual Salary", "£55,000", "complete", "extracted"),
    requiredEvidence: [makeEvidence("hev_payslips", "Payslips (3 months)", false)] },
  makeChecklistItem("hc_8", "employment", "cos_number", "CoS Reference", "COS-2024-00123", "complete", "extracted"),
  { ...makeChecklistItem("hc_9", "financial", "bank_balance", "Bank Balance", "£28,500", "complete", "extracted"),
    requiredEvidence: [makeEvidence("hev_bank", "Bank Statements (3 months)", true, "HSBC_Statement_Jan.pdf")] },
  { ...makeChecklistItem("hc_10", "financial", "maintenance", "Maintenance Funds", "", "missing", null),
    requiredEvidence: [makeEvidence("hev_maintenance", "Maintenance Funds Evidence", false)] },
  { ...makeChecklistItem("hc_11", "education", "qualification", "Highest Qualification", "BSc Computer Science", "complete", "extracted"),
    requiredEvidence: [makeEvidence("hev_degree", "Degree Certificate", true, "BSc_Degree_Certificate.pdf")] },
  { ...makeChecklistItem("hc_12", "education", "english_level", "English Language", "IELTS 7.5", "complete", "extracted"),
    requiredEvidence: [makeEvidence("hev_ielts", "IELTS/SELT Certificate", true, "IELTS_Result.pdf")] },
  { ...makeChecklistItem("hc_13", "travel", "previous_uk_visa", "Previous UK Visa", "", "missing", null),
    requiredEvidence: [makeEvidence("hev_prev_visa", "Previous Visa / BRP", false)] },
  { ...makeChecklistItem("hc_14", "travel", "travel_history", "Travel History", "", "missing", null),
    requiredEvidence: [makeEvidence("hev_travel", "Travel History Evidence", false)] },
];

const hassanIssues: EnhancedQualityIssue[] = [
  {
    id: "hi_1",
    type: "missing",
    severity: "warning",
    title: "Maintenance funds evidence missing",
    description: "No evidence of £1,270 maintenance funds for 28 consecutive days",
    linkedChecklistItemId: "hc_10",
    linkedFileIds: [],
    status: "open",
    history: [],
    notes: [],
    createdAt: "2024-01-16T10:00:00Z",
    updatedAt: "2024-01-16T10:00:00Z",
  },
  {
    id: "hi_2",
    type: "missing",
    severity: "error",
    title: "Previous UK visa history not provided",
    description: "Applicant mentioned prior Tier 4 Student visa but no evidence uploaded",
    linkedChecklistItemId: "hc_13",
    linkedFileIds: [],
    status: "forwarded",
    history: [
      { id: "hh_1", action: "forwarded", timestamp: "2024-01-17T09:00:00Z", performedBy: { id: "user-001", name: "John Smith" }, details: "Forwarded to client for missing visa evidence" },
    ],
    forwardData: {
      method: "email",
      recipientEmail: "ahmed.hassan@email.com",
      message: "Please provide your previous UK visa (Tier 4 Student 2015-2018) or the relevant passport pages showing stamps.",
      sentAt: "2024-01-17T09:00:00Z",
    },
    notes: [],
    createdAt: "2024-01-16T10:00:00Z",
    updatedAt: "2024-01-17T09:00:00Z",
  },
];

const hassanScenario: DemoScenario = {
  caseNotesSummary: {
    summary: "Client seeking Skilled Worker visa for a Senior Software Engineer position at ACME Technology Ltd. Has previous UK visa history (Tier 4 Student, 2015-2018). Strong financial background with verified savings. Main concern is ensuring CoS documentation is complete.",
    clientBackground: "Egyptian national currently residing in London. Has worked in tech industry for 8+ years.",
    keyDates: ["CoS expected: Feb 2024", "Target application: Mar 2024"],
    extractedAt: "2024-01-15T10:00:00Z",
  },
  allFiles: hassanFiles,
  documentGroups: [
    makeGroup("h_unclassified", "Unclassified", "unclassified", [], "pending"),
    makeGroup("h_casenotes", "Case Notes", "case-notes", ["h_cn1"]),
    makeGroup("h_passport", "Passport", "passport", ["h_pp1", "h_pp2", "h_pp3", "h_pp4", "h_pp5", "h_pp6"]),
    makeGroup("h_bank", "Bank Statements", "bank-statement", [
      "h_bank1",
      "h_bank2",
      "h_bank3",
      "h_bank4",
      "h_bank5",
      "h_bank6",
      "h_bank7",
      "h_bank8",
      "h_bank9",
      "h_bank10",
      "h_bank11",
      "h_bank12",
      "h_payslip1",
      "h_payslip2",
      "h_payslip3",
    ]),
    makeGroup("h_employment", "Employment Letter", "employment", ["h_emp1", "h_emp2", "h_emp3"]),
    makeGroup("h_cos", "Certificate of Sponsorship", "sponsorship", ["h_cos1", "h_cos2", "h_cos3"]),
    makeGroup("h_education", "Education & English", "education", ["h_edu1", "h_edu2"]),
  ],
  facts: [
    makeFact("full_name", "Full Name", "Ahmed Hassan"),
    makeFact("date_of_birth", "Date of Birth", "1988-05-15"),
    makeFact("nationality", "Nationality", "Egyptian"),
    makeFact("passport_number", "Passport Number", "A12345678"),
    makeFact("employer", "Employer", "ACME Technology Ltd", "questionnaire"),
    makeFact("job_title", "Job Title", "Senior Software Engineer", "questionnaire"),
    makeFact("salary", "Annual Salary", "£55,000", "document"),
    makeFact("english_level", "English Level", "IELTS 7.5", "document"),
  ],
  parties: [
    makeParty("applicant", "Ahmed Hassan", hassanPassport),
  ],
  applications: [
    makeApplication("app_hassan_sw", "skilled-worker", "checklist", {
      label: "Main Applicant",
      lastAnalysisAt: "2024-01-16T10:00:00Z",
      analyzedFileIds: Object.keys(hassanFiles),
      analyzedFiles: Object.values(hassanFiles).map((f) => ({ id: f.id, name: f.name, groupTitle: "—", pages: f.pages || 1, analyzedAt: "2024-01-16T10:00:00Z" })),
      questionnaireAnswers: {
        location: "in_uk",
        has_cos: "yes",
        salary_type: "standard",
        has_dependants: "no",
        shortage_occupation: "no",
        new_entrant: "no",
        relevant_phd: "no",
        english_exemption: "no",
        maintenance_exemption: "no",
        previous_refusals: "no",
        criminal_convictions: "no",
      },
      enhancedChecklistItems: hassanChecklistItems,
      enhancedQualityIssues: hassanIssues,
    }),
  ],
  activeApplicationId: "app_hassan_sw",
  selectedVisaType: "skilled-worker",
  applicationPhase: "checklist",
  questionnaireAnswers: {
    location: "in_uk",
    has_cos: "yes",
    salary_type: "standard",
    has_dependants: "no",
  },
  enhancedChecklistItems: hassanChecklistItems,
  enhancedQualityIssues: hassanIssues,
  lastAnalysisAt: "2024-01-16T10:00:00Z",
  clientProfile: {
    passport: hassanPassport,
    contactInfo: { email: "ahmed.hassan@email.com", phone: "+44 7700 900123" },
    completeness: 100,
  },
};

// ─────────────────────────────────────────────────────────
// SCENARIO 2: Garcia — Fresh Matter, No Application Yet
// Brand new intake — only passport and case notes uploaded, no visa selected
// ─────────────────────────────────────────────────────────

const garciaPassport: PassportInfo = {
  givenNames: "Maria",
  surname: "Garcia",
  nationality: "Spanish",
  countryOfBirth: "Spain",
  dateOfBirth: "1992-08-22",
  sex: "F",
  dateOfIssue: "2021-06-15",
  dateOfExpiry: "2031-06-15",
  passportNumber: "ESP123456",
};

const garciaFiles: Record<string, DocumentFile> = {
  g_pp1: makeFile("g_pp1", "Passport_Garcia.pdf", { containerIds: ["g_passport"], pages: 3 }),
  g_cn1: makeFile("g_cn1", "Case_Notes_Garcia.pdf", { containerIds: ["g_casenotes"], pages: 2 }),
  g_bank1: makeFile("g_bank1", "Santander_Statement.pdf", { containerIds: ["g_bank"], pages: 6 }),
  g_tax1: makeFile("g_tax1", "HMRC_Tax_Return.pdf", { containerIds: ["g_unclassified"], pages: 4, isNew: true }),
};

const garciaScenario: DemoScenario = {
  caseNotesSummary: {
    summary: "Client has lived in the UK for 7 years on various visas. Seeking permanent settlement or naturalisation. Need to determine the best route based on residence history and current visa status.",
    clientBackground: "Spanish national, has been in UK since 2017. Currently on Skilled Worker visa.",
    keyDates: ["Current visa expires: Aug 2025", "5-year residency mark: Sep 2022"],
    extractedAt: "2024-01-16T09:00:00Z",
  },
  allFiles: garciaFiles,
  documentGroups: [
    makeGroup("g_unclassified", "Unclassified", "unclassified", ["g_tax1"], "pending"),
    makeGroup("g_casenotes", "Case Notes", "case-notes", ["g_cn1"]),
    makeGroup("g_passport", "Passport", "passport", ["g_pp1"], "pending"),
    makeGroup("g_bank", "Bank Statements", "bank-statement", ["g_bank1"], "pending"),
  ],
  facts: [
    makeFact("full_name", "Full Name", "Maria Garcia"),
    makeFact("date_of_birth", "Date of Birth", "1992-08-22"),
    makeFact("nationality", "Nationality", "Spanish"),
    makeFact("passport_number", "Passport Number", "ESP123456"),
  ],
  parties: [
    makeParty("applicant", "Maria Garcia", garciaPassport),
  ],
  applications: [],
  activeApplicationId: null,
  selectedVisaType: null,
  applicationPhase: "analyzing",
  questionnaireAnswers: {},
  enhancedChecklistItems: [],
  enhancedQualityIssues: [],
  lastAnalysisAt: null,
  clientProfile: {
    passport: garciaPassport,
    contactInfo: { email: "maria.garcia@email.com" },
    completeness: 66,
  },
};

// ─────────────────────────────────────────────────────────
// SCENARIO 3: Tanaka — Visitor, Ready / Form Pilot
// Everything complete, form pilot ready to launch
// ─────────────────────────────────────────────────────────

const tanakaPassport: PassportInfo = {
  givenNames: "Yuki",
  surname: "Tanaka",
  nationality: "Japanese",
  countryOfBirth: "Japan",
  dateOfBirth: "2000-12-03",
  sex: "F",
  dateOfIssue: "2022-01-10",
  dateOfExpiry: "2032-01-10",
  passportNumber: "TK9876543",
};

const tanakaChecklistItems: EnhancedChecklistItem[] = [
  { ...makeChecklistItem("tc_1", "personal", "full_name", "Full Name", "Yuki Tanaka", "complete"),
    requiredEvidence: [makeEvidence("tev_passport", "Valid Passport", true, "Passport_Tanaka.pdf")] },
  makeChecklistItem("tc_2", "personal", "dob", "Date of Birth", "3 December 2000", "complete"),
  makeChecklistItem("tc_3", "personal", "nationality", "Nationality", "Japanese", "complete"),
  { ...makeChecklistItem("tc_4", "travel", "purpose", "Purpose of Visit", "Tourism — 2 weeks holiday", "complete", "questionnaire"),
    requiredEvidence: [makeEvidence("tev_flight", "Flight Itinerary", true, "Flight_Itinerary.pdf")] },
  makeChecklistItem("tc_5", "travel", "dates", "Travel Dates", "15 Mar – 29 Mar 2024", "complete", "questionnaire"),
  { ...makeChecklistItem("tc_6", "financial", "funds", "Available Funds", "¥1,200,000 (~£6,500)", "complete", "extracted"),
    requiredEvidence: [makeEvidence("tev_bank", "Bank Statement", true, "Mizuho_Statement.pdf")] },
  { ...makeChecklistItem("tc_7", "travel", "accommodation", "Accommodation", "Hilton London, booking ref HL-9832", "complete", "questionnaire"),
    requiredEvidence: [makeEvidence("tev_hotel", "Hotel Booking Confirmation", true, "Hotel_Booking.pdf")] },
];

const tanakaFiles: Record<string, DocumentFile> = {
  t_pp1: makeFile("t_pp1", "Passport_Tanaka.pdf", { containerIds: ["t_passport"], isAnalyzed: true }),
  t_bank1: makeFile("t_bank1", "Mizuho_Statement.pdf", { containerIds: ["t_bank"], pages: 3, isAnalyzed: true }),
  t_itin1: makeFile("t_itin1", "Flight_Itinerary.pdf", { containerIds: ["t_travel"], isAnalyzed: true }),
  t_hotel1: makeFile("t_hotel1", "Hotel_Booking.pdf", { containerIds: ["t_travel"], isAnalyzed: true }),
  t_cn1: makeFile("t_cn1", "Case_Notes_Tanaka.pdf", { containerIds: ["t_casenotes"], pages: 2 }),
};

const tanakaScenario: DemoScenario = {
  caseNotesSummary: {
    summary: "Standard tourist visa for a 2-week holiday in London. Client has strong financial evidence and confirmed accommodation. Low-risk application.",
    clientBackground: "Japanese national, university student (age 23). First visit to the UK.",
    keyDates: ["Travel: 15-29 Mar 2024", "Visa application target: Feb 2024"],
    extractedAt: "2024-01-10T11:00:00Z",
  },
  allFiles: tanakaFiles,
  documentGroups: [
    makeGroup("t_unclassified", "Unclassified", "unclassified", []),
    makeGroup("t_casenotes", "Case Notes", "case-notes", ["t_cn1"]),
    makeGroup("t_passport", "Passport", "passport", ["t_pp1"]),
    makeGroup("t_bank", "Bank Statement", "bank-statement", ["t_bank1"]),
    makeGroup("t_travel", "Travel Documents", "travel", ["t_itin1", "t_hotel1"]),
  ],
  facts: [
    makeFact("full_name", "Full Name", "Yuki Tanaka"),
    makeFact("date_of_birth", "Date of Birth", "2000-12-03"),
    makeFact("nationality", "Nationality", "Japanese"),
  ],
  parties: [
    makeParty("applicant", "Yuki Tanaka", tanakaPassport),
  ],
  applications: [
    makeApplication("app_tanaka_vis", "visitor", "form_pilot", {
      lastAnalysisAt: "2024-01-12T10:00:00Z",
      analyzedFileIds: Object.keys(tanakaFiles),
      analyzedFiles: Object.values(tanakaFiles).map((f) => ({ id: f.id, name: f.name, groupTitle: "—", pages: f.pages || 1, analyzedAt: "2024-01-16T10:00:00Z" })),
      questionnaireAnswers: { purpose: "tourism", duration: "2_weeks", accommodation: "hotel" },
      enhancedChecklistItems: tanakaChecklistItems,
      formPilotStatus: { totalSessions: 1, lastRunAt: "2024-01-14T15:00:00Z", lastRunStatus: "success" },
      status: "ready",
    }),
  ],
  activeApplicationId: "app_tanaka_vis",
  selectedVisaType: "visitor",
  applicationPhase: "form_pilot",
  questionnaireAnswers: { purpose: "tourism", duration: "2_weeks", accommodation: "hotel" },
  enhancedChecklistItems: tanakaChecklistItems,
  enhancedQualityIssues: [],
  lastAnalysisAt: "2024-01-12T10:00:00Z",
  clientProfile: {
    passport: tanakaPassport,
    contactInfo: { email: "yuki.tanaka@email.com" },
    completeness: 66,
  },
};

// ─────────────────────────────────────────────────────────
// SCENARIO 4: Patel Family — Multi-Application, Multi-Party
// Partner visa: main applicant + sponsor + 2 dependants = 3 applications
// ─────────────────────────────────────────────────────────

const priyaPassport: PassportInfo = {
  givenNames: "Priya",
  surname: "Patel",
  nationality: "Indian",
  countryOfBirth: "India",
  dateOfBirth: "1990-03-12",
  sex: "F",
  dateOfIssue: "2019-11-01",
  dateOfExpiry: "2029-11-01",
  passportNumber: "IND789012",
};

const jamesPassport: PassportInfo = {
  givenNames: "James",
  surname: "Patel",
  nationality: "British",
  countryOfBirth: "United Kingdom",
  dateOfBirth: "1987-07-20",
  sex: "M",
  dateOfIssue: "2020-05-10",
  dateOfExpiry: "2030-05-10",
  passportNumber: "GBR456789",
};

const patelMainChecklist: EnhancedChecklistItem[] = [
  { ...makeChecklistItem("pc_1", "personal", "full_name", "Full Name", "Priya Patel", "complete"),
    requiredEvidence: [makeEvidence("pev_passport", "Applicant Passport", true, "Passport_Priya_Patel.pdf")] },
  makeChecklistItem("pc_2", "personal", "dob", "Date of Birth", "12 March 1990", "complete"),
  makeChecklistItem("pc_3", "personal", "nationality", "Nationality", "Indian", "complete"),
  { ...makeChecklistItem("pc_4", "personal", "sponsor_name", "Sponsor Name", "James Patel", "complete", "questionnaire"),
    requiredEvidence: [makeEvidence("pev_sponsor_pp", "Sponsor Passport", true, "Passport_James_Patel.pdf")] },
  { ...makeChecklistItem("pc_5", "personal", "relationship", "Relationship to Sponsor", "Spouse (married 2018)", "complete", "questionnaire"),
    requiredEvidence: [
      makeEvidence("pev_marriage", "Marriage Certificate", false),
      makeEvidence("pev_photos", "Relationship Photos", true, "Wedding_Photos.pdf"),
      makeEvidence("pev_comms", "Communication Evidence", true, "WhatsApp_Chat_Export.pdf"),
    ] },
  { ...makeChecklistItem("pc_6", "financial", "sponsor_income", "Sponsor Annual Income", "£42,000", "complete", "extracted"),
    requiredEvidence: [
      makeEvidence("pev_emp", "Sponsor Employment Letter", true, "James_Employment_Letter.pdf"),
      makeEvidence("pev_payslips", "Sponsor Payslips (6 months)", true, "James_Payslip_Jan.pdf"),
    ] },
  { ...makeChecklistItem("pc_7", "financial", "savings", "Combined Savings", "£18,000", "complete", "extracted"),
    requiredEvidence: [makeEvidence("pev_bank", "Bank Statements (6 months)", true, "Barclays_Joint_Statement.pdf")] },
  { ...makeChecklistItem("pc_8", "personal", "marriage_cert", "Marriage Certificate", "", "missing", null),
    requiredEvidence: [makeEvidence("pev_marriage_cert", "Official Marriage Certificate", false)] },
  { ...makeChecklistItem("pc_9", "personal", "relationship_evidence", "Relationship Evidence", "", "partial", null),
    requiredEvidence: [makeEvidence("pev_cohabitation", "Cohabitation Proof", false)] },
  { ...makeChecklistItem("pc_10", "personal", "english_test", "English Language", "IELTS 6.0 (A2)", "complete", "extracted"),
    requiredEvidence: [makeEvidence("pev_ielts", "IELTS Certificate", true, "Priya_IELTS_Result.pdf")] },
];

const patelChild1Checklist: EnhancedChecklistItem[] = [
  makeChecklistItem("pcc1_1", "personal", "child_name", "Child Name", "Anika Patel", "complete", "questionnaire"),
  makeChecklistItem("pcc1_2", "personal", "child_dob", "Date of Birth", "15 June 2020", "complete", "extracted"),
  { ...makeChecklistItem("pcc1_3", "personal", "birth_cert", "Birth Certificate", "", "missing", null),
    requiredEvidence: [makeEvidence("pc1ev_birth", "Birth Certificate", true, "Birth_Certificate_Anika.pdf")] },
  { ...makeChecklistItem("pcc1_4", "personal", "parent_consent", "Parental Consent", "", "missing", null),
    requiredEvidence: [makeEvidence("pc1ev_consent", "Parental Consent Letter", false)] },
];

const patelChild2Checklist: EnhancedChecklistItem[] = [
  makeChecklistItem("pcc2_1", "personal", "child_name", "Child Name", "Rohan Patel", "complete", "questionnaire"),
  makeChecklistItem("pcc2_2", "personal", "child_dob", "Date of Birth", "3 January 2023", "complete", "questionnaire"),
  { ...makeChecklistItem("pcc2_3", "personal", "birth_cert", "Birth Certificate", "", "missing", null),
    requiredEvidence: [makeEvidence("pc2ev_birth", "Birth Certificate", false)] },
];

const patelFiles: Record<string, DocumentFile> = {
  // ── Personal ──
  p_pp_priya: makeFile("p_pp_priya", "Passport_Priya_Patel.pdf", { containerIds: ["p_passport_priya"], isAnalyzed: true }),
  p_pp_james: makeFile("p_pp_james", "Passport_James_Patel.pdf", { containerIds: ["p_passport_james"], isAnalyzed: true }),
  p_id_priya: makeFile("p_id_priya", "Aadhaar_Card_Priya.pdf", { containerIds: ["p_identity"], isAnalyzed: true }),
  p_birth_priya: makeFile("p_birth_priya", "Birth_Certificate_Priya.pdf", { containerIds: ["p_birth"], isAnalyzed: true }),
  p_birth_anika: makeFile("p_birth_anika", "Birth_Certificate_Anika.pdf", { containerIds: ["p_birth"], isNew: true }),
  p_birth_rohan: makeFile("p_birth_rohan", "Birth_Certificate_Rohan.pdf", { containerIds: ["p_unclassified"], isNew: true }),
  p_photo1: makeFile("p_photo1", "Wedding_Photos.pdf", { containerIds: ["p_relationship"], pages: 8 }),
  p_photo2: makeFile("p_photo2", "Family_Holiday_Photos.pdf", { containerIds: ["p_relationship"], pages: 6 }),
  p_comms1: makeFile("p_comms1", "WhatsApp_Chat_Export.pdf", { containerIds: ["p_relationship"], pages: 12 }),
  p_comms2: makeFile("p_comms2", "Video_Call_Logs.pdf", { containerIds: ["p_relationship"], pages: 3 }),

  // ── Financial & Employment ──
  p_bank1: makeFile("p_bank1", "Barclays_Joint_Jan-Mar.pdf", { containerIds: ["p_bank"], pages: 6, isAnalyzed: true }),
  p_bank2: makeFile("p_bank2", "Barclays_Joint_Apr-Jun.pdf", { containerIds: ["p_bank"], pages: 5, isAnalyzed: true }),
  p_bank3: makeFile("p_bank3", "Barclays_Savings.pdf", { containerIds: ["p_bank"], pages: 3, isAnalyzed: true }),
  p_tax1: makeFile("p_tax1", "James_SA302_2023.pdf", { containerIds: ["p_tax"], pages: 2, isAnalyzed: true }),
  p_tax2: makeFile("p_tax2", "James_Tax_Overview_2023.pdf", { containerIds: ["p_tax"], pages: 1, isAnalyzed: true }),
  p_emp1: makeFile("p_emp1", "James_Employment_Letter.pdf", { containerIds: ["p_employment"], isAnalyzed: true }),
  p_emp2: makeFile("p_emp2", "James_Employment_Contract.pdf", { containerIds: ["p_employment"], pages: 8, isAnalyzed: true }),
  p_payslip1: makeFile("p_payslip1", "James_Payslip_Jan.pdf", { containerIds: ["p_payslips"], isAnalyzed: true }),
  p_payslip2: makeFile("p_payslip2", "James_Payslip_Feb.pdf", { containerIds: ["p_payslips"], isAnalyzed: true }),
  p_payslip3: makeFile("p_payslip3", "James_Payslip_Mar.pdf", { containerIds: ["p_payslips"], isAnalyzed: true }),
  p_payslip4: makeFile("p_payslip4", "James_Payslip_Apr.pdf", { containerIds: ["p_payslips"], isAnalyzed: true }),
  p_payslip5: makeFile("p_payslip5", "James_Payslip_May.pdf", { containerIds: ["p_payslips"], isAnalyzed: true }),
  p_payslip6: makeFile("p_payslip6", "James_Payslip_Jun.pdf", { containerIds: ["p_payslips"], isAnalyzed: true }),
  p_sponsor1: makeFile("p_sponsor1", "James_Sponsorship_Declaration.pdf", { containerIds: ["p_sponsorship"], pages: 3 }),

  // ── Qualifications & Skills ──
  p_eng1: makeFile("p_eng1", "Priya_IELTS_Result.pdf", { containerIds: ["p_english"], isAnalyzed: true }),
  p_edu1: makeFile("p_edu1", "Priya_BA_Degree.pdf", { containerIds: ["p_education"], isAnalyzed: true }),

  // ── Supporting ──
  p_housing1: makeFile("p_housing1", "Council_Tax_Bill.pdf", { containerIds: ["p_housing"], pages: 2, isAnalyzed: true }),
  p_housing2: makeFile("p_housing2", "Mortgage_Statement.pdf", { containerIds: ["p_housing"], pages: 4, isAnalyzed: true }),
  p_medical1: makeFile("p_medical1", "TB_Test_Certificate.pdf", { containerIds: ["p_medical"], isAnalyzed: true }),
  p_police1: makeFile("p_police1", "India_Police_Clearance.pdf", { containerIds: ["p_police"], isAnalyzed: true }),
  p_travel1: makeFile("p_travel1", "Priya_Previous_Visa.pdf", { containerIds: ["p_travel"], isAnalyzed: true }),
  p_travel2: makeFile("p_travel2", "Flight_Booking_Confirmation.pdf", { containerIds: ["p_travel"] }),
  p_legal1: makeFile("p_legal1", "Solicitor_Cover_Letter.pdf", { containerIds: ["p_cover"], pages: 3 }),
  p_cn1: makeFile("p_cn1", "Case_Notes_Patel.pdf", { containerIds: ["p_casenotes"], pages: 4 }),
};

const patelIssues: EnhancedQualityIssue[] = [
  {
    id: "pi_1",
    type: "missing",
    severity: "error",
    title: "Marriage certificate not uploaded",
    description: "Official marriage certificate required to evidence the spousal relationship",
    linkedChecklistItemId: "pc_8",
    linkedFileIds: [],
    status: "open",
    history: [],
    notes: [],
    createdAt: "2024-02-01T10:00:00Z",
    updatedAt: "2024-02-01T10:00:00Z",
  },
];

const patelScenario: DemoScenario = {
  caseNotesSummary: {
    summary: "Family application: Priya Patel (Indian national) joining husband James Patel (British citizen) in the UK, with two young children. Need Partner/Spouse visa for Priya and Dependant visas for both children. Financial threshold met via James's employment income.",
    clientBackground: "Priya is currently in India with the children. James works as an accountant in London. Married since 2018.",
    keyDates: ["Target application: Mar 2024", "James starting new job: Apr 2024 (higher salary)"],
    extractedAt: "2024-02-01T10:00:00Z",
  },
  allFiles: patelFiles,
  documentGroups: [
    makeGroup("p_unclassified", "Unclassified", "unclassified", ["p_birth_rohan"], "pending"),
    // ── Personal (5 groups) ──
    makeGroup("p_passport_priya", "Passport — Priya", "Passport", ["p_pp_priya"]),
    makeGroup("p_passport_james", "Passport — James", "Passport", ["p_pp_james"]),
    makeGroup("p_identity", "Identity Documents", "Identity Documents", ["p_id_priya"]),
    makeGroup("p_birth", "Birth & Name Records", "Birth & Name Records", ["p_birth_priya", "p_birth_anika"]),
    makeGroup("p_relationship", "Relationship Evidence", "Relationship Evidence", ["p_photo1", "p_photo2", "p_comms1", "p_comms2"], "pending"),
    // ── Financial & Employment (5 groups) ──
    makeGroup("p_bank", "Bank Statements", "Bank Statements", ["p_bank1", "p_bank2", "p_bank3"]),
    makeGroup("p_tax", "Tax Evidence", "Tax Evidence", ["p_tax1", "p_tax2"]),
    makeGroup("p_employment", "Employment Evidence", "Employment Evidence", ["p_emp1", "p_emp2"]),
    makeGroup("p_payslips", "Payslips", "Payslips", ["p_payslip1", "p_payslip2", "p_payslip3", "p_payslip4", "p_payslip5", "p_payslip6"]),
    makeGroup("p_sponsorship", "Sponsorship Documents", "Sponsorship Documents", ["p_sponsor1"], "pending"),
    // ── Qualifications & Skills (2 groups) ──
    makeGroup("p_english", "English Language", "English Language", ["p_eng1"]),
    makeGroup("p_education", "Education Credentials", "Education Credentials", ["p_edu1"]),
    // ── Supporting (6 groups) ──
    makeGroup("p_housing", "Housing Evidence", "Housing Evidence", ["p_housing1", "p_housing2"]),
    makeGroup("p_medical", "Medical Evidence", "Medical Evidence", ["p_medical1"]),
    makeGroup("p_police", "Police & Character", "Police & Character", ["p_police1"]),
    makeGroup("p_travel", "Travel History", "Travel History", ["p_travel1", "p_travel2"], "pending"),
    makeGroup("p_cover", "Cover Letter", "Cover Letter", ["p_legal1"], "pending"),
    makeGroup("p_casenotes", "Case Notes", "Case Notes", ["p_cn1"]),
  ],
  facts: [
    makeFact("full_name", "Full Name", "Priya Patel"),
    makeFact("date_of_birth", "Date of Birth", "1990-03-12"),
    makeFact("nationality", "Nationality", "Indian"),
    makeFact("passport_number", "Passport Number", "IND789012"),
    makeFact("partner_name", "Sponsor / Partner", "James Patel", "questionnaire"),
    makeFact("salary", "Sponsor Income", "£42,000", "document"),
    makeFact("relationship_status", "Relationship", "Married since 2018", "questionnaire"),
    makeFact("english_level", "English Level", "IELTS 6.0 (A2)", "document"),
  ],
  parties: [
    makeParty("applicant", "Priya Patel", priyaPassport),
    makeParty("sponsor", "James Patel", jamesPassport),
    makeParty("dependant", "Anika Patel", undefined, { relationship: "daughter (age 3)" }),
    makeParty("dependant", "Rohan Patel", undefined, { relationship: "son (age 1)" }),
  ],
  applications: [
    makeApplication("app_patel_main", "partner-spouse", "checklist", {
      label: "Priya (Main)",
      lastAnalysisAt: "2024-02-02T10:00:00Z",
      analyzedFileIds: Object.keys(patelFiles),
      analyzedFiles: Object.values(patelFiles).map((f) => ({ id: f.id, name: f.name, groupTitle: "—", pages: f.pages || 1, analyzedAt: "2024-01-16T10:00:00Z" })),
      questionnaireAnswers: {
        relationship_type: "spouse",
        sponsor_status: "british_citizen",
        income_source: "employment",
        accommodation: "owned",
      },
      enhancedChecklistItems: patelMainChecklist,
      enhancedQualityIssues: patelIssues,
    }),
    makeApplication("app_patel_child1", "partner-spouse", "checklist", {
      label: "Anika (Dependant)",
      applicantPartyId: "party_anika_patel",
      lastAnalysisAt: "2024-02-02T10:00:00Z",
      questionnaireAnswers: { child_name: "Anika Patel", child_dob: "2020-06-15" },
      enhancedChecklistItems: patelChild1Checklist,
      status: "draft",
    }),
    makeApplication("app_patel_child2", "partner-spouse", "questionnaire" as ApplicationPhase, {
      label: "Rohan (Dependant)",
      applicantPartyId: "party_rohan_patel",
      status: "draft",
      questionnaireAnswers: {},
      enhancedChecklistItems: patelChild2Checklist,
    }),
  ],
  activeApplicationId: "app_patel_main",
  selectedVisaType: "partner-spouse",
  applicationPhase: "checklist",
  questionnaireAnswers: {
    relationship_type: "spouse",
    sponsor_status: "british_citizen",
    income_source: "employment",
    accommodation: "owned",
  },
  enhancedChecklistItems: patelMainChecklist,
  enhancedQualityIssues: patelIssues,
  lastAnalysisAt: "2024-02-02T10:00:00Z",
  clientProfile: {
    passport: priyaPassport,
    contactInfo: { email: "priya.patel@email.com", phone: "+91 98765 43210" },
    completeness: 100,
  },
};

// ─────────────────────────────────────────────────────────
// SCENARIO 5: Müller — Skilled Worker, Assessment Phase
// Analysis done, needs questionnaire, has a sponsor party
// ─────────────────────────────────────────────────────────

const mullerPassport: PassportInfo = {
  givenNames: "Erik",
  surname: "Müller",
  nationality: "German",
  countryOfBirth: "Germany",
  dateOfBirth: "1995-11-08",
  sex: "M",
  dateOfIssue: "2021-09-01",
  dateOfExpiry: "2031-09-01",
  passportNumber: "DEU567890",
};

const mullerFiles: Record<string, DocumentFile> = {
  m_pp1: makeFile("m_pp1", "Passport_Muller.pdf", { containerIds: ["m_passport"], isAnalyzed: true }),
  m_bank1: makeFile("m_bank1", "Deutsche_Bank_Statement.pdf", { containerIds: ["m_bank"], pages: 5, isAnalyzed: true }),
  m_cos1: makeFile("m_cos1", "CoS_TechStartup.pdf", { containerIds: ["m_cos"], isAnalyzed: true }),
  m_offer1: makeFile("m_offer1", "Offer_Letter_TechStartup.pdf", { containerIds: ["m_employment"], isAnalyzed: true }),
  m_degree1: makeFile("m_degree1", "MSc_Certificate.pdf", { containerIds: ["m_education"], isAnalyzed: true }),
  m_cn1: makeFile("m_cn1", "Case_Notes_Muller.pdf", { containerIds: ["m_casenotes"], pages: 3 }),
};

const mullerScenario: DemoScenario = {
  caseNotesSummary: {
    summary: "German software engineer with MSc, relocating to London for a startup. CoS already issued. Straightforward Skilled Worker application. Client also considering bringing partner later (potential second application).",
    clientBackground: "German national, 28, currently in Berlin. Partner is a German citizen, not yet applying.",
    keyDates: ["Start date at TechStartup: Apr 2024", "CoS valid until: Jun 2024"],
    extractedAt: "2024-02-10T10:00:00Z",
  },
  allFiles: mullerFiles,
  documentGroups: [
    makeGroup("m_unclassified", "Unclassified", "unclassified", []),
    makeGroup("m_casenotes", "Case Notes", "case-notes", ["m_cn1"]),
    makeGroup("m_passport", "Passport", "passport", ["m_pp1"]),
    makeGroup("m_bank", "Bank Statements", "bank-statement", ["m_bank1"]),
    makeGroup("m_cos", "Certificate of Sponsorship", "sponsorship", ["m_cos1"]),
    makeGroup("m_employment", "Employment Offer", "employment", ["m_offer1"]),
    makeGroup("m_education", "Education", "education", ["m_degree1"]),
  ],
  facts: [
    makeFact("full_name", "Full Name", "Erik Müller"),
    makeFact("date_of_birth", "Date of Birth", "1995-11-08"),
    makeFact("nationality", "Nationality", "German"),
    makeFact("passport_number", "Passport Number", "DEU567890"),
    makeFact("employer", "Employer", "TechStartup Ltd", "document"),
    makeFact("salary", "Annual Salary", "£65,000", "document"),
  ],
  parties: [
    makeParty("applicant", "Erik Müller", mullerPassport),
    makeParty("dependant", "Lena Müller", undefined, { relationship: "partner (unmarried)" }),
  ],
  applications: [
    makeApplication("app_muller_sw", "skilled-worker", "questionnaire", {
      label: "Main Applicant",
      lastAnalysisAt: "2024-02-11T10:00:00Z",
      analyzedFileIds: Object.keys(mullerFiles),
      analyzedFiles: Object.values(mullerFiles).map((f) => ({ id: f.id, name: f.name, groupTitle: "—", pages: f.pages || 1, analyzedAt: "2024-01-16T10:00:00Z" })),
      questionnaireAnswers: {},
    }),
  ],
  activeApplicationId: "app_muller_sw",
  selectedVisaType: "skilled-worker",
  applicationPhase: "questionnaire",
  questionnaireAnswers: {},
  enhancedChecklistItems: [],
  enhancedQualityIssues: [],
  lastAnalysisAt: "2024-02-11T10:00:00Z",
  clientProfile: {
    passport: mullerPassport,
    contactInfo: { email: "erik.muller@email.com", phone: "+49 170 1234567" },
    completeness: 100,
  },
};

// ─── Export all scenarios ────────────────────────────────

export const DEMO_SCENARIOS: Record<string, DemoScenario> = {
  "case-001": hassanScenario,
  "case-002": garciaScenario,
  "case-003": tanakaScenario,
  "case-004": patelScenario,
  "case-005": mullerScenario,
};
