export type IntakeStatus = "pending" | "clarifying" | "overdue";

export type IntakeChannel =
  | "email"
  | "whatsapp"
  | "web-form"
  | "phone"
  | "referral";

export interface ScreeningCriterion {
  id: string;
  label: string;
  passed: boolean;
  confidence: number; // 0–1
  detail: string;
}

export interface AgentScreeningSummary {
  criteria: ScreeningCriterion[];
  overallConfidence: number; // 0–1
  recommendation: "escalate" | "clarify" | "reject";
  reasoningSummary: string;
}

export interface EnquiryAttachment {
  id: string;
  fileName: string;
  fileType: string;
  fileSize: string;
}

export interface OriginalEnquiry {
  senderName: string;
  senderEmail: string;
  receivedAt: string;
  channel: IntakeChannel;
  subject: string;
  messageBody: string;
  attachments: EnquiryAttachment[];
}

export type FactConfidence = "high" | "medium" | "low" | "missing";

export interface ExtractedFact {
  id: string;
  label: string;
  value: string;
  confidence: FactConfidence;
  source: string;
}

export interface DraftMatterPreview {
  draftReference: string;
  caseType: string;
  immigrationRoute: string;
  primaryApplicantName: string;
  sponsorName?: string;
  extractedFacts: ExtractedFact[];
}

export interface ConversationMessage {
  id: string;
  sender: "client" | "agent";
  senderName: string;
  content: string;
  timestamp: string;
  attachments?: EnquiryAttachment[];
}

export interface IntakeItem {
  id: string;
  status: IntakeStatus;
  screening: AgentScreeningSummary;
  enquiry: OriginalEnquiry;
  draftMatter: DraftMatterPreview;
  conversation?: ConversationMessage[];
  assignedLawyerId: string | null;
  notes: string;
  createdAt: string;
  updatedAt: string;
}

export interface IntakeStats {
  pending: number;
  clarifying: number;
  overdue: number;
  total: number;
}

export type IntakeFilterTab = "all" | "pending" | "clarifying" | "overdue";
export type IntakeSortOrder = "newest" | "oldest";
