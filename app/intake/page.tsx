"use client";

import { useMemo, useState } from "react";
import {
  Inbox,
  Clock,
  AlertTriangle,
  ArrowUpDown,
  Mail,
  MessageCircle,
  Globe,
  Phone,
  Users,
  CheckCircle2,
  XCircle,
  HelpCircle,
  FileText,
  Download,
  Bot,
  ChevronDown,
  ChevronUp,
} from "lucide-react";
import { useIntakeStore } from "@/store/intake-store";
import { useMatterStore, generateMatterReference } from "@/store/matter-store";
import { Badge } from "@/components/ui/custom-badge";
import { INTAKE_STATUSES } from "@/data/constants";
import { formatDate } from "@/lib/utils";
import { MatterConversionModal } from "@/components/intake/MatterConversionModal";
import type {
  IntakeFilterTab,
  IntakeItem,
  FactConfidence,
  ConversationMessage,
} from "@/types/intake";
import type { Matter } from "@/types/matter";

const FILTER_TABS: { value: IntakeFilterTab; label: string }[] = [
  { value: "all", label: "All" },
  { value: "pending", label: "Pending" },
  { value: "clarifying", label: "Clarifying" },
  { value: "overdue", label: "Overdue" },
];

const CHANNEL_ICONS: Record<string, React.ElementType> = {
  email: Mail,
  whatsapp: MessageCircle,
  "web-form": Globe,
  phone: Phone,
  referral: Users,
};

const CHANNEL_LABELS: Record<string, string> = {
  email: "Email",
  whatsapp: "WhatsApp",
  "web-form": "Web Form",
  phone: "Phone",
  referral: "Referral",
};

const CONFIDENCE_ICONS: Record<
  FactConfidence,
  { icon: React.ElementType; color: string }
> = {
  high: { icon: CheckCircle2, color: "text-emerald-500" },
  medium: { icon: AlertTriangle, color: "text-amber-500" },
  low: { icon: XCircle, color: "text-red-400" },
  missing: { icon: HelpCircle, color: "text-stone-400" },
};

export default function IntakePage() {
  const filterTab = useIntakeStore((s) => s.filterTab);
  const sortOrder = useIntakeStore((s) => s.sortOrder);
  const activeIntakeId = useIntakeStore((s) => s.activeIntakeId);
  const setFilterTab = useIntakeStore((s) => s.setFilterTab);
  const setSortOrder = useIntakeStore((s) => s.setSortOrder);
  const setActiveIntakeId = useIntakeStore((s) => s.setActiveIntakeId);
  const getFilteredIntakes = useIntakeStore((s) => s.getFilteredIntakes);
  const getStats = useIntakeStore((s) => s.getStats);

  const filteredIntakes = useMemo(
    () => getFilteredIntakes(),
    [getFilteredIntakes],
  );
  const stats = useMemo(() => getStats(), [getStats]);

  const activeItem = useIntakeStore((s) =>
    s.intakes.find((i) => i.id === s.activeIntakeId),
  );

  return (
    <div className="h-full flex flex-col bg-[#F8FAFC]">
      {/* Header bar */}
      <div className="shrink-0 bg-white border-b border-stone-200 px-6 py-3 flex items-center justify-between">
        <div className="flex items-center gap-4">
          <h1 className="text-base font-semibold text-gray-900">
            Intake Queue
          </h1>
          <div className="flex items-center gap-3 text-xs text-stone-500">
            <span className="flex items-center gap-1">
              <span className="size-2 rounded-full bg-amber-400" />
              {stats.pending} pending
            </span>
            <span className="flex items-center gap-1">
              <span className="size-2 rounded-full bg-blue-400" />
              {stats.clarifying} clarifying
            </span>
            <span className="flex items-center gap-1">
              <span className="size-2 rounded-full bg-red-400" />
              {stats.overdue} overdue
            </span>
          </div>
        </div>
        <div className="flex items-center gap-2">
          {/* Filter pills */}
          <div className="flex items-center gap-1 bg-stone-100 rounded-lg p-0.5">
            {FILTER_TABS.map((tab) => (
              <button
                key={tab.value}
                onClick={() => setFilterTab(tab.value)}
                className={`px-2.5 py-1 text-xs font-medium rounded-md transition-colors ${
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
            className="flex items-center gap-1 text-xs text-stone-400 hover:text-stone-600 transition-colors px-2 py-1"
          >
            <ArrowUpDown className="size-3" />
            {sortOrder === "newest" ? "Newest" : "Oldest"}
          </button>
        </div>
      </div>

      {/* Two-panel layout */}
      <div className="flex-1 flex min-h-0">
        {/* Left: Enquiry list */}
        <div className="w-[380px] shrink-0 border-r border-stone-200 bg-white overflow-y-auto">
          {filteredIntakes.length === 0 ? (
            <div className="flex flex-col items-center justify-center h-full text-center p-6">
              <Inbox className="size-8 text-stone-300 mb-2" />
              <p className="text-sm text-stone-500">No enquiries</p>
            </div>
          ) : (
            filteredIntakes.map((item) => (
              <EnquiryListItem
                key={item.id}
                item={item}
                isActive={activeIntakeId === item.id}
                onClick={() => setActiveIntakeId(item.id)}
              />
            ))
          )}
        </div>

        {/* Right: Detail panel */}
        <div className="flex-1 min-w-0 overflow-y-auto">
          {activeItem ? (
            <DetailPanel item={activeItem} />
          ) : (
            <div className="flex flex-col items-center justify-center h-full text-center p-6">
              <Inbox className="size-10 text-stone-200 mb-3" />
              <p className="text-sm text-stone-400">
                Select an enquiry to view details
              </p>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

/* ─── Left panel: list item ─── */

function EnquiryListItem({
  item,
  isActive,
  onClick,
}: {
  item: IntakeItem;
  isActive: boolean;
  onClick: () => void;
}) {
  const statusConfig = INTAKE_STATUSES[item.status];
  const ChannelIcon = CHANNEL_ICONS[item.enquiry.channel] || Mail;

  return (
    <button
      onClick={onClick}
      className={`w-full text-left px-4 py-3.5 border-b border-stone-100 transition-colors ${
        isActive
          ? "bg-stone-50 border-l-2 border-l-[#0E4268]"
          : "hover:bg-stone-50/50 border-l-2 border-l-transparent"
      }`}
    >
      <div className="flex items-center gap-2 mb-1">
        <Badge
          variant={statusConfig.variant as "warning" | "info" | "error"}
          className="text-[10px] px-1.5 py-0"
        >
          {statusConfig.label}
        </Badge>
        <span className="text-sm font-medium text-stone-800 truncate">
          {item.draftMatter.primaryApplicantName}
        </span>
      </div>
      <p className="text-xs text-stone-500 truncate mb-1.5">
        {item.draftMatter.caseType}
      </p>
      <div className="flex items-center gap-2 text-[11px] text-stone-400">
        <ChannelIcon className="size-3" />
        <span>{formatDate(item.enquiry.receivedAt, "relative")}</span>
        <span className="ml-auto font-mono text-[10px]">
          {item.draftMatter.draftReference}
        </span>
      </div>
    </button>
  );
}

/* ─── Right panel: detail ─── */

function DetailPanel({ item }: { item: IntakeItem }) {
  const updateNotes = useIntakeStore((s) => s.updateNotes);
  const convertToMatter = useIntakeStore((s) => s.convertToMatter);
  const requestClarification = useIntakeStore((s) => s.requestClarification);
  const rejectEnquiry = useIntakeStore((s) => s.rejectEnquiry);
  const setActiveIntakeId = useIntakeStore((s) => s.setActiveIntakeId);
  const addMatter = useMatterStore((s) => s.addMatter);

  const [notes, setNotes] = useState(item.notes);
  const [showConvertModal, setShowConvertModal] = useState(false);
  const [factsExpanded, setFactsExpanded] = useState(false);

  const statusConfig = INTAKE_STATUSES[item.status];
  const ChannelIcon = CHANNEL_ICONS[item.enquiry.channel] || Mail;
  const hasConversation = item.conversation && item.conversation.length > 0;

  const handleConvert = () => {
    const now = new Date().toISOString();
    const matterId = `mtr-${Date.now()}`;
    const appId = `app-${Date.now()}-01`;
    const newMatter: Matter = {
      id: matterId,
      reference: item.draftMatter.draftReference,
      caseType: item.draftMatter.caseType,
      immigrationRoute: item.draftMatter.immigrationRoute,
      applicantName: item.draftMatter.primaryApplicantName,
      applicantEmail: item.enquiry.senderEmail,
      sponsorName: item.draftMatter.sponsorName,
      status: "open",
      assignedLawyerId: item.assignedLawyerId,
      assignedCaseworkerId: null,
      notes: notes || item.notes,
      parties: [
        { role: "primary_applicant", personName: item.draftMatter.primaryApplicantName, personEmail: item.enquiry.senderEmail },
        ...(item.draftMatter.sponsorName
          ? [{ role: "sponsor" as const, orgName: item.draftMatter.sponsorName }]
          : []),
      ],
      applications: [
        {
          id: appId,
          reference: `APP-${item.draftMatter.draftReference.split("-").slice(1).join("-")}-01`,
          applicationType: "initial" as const,
          visaRoute: item.draftMatter.immigrationRoute,
          status: "draft" as const,
          applicantName: item.draftMatter.primaryApplicantName,
          leadApplicationId: null,
          parties: [
            { role: "applicant" as const, personName: item.draftMatter.primaryApplicantName, personEmail: item.enquiry.senderEmail },
            ...(item.draftMatter.sponsorName
              ? [{ role: "sponsor" as const, orgName: item.draftMatter.sponsorName }]
              : []),
          ],
          createdAt: now,
          updatedAt: now,
        },
      ],
      createdAt: now,
      updatedAt: now,
    };
    addMatter(newMatter);
    convertToMatter(item.id);
    setShowConvertModal(false);
  };

  const handleClarify = () => {
    updateNotes(item.id, notes);
    requestClarification(item.id);
  };

  const handleReject = () => {
    if (confirm("Are you sure you want to reject this enquiry?")) {
      rejectEnquiry(item.id);
    }
  };

  return (
    <div className="h-full flex flex-col" key={item.id}>
      {/* Detail header */}
      <div className="shrink-0 bg-white border-b border-stone-200 px-6 py-3 flex items-center gap-3">
        <Badge
          variant={statusConfig.variant as "warning" | "info" | "error"}
        >
          {statusConfig.label}
        </Badge>
        <h2 className="text-sm font-semibold text-stone-900">
          {item.draftMatter.primaryApplicantName}
        </h2>
        <span className="text-xs text-stone-400">
          {item.draftMatter.caseType}
        </span>
        <span className="ml-auto text-xs font-mono text-stone-400">
          {item.draftMatter.draftReference}
        </span>
      </div>

      {/* Detail body */}
      <div className="flex-1 overflow-y-auto">
        <div className="px-6 py-5 space-y-5 max-w-3xl">
          {/* Agent Screening */}
          <section className="bg-white rounded-xl border border-stone-200 overflow-hidden">
            <div className="px-4 py-3 border-b border-stone-100 flex items-center gap-2">
              <Bot className="size-4 text-stone-400" />
              <h3 className="text-xs font-semibold text-stone-600 uppercase tracking-wide">
                Agent Screening
              </h3>
              <span className="ml-auto text-xs text-stone-400 tabular-nums">
                Confidence: {Math.round(item.screening.overallConfidence * 100)}%
              </span>
              <Badge
                variant={
                  item.screening.recommendation === "escalate"
                    ? "success"
                    : item.screening.recommendation === "clarify"
                      ? "info"
                      : "error"
                }
                className="text-[10px]"
              >
                {item.screening.recommendation === "escalate"
                  ? "Convert"
                  : item.screening.recommendation === "clarify"
                    ? "Clarify"
                    : "Reject"}
              </Badge>
            </div>
            <div className="px-4 py-3 grid grid-cols-2 gap-2">
              {item.screening.criteria.map((c) => (
                <div key={c.id} className="flex items-start gap-2">
                  {c.passed ? (
                    <CheckCircle2 className="size-3.5 text-emerald-500 mt-0.5 shrink-0" />
                  ) : (
                    <XCircle className="size-3.5 text-red-400 mt-0.5 shrink-0" />
                  )}
                  <div className="min-w-0">
                    <span className="text-xs font-medium text-stone-700">
                      {c.label}
                    </span>
                    <p className="text-[11px] text-stone-400 truncate">
                      {c.detail}
                    </p>
                  </div>
                </div>
              ))}
            </div>
          </section>

          {/* Enquiry Content — conversation thread or email */}
          <section className="bg-white rounded-xl border border-stone-200 overflow-hidden">
            <div className="px-4 py-3 border-b border-stone-100 flex items-center gap-2">
              <ChannelIcon className="size-4 text-stone-400" />
              <h3 className="text-xs font-semibold text-stone-600 uppercase tracking-wide">
                {hasConversation
                  ? `${CHANNEL_LABELS[item.enquiry.channel] || "Chat"} Conversation`
                  : "Original Enquiry"}
              </h3>
              <span className="ml-auto text-[11px] text-stone-400">
                {item.enquiry.senderName} ({item.enquiry.senderEmail})
              </span>
            </div>

            {hasConversation ? (
              /* Conversation thread */
              <div className="px-4 py-3 space-y-3 max-h-[400px] overflow-y-auto">
                {item.conversation!.map((msg) => (
                  <ChatBubble key={msg.id} message={msg} />
                ))}
              </div>
            ) : (
              /* Email / web-form / single message */
              <div className="px-4 py-3 space-y-3">
                <div className="text-xs text-stone-400 flex items-center gap-3">
                  <span>
                    {formatDate(item.enquiry.receivedAt, "long")}
                  </span>
                  {item.enquiry.subject && (
                    <>
                      <span className="text-stone-300">·</span>
                      <span className="font-medium text-stone-500">
                        {item.enquiry.subject}
                      </span>
                    </>
                  )}
                </div>
                <div className="bg-stone-50 rounded-lg border border-stone-100 p-3">
                  <p className="text-sm text-stone-700 whitespace-pre-wrap leading-relaxed">
                    {item.enquiry.messageBody}
                  </p>
                </div>
                {item.enquiry.attachments.length > 0 && (
                  <div className="flex flex-wrap gap-2">
                    {item.enquiry.attachments.map((att) => (
                      <button
                        key={att.id}
                        className="flex items-center gap-1.5 px-2.5 py-1.5 bg-stone-50 hover:bg-stone-100 rounded-lg border border-stone-200 text-xs text-stone-600 transition-colors"
                      >
                        <FileText className="size-3 text-stone-400" />
                        {att.fileName}
                        <span className="text-stone-400">({att.fileSize})</span>
                      </button>
                    ))}
                  </div>
                )}
              </div>
            )}
          </section>

          {/* Draft Matter Preview */}
          <section className="bg-white rounded-xl border border-stone-200 overflow-hidden">
            <div className="px-4 py-3 border-b border-stone-100">
              <h3 className="text-xs font-semibold text-stone-600 uppercase tracking-wide">
                Draft Matter
              </h3>
            </div>
            <div className="px-4 py-3 space-y-3">
              <div className="grid grid-cols-2 gap-x-6 gap-y-2 text-xs">
                <div>
                  <span className="text-stone-400">Reference</span>
                  <p className="font-mono text-stone-700">
                    {item.draftMatter.draftReference}
                  </p>
                </div>
                <div>
                  <span className="text-stone-400">Case Type</span>
                  <p className="text-stone-700">{item.draftMatter.caseType}</p>
                </div>
                <div>
                  <span className="text-stone-400">Route</span>
                  <p className="text-stone-700">
                    {item.draftMatter.immigrationRoute}
                  </p>
                </div>
                {item.draftMatter.sponsorName && (
                  <div>
                    <span className="text-stone-400">Sponsor</span>
                    <p className="text-stone-700">
                      {item.draftMatter.sponsorName}
                    </p>
                  </div>
                )}
              </div>

              {/* Expandable facts */}
              <button
                onClick={() => setFactsExpanded(!factsExpanded)}
                className="flex items-center gap-1.5 text-xs font-medium text-stone-500 hover:text-stone-700 transition-colors"
              >
                Facts ({item.draftMatter.extractedFacts.length})
                {factsExpanded ? (
                  <ChevronUp className="size-3" />
                ) : (
                  <ChevronDown className="size-3" />
                )}
              </button>
              {factsExpanded && (
                <div className="space-y-1">
                  {item.draftMatter.extractedFacts.map((fact) => {
                    const conf = CONFIDENCE_ICONS[fact.confidence];
                    const ConfIcon = conf.icon;
                    return (
                      <div
                        key={fact.id}
                        className={`flex items-center gap-2 px-2.5 py-1.5 rounded text-xs ${
                          fact.confidence === "missing"
                            ? "bg-amber-50/50"
                            : "bg-stone-50"
                        }`}
                      >
                        <ConfIcon
                          className={`size-3 shrink-0 ${conf.color}`}
                        />
                        <span className="text-stone-500 w-28 shrink-0">
                          {fact.label}
                        </span>
                        <span className="text-stone-700">
                          {fact.value || (
                            <span className="italic text-stone-400">
                              Not found
                            </span>
                          )}
                        </span>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          </section>

          {/* Actions */}
          <section className="bg-white rounded-xl border border-stone-200 overflow-hidden">
            <div className="px-4 py-3 border-b border-stone-100">
              <h3 className="text-xs font-semibold text-stone-600 uppercase tracking-wide">
                Actions
              </h3>
            </div>
            <div className="px-4 py-3 space-y-3">
              <div className="flex items-center gap-2">
                <button
                  onClick={() => setShowConvertModal(true)}
                  className="px-4 py-2 bg-[#0E4369] hover:bg-[#0B3654] text-white text-sm font-medium rounded-lg transition-colors"
                >
                  Convert to Matter
                </button>
                <button
                  onClick={handleClarify}
                  className="px-4 py-2 border border-stone-200 text-stone-700 text-sm font-medium rounded-lg hover:bg-stone-50 transition-colors"
                >
                  Request Clarification
                </button>
                <button
                  onClick={handleReject}
                  className="px-4 py-2 border border-red-200 text-red-600 text-sm font-medium rounded-lg hover:bg-red-50 transition-colors"
                >
                  Reject
                </button>
              </div>
              <div>
                <label className="block text-xs font-medium text-stone-500 mb-1">
                  Notes
                </label>
                <textarea
                  value={notes}
                  onChange={(e) => setNotes(e.target.value)}
                  onBlur={() => updateNotes(item.id, notes)}
                  placeholder="Add handover notes..."
                  rows={3}
                  className="w-full px-3 py-2 text-sm border border-stone-200 rounded-lg resize-none focus:outline-none focus:ring-2 focus:ring-[#0E4369]/20 focus:border-[#0E4369] placeholder-stone-400"
                />
              </div>
            </div>
          </section>
        </div>
      </div>

      {showConvertModal && (
        <MatterConversionModal
          item={item}
          onConvert={handleConvert}
          onClose={() => setShowConvertModal(false)}
        />
      )}
    </div>
  );
}

/* ─── Chat bubble for conversation threads ─── */

function ChatBubble({ message }: { message: ConversationMessage }) {
  const isAgent = message.sender === "agent";

  return (
    <div className={`flex ${isAgent ? "justify-start" : "justify-end"}`}>
      <div
        className={`max-w-[80%] rounded-xl px-3.5 py-2.5 ${
          isAgent
            ? "bg-stone-100 text-stone-700 rounded-tl-sm"
            : "bg-[#0E4268] text-white rounded-tr-sm"
        }`}
      >
        <div
          className={`text-[10px] font-medium mb-1 ${
            isAgent ? "text-stone-500" : "text-white/70"
          }`}
        >
          {message.senderName}
        </div>
        <p className="text-sm leading-relaxed">{message.content}</p>
        {message.attachments && message.attachments.length > 0 && (
          <div className="mt-2 space-y-1">
            {message.attachments.map((att) => (
              <div
                key={att.id}
                className={`flex items-center gap-1.5 text-xs px-2 py-1 rounded ${
                  isAgent ? "bg-stone-200/60" : "bg-white/15"
                }`}
              >
                <FileText className="size-3" />
                {att.fileName}
              </div>
            ))}
          </div>
        )}
        <div
          className={`text-[10px] mt-1 ${
            isAgent ? "text-stone-400" : "text-white/50"
          }`}
        >
          {new Date(message.timestamp).toLocaleTimeString("en-GB", {
            hour: "2-digit",
            minute: "2-digit",
          })}
        </div>
      </div>
    </div>
  );
}
