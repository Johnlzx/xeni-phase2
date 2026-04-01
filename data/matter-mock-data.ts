import type { Matter } from "@/types/matter";

export const MOCK_MATTERS: Matter[] = [
  // ── Zhang Wei Family — Full domain model example ──
  {
    id: "mtr-001",
    reference: "MTR-2026-0135",
    caseType: "Skilled Worker",
    immigrationRoute: "Skilled Worker",
    applicantName: "Zhang Wei",
    applicantEmail: "zhang.wei@techcorp.co.uk",
    sponsorName: "TechCorp Ltd",
    status: "in-progress",
    assignedLawyerId: "user-001",
    assignedCaseworkerId: "user-003",
    notes: "Family of 3. CoS confirmed. Main applicant docs received. Awaiting Li Na's TB test certificate and Zhang Xiaohua's birth certificate.",
    parties: [
      { role: "primary_applicant", personName: "Zhang Wei", personEmail: "zhang.wei@techcorp.co.uk" },
      { role: "sponsor", orgName: "TechCorp Ltd" },
      { role: "sponsor_contact", personName: "Sarah Jones", personEmail: "sarah.jones@techcorp.co.uk" },
      { role: "billing_contact", orgName: "TechCorp Ltd" },
      { role: "legal_representative", personName: "James Smith", personEmail: "james.smith@xeni.legal" },
      { role: "caseworker", personName: "Amy Chen", personEmail: "amy.chen@xeni.legal" },
      { role: "referring_agent", orgName: "GlobalHire Agency" },
    ],
    applications: [
      {
        id: "app-0135-01",
        reference: "APP-0135-01",
        applicationType: "initial",
        visaRoute: "Skilled Worker",
        status: "in-progress",
        applicantName: "Zhang Wei",
        leadApplicationId: null,
        parties: [
          { role: "applicant", personName: "Zhang Wei", personEmail: "zhang.wei@techcorp.co.uk" },
          { role: "sponsor", orgName: "TechCorp Ltd" },
          { role: "dependant", personName: "Li Na", relationship: "spouse" },
          { role: "dependant", personName: "Zhang Xiaohua", relationship: "child_under_18" },
        ],
        createdAt: "2026-03-20T10:00:00Z",
        updatedAt: "2026-03-28T14:30:00Z",
      },
      {
        id: "app-0135-02",
        reference: "APP-0135-02",
        applicationType: "initial",
        visaRoute: "Skilled Worker — Dependant",
        status: "pending-docs",
        applicantName: "Li Na",
        leadApplicationId: "app-0135-01",
        parties: [
          { role: "applicant", personName: "Li Na" },
          { role: "sponsor", orgName: "TechCorp Ltd" },
        ],
        createdAt: "2026-03-20T10:05:00Z",
        updatedAt: "2026-03-25T11:00:00Z",
      },
      {
        id: "app-0135-03",
        reference: "APP-0135-03",
        applicationType: "initial",
        visaRoute: "Skilled Worker — Dependant",
        status: "draft",
        applicantName: "Zhang Xiaohua",
        leadApplicationId: "app-0135-01",
        parties: [
          { role: "applicant", personName: "Zhang Xiaohua" },
          { role: "sponsor", orgName: "TechCorp Ltd" },
        ],
        createdAt: "2026-03-20T10:10:00Z",
        updatedAt: "2026-03-20T10:10:00Z",
      },
    ],
    createdAt: "2026-03-20T10:00:00Z",
    updatedAt: "2026-03-28T14:30:00Z",
  },

  // ── Yuki Tanaka — Partner Visa ──
  {
    id: "mtr-002",
    reference: "MTR-2026-0136",
    caseType: "Partner/Spouse Visa",
    immigrationRoute: "Partner/Spouse",
    applicantName: "Yuki Tanaka",
    applicantEmail: "yuki.tanaka@gmail.com",
    status: "pending-docs",
    assignedLawyerId: "user-002",
    assignedCaseworkerId: null,
    notes: "Waiting for English language test certificate and financial evidence.",
    parties: [
      { role: "primary_applicant", personName: "Yuki Tanaka", personEmail: "yuki.tanaka@gmail.com" },
      { role: "legal_representative", personName: "Sarah Johnson", personEmail: "sarah.johnson@xeni.legal" },
    ],
    applications: [
      {
        id: "app-0136-01",
        reference: "APP-0136-01",
        applicationType: "initial",
        visaRoute: "Partner/Spouse",
        status: "pending-docs",
        applicantName: "Yuki Tanaka",
        leadApplicationId: null,
        parties: [
          { role: "applicant", personName: "Yuki Tanaka", personEmail: "yuki.tanaka@gmail.com" },
          { role: "financial_sponsor", personName: "David Tanaka", personEmail: "david.t@gmail.com" },
        ],
        createdAt: "2026-03-18T09:00:00Z",
        updatedAt: "2026-03-25T11:00:00Z",
      },
    ],
    createdAt: "2026-03-18T09:00:00Z",
    updatedAt: "2026-03-25T11:00:00Z",
  },

  // ── Pierre Dubois — Naturalisation ──
  {
    id: "mtr-003",
    reference: "MTR-2026-0137",
    caseType: "Naturalisation",
    immigrationRoute: "Naturalisation",
    applicantName: "Pierre Dubois",
    applicantEmail: "p.dubois@outlook.com",
    status: "ready",
    assignedLawyerId: "user-001",
    assignedCaseworkerId: "user-004",
    notes: "All checks passed. Application form completed. Ready for submission.",
    parties: [
      { role: "primary_applicant", personName: "Pierre Dubois", personEmail: "p.dubois@outlook.com" },
      { role: "legal_representative", personName: "James Smith", personEmail: "james.smith@xeni.legal" },
      { role: "caseworker", personName: "Emily Davis", personEmail: "emily.davis@xeni.legal" },
    ],
    applications: [
      {
        id: "app-0137-01",
        reference: "APP-0137-01",
        applicationType: "initial",
        visaRoute: "Naturalisation",
        status: "ready",
        applicantName: "Pierre Dubois",
        leadApplicationId: null,
        parties: [
          { role: "applicant", personName: "Pierre Dubois", personEmail: "p.dubois@outlook.com" },
          { role: "referee", personName: "Dr. Marie Laurent" },
          { role: "referee", personName: "Prof. Jean-Luc Bernard" },
        ],
        createdAt: "2026-03-10T14:00:00Z",
        updatedAt: "2026-03-29T16:00:00Z",
      },
    ],
    createdAt: "2026-03-10T14:00:00Z",
    updatedAt: "2026-03-29T16:00:00Z",
  },

  // ── Fatima Al-Hassan — Healthcare SW ──
  {
    id: "mtr-004",
    reference: "MTR-2026-0138",
    caseType: "Skilled Worker - Healthcare",
    immigrationRoute: "Skilled Worker (Health & Care)",
    applicantName: "Fatima Al-Hassan",
    applicantEmail: "f.alhassan@nhs.net",
    sponsorName: "Royal London Hospital NHS Trust",
    status: "open",
    assignedLawyerId: "user-002",
    assignedCaseworkerId: null,
    notes: "",
    parties: [
      { role: "primary_applicant", personName: "Fatima Al-Hassan", personEmail: "f.alhassan@nhs.net" },
      { role: "sponsor", orgName: "Royal London Hospital NHS Trust" },
      { role: "legal_representative", personName: "Sarah Johnson", personEmail: "sarah.johnson@xeni.legal" },
    ],
    applications: [
      {
        id: "app-0138-01",
        reference: "APP-0138-01",
        applicationType: "initial",
        visaRoute: "Skilled Worker (Health & Care)",
        status: "draft",
        applicantName: "Fatima Al-Hassan",
        leadApplicationId: null,
        parties: [
          { role: "applicant", personName: "Fatima Al-Hassan", personEmail: "f.alhassan@nhs.net" },
          { role: "sponsor", orgName: "Royal London Hospital NHS Trust" },
        ],
        createdAt: "2026-03-28T08:30:00Z",
        updatedAt: "2026-03-28T08:30:00Z",
      },
    ],
    createdAt: "2026-03-28T08:30:00Z",
    updatedAt: "2026-03-28T08:30:00Z",
  },

  // ── Carlos Mendes — Visitor ──
  {
    id: "mtr-005",
    reference: "MTR-2026-0139",
    caseType: "Visitor Visa",
    immigrationRoute: "Visitor",
    applicantName: "Carlos Mendes",
    applicantEmail: "carlos@mendes.co",
    status: "submitted",
    assignedLawyerId: "user-001",
    assignedCaseworkerId: "user-003",
    notes: "Application submitted online 26 March. Bio appointment booked for 2 April.",
    parties: [
      { role: "primary_applicant", personName: "Carlos Mendes", personEmail: "carlos@mendes.co" },
      { role: "legal_representative", personName: "James Smith", personEmail: "james.smith@xeni.legal" },
      { role: "caseworker", personName: "Michael Chen", personEmail: "michael.chen@xeni.legal" },
    ],
    applications: [
      {
        id: "app-0139-01",
        reference: "APP-0139-01",
        applicationType: "initial",
        visaRoute: "Visitor",
        status: "submitted",
        applicantName: "Carlos Mendes",
        leadApplicationId: null,
        parties: [
          { role: "applicant", personName: "Carlos Mendes", personEmail: "carlos@mendes.co" },
          { role: "host", personName: "Ana Silva", personEmail: "ana@london.co" },
        ],
        createdAt: "2026-03-15T11:00:00Z",
        updatedAt: "2026-03-26T09:00:00Z",
      },
    ],
    createdAt: "2026-03-15T11:00:00Z",
    updatedAt: "2026-03-26T09:00:00Z",
  },

  // ── Anya Kowalski — from intake conversion ──
  {
    id: "mtr-006",
    reference: "MTR-2026-0140",
    caseType: "Skilled Worker - New Application",
    immigrationRoute: "Skilled Worker",
    applicantName: "Anya Kowalski",
    applicantEmail: "a.kowalski@techstartup.io",
    sponsorName: "NovaTech Solutions Ltd",
    status: "open",
    assignedLawyerId: null,
    assignedCaseworkerId: null,
    notes: "Converted from intake. Needs lawyer assignment.",
    parties: [
      { role: "primary_applicant", personName: "Anya Kowalski", personEmail: "a.kowalski@techstartup.io" },
      { role: "sponsor", orgName: "NovaTech Solutions Ltd" },
    ],
    applications: [
      {
        id: "app-0140-01",
        reference: "APP-0140-01",
        applicationType: "initial",
        visaRoute: "Skilled Worker",
        status: "draft",
        applicantName: "Anya Kowalski",
        leadApplicationId: null,
        parties: [
          { role: "applicant", personName: "Anya Kowalski", personEmail: "a.kowalski@techstartup.io" },
          { role: "sponsor", orgName: "NovaTech Solutions Ltd" },
        ],
        createdAt: "2026-03-30T15:00:00Z",
        updatedAt: "2026-03-30T15:00:00Z",
      },
    ],
    createdAt: "2026-03-30T15:00:00Z",
    updatedAt: "2026-03-30T15:00:00Z",
  },
];

export function getMatterById(matterId: string): Matter | undefined {
  return MOCK_MATTERS.find((m) => m.id === matterId);
}

export function getAllMatters(): Matter[] {
  return MOCK_MATTERS;
}
