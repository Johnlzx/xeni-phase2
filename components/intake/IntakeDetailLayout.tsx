"use client";

import { useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  ArrowLeft,
  CheckCircle2,
  XCircle,
  AlertTriangle,
  HelpCircle,
  FileText,
  Download,
  Mail,
  MessageCircle,
  Globe,
  Phone,
  Users,
  ChevronDown,
  ChevronUp,
  Bot,
} from "lucide-react";
import { getIntakeById } from "@/data/intake-mock-data";
import { useIntakeStore } from "@/store/intake-store";
import { useMatterStore, generateMatterReference } from "@/store/matter-store";
import { Badge } from "@/components/ui/custom-badge";
import { INTAKE_STATUSES, ROUTES } from "@/data/constants";
import { formatDate } from "@/lib/utils";
import { MatterConversionModal } from "./MatterConversionModal";
import type { FactConfidence, IntakeItem } from "@/types/intake";
import type { Matter } from "@/types/matter";

const CHANNEL_LABELS: Record<string, { icon: React.ElementType; label: string }> = {
  email: { icon: Mail, label: "Email" },
  whatsapp: { icon: MessageCircle, label: "WhatsApp" },
  "web-form": { icon: Globe, label: "Web Form" },
  phone: { icon: Phone, label: "Phone" },
  referral: { icon: Users, label: "Referral" },
};

const CONFIDENCE_ICONS: Record<FactConfidence, { icon: React.ElementType; color: string }> = {
  high: { icon: CheckCircle2, color: "text-emerald-500" },
  medium: { icon: AlertTriangle, color: "text-amber-500" },
  low: { icon: XCircle, color: "text-red-400" },
  missing: { icon: HelpCircle, color: "text-stone-400" },
};

export function IntakeDetailLayout({ intakeId }: { intakeId: string }) {
  const router = useRouter();
  const item = getIntakeById(intakeId);
  const updateNotes = useIntakeStore((s) => s.updateNotes);
  const convertToMatter = useIntakeStore((s) => s.convertToMatter);
  const requestClarification = useIntakeStore((s) => s.requestClarification);
  const rejectEnquiry = useIntakeStore((s) => s.rejectEnquiry);
  const addMatter = useMatterStore((s) => s.addMatter);

  const storeItem = useIntakeStore((s) => s.intakes.find((i) => i.id === intakeId));
  const [notes, setNotes] = useState(storeItem?.notes ?? item?.notes ?? "");
  const [showConvertModal, setShowConvertModal] = useState(false);
  const [factsExpanded, setFactsExpanded] = useState(false);

  if (!item) return null;

  const statusConfig = INTAKE_STATUSES[item.status];
  const channel = CHANNEL_LABELS[item.enquiry.channel] || CHANNEL_LABELS.email;
  const ChannelIcon = channel.icon;

  const handleClarify = () => {
    updateNotes(intakeId, notes);
    requestClarification(intakeId);
    router.push(ROUTES.INTAKE);
  };

  const handleReject = () => {
    if (confirm("Are you sure you want to reject this enquiry?")) {
      rejectEnquiry(intakeId);
      router.push(ROUTES.INTAKE);
    }
  };

  const handleConvert = () => {
    const now = new Date().toISOString();
    const newMatter: Matter = {
      id: `mtr-${Date.now()}`,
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
          id: `app-${Date.now()}-01`,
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
    convertToMatter(intakeId);
    setShowConvertModal(false);
    router.push(ROUTES.MATTERS);
  };

  return (
    <div className="h-full bg-[#F8FAFC]">
      {/* Back link + header */}
      <div className="bg-white border-b border-stone-200 px-8 py-4">
        <Link
          href={ROUTES.INTAKE}
          className="inline-flex items-center gap-1.5 text-sm text-stone-500 hover:text-stone-700 transition-colors mb-3"
        >
          <ArrowLeft className="size-4" />
          Back to Queue
        </Link>
        <div className="flex items-center gap-3">
          <Badge variant={statusConfig.variant as "warning" | "info" | "error"}>
            {statusConfig.label}
          </Badge>
          <h1 className="text-lg font-semibold text-stone-900">
            {item.draftMatter.primaryApplicantName}
          </h1>
          <span className="text-stone-300">·</span>
          <span className="text-sm text-stone-500">
            {item.draftMatter.caseType}
          </span>
          <span className="ml-auto text-xs text-stone-400 font-mono">
            {item.draftMatter.draftReference}
          </span>
        </div>
      </div>

      {/* Two-column layout */}
      <div className="px-8 py-6 flex gap-6">
        {/* Left: Content sections */}
        <div className="flex-1 min-w-0 space-y-6">
          {/* Agent Screening Summary */}
          <section className="bg-white rounded-xl border border-stone-200 overflow-hidden">
            <div className="px-5 py-4 border-b border-stone-100 flex items-center gap-2">
              <Bot className="size-4 text-stone-500" />
              <h2 className="text-sm font-semibold text-stone-700">
                Agent Screening Summary
              </h2>
            </div>
            <div className="px-5 py-4 space-y-3">
              {item.screening.criteria.map((c) => (
                <div key={c.id} className="flex items-start gap-3">
                  {c.passed ? (
                    <CheckCircle2 className="size-4 text-emerald-500 mt-0.5 shrink-0" />
                  ) : (
                    <XCircle className="size-4 text-red-400 mt-0.5 shrink-0" />
                  )}
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center gap-2">
                      <span className="text-sm font-medium text-stone-700">
                        {c.label}
                      </span>
                      <span className="text-xs text-stone-400 tabular-nums">
                        {Math.round(c.confidence * 100)}%
                      </span>
                    </div>
                    <p className="text-xs text-stone-500 mt-0.5">{c.detail}</p>
                  </div>
                </div>
              ))}

              <div className="mt-4 pt-4 border-t border-stone-100 flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <span className="text-xs text-stone-500">Confidence:</span>
                  <span className="text-sm font-semibold text-stone-800 tabular-nums">
                    {Math.round(item.screening.overallConfidence * 100)}%
                  </span>
                </div>
                <Badge
                  variant={
                    item.screening.recommendation === "escalate"
                      ? "success"
                      : item.screening.recommendation === "clarify"
                        ? "info"
                        : "error"
                  }
                >
                  Recommend:{" "}
                  {item.screening.recommendation === "escalate"
                    ? "Convert"
                    : item.screening.recommendation === "clarify"
                      ? "Clarify"
                      : "Reject"}
                </Badge>
              </div>
            </div>
          </section>

          {/* Original Enquiry */}
          <section className="bg-white rounded-xl border border-stone-200 overflow-hidden">
            <div className="px-5 py-4 border-b border-stone-100">
              <h2 className="text-sm font-semibold text-stone-700">
                Original Enquiry
              </h2>
            </div>
            <div className="px-5 py-4 space-y-4">
              {/* Sender info */}
              <div className="flex items-center gap-4 text-sm">
                <div>
                  <span className="text-stone-500">From: </span>
                  <span className="font-medium text-stone-700">
                    {item.enquiry.senderName}
                  </span>
                  <span className="text-stone-400 ml-1">
                    ({item.enquiry.senderEmail})
                  </span>
                </div>
                <span className="text-stone-300">·</span>
                <span className="flex items-center gap-1 text-stone-500">
                  <ChannelIcon className="size-3.5" />
                  {channel.label}
                </span>
                <span className="text-stone-300">·</span>
                <span className="text-stone-400">
                  {formatDate(item.enquiry.receivedAt, "long")}
                </span>
              </div>

              {/* Subject */}
              <div className="text-sm">
                <span className="text-stone-500">Subject: </span>
                <span className="font-medium text-stone-700">
                  {item.enquiry.subject}
                </span>
              </div>

              {/* Message body */}
              <div className="bg-stone-50 rounded-lg border border-stone-100 p-4">
                <p className="text-sm text-stone-700 whitespace-pre-wrap leading-relaxed">
                  {item.enquiry.messageBody}
                </p>
              </div>

              {/* Attachments */}
              {item.enquiry.attachments.length > 0 && (
                <div>
                  <p className="text-xs font-medium text-stone-500 mb-2">
                    Attachments ({item.enquiry.attachments.length})
                  </p>
                  <div className="flex flex-wrap gap-2">
                    {item.enquiry.attachments.map((att) => (
                      <button
                        key={att.id}
                        className="flex items-center gap-2 px-3 py-2 bg-stone-50 hover:bg-stone-100 rounded-lg border border-stone-200 text-sm text-stone-600 transition-colors"
                      >
                        <FileText className="size-4 text-stone-400" />
                        <span>{att.fileName}</span>
                        <span className="text-xs text-stone-400">
                          ({att.fileSize})
                        </span>
                        <Download className="size-3.5 text-stone-400" />
                      </button>
                    ))}
                  </div>
                </div>
              )}
            </div>
          </section>

          {/* Draft Matter Preview */}
          <section className="bg-white rounded-xl border border-stone-200 overflow-hidden">
            <div className="px-5 py-4 border-b border-stone-100">
              <h2 className="text-sm font-semibold text-stone-700">
                Draft Matter Preview
              </h2>
            </div>
            <div className="px-5 py-4 space-y-4">
              {/* Matter fields */}
              <div className="grid grid-cols-2 gap-4 text-sm">
                <div>
                  <span className="text-stone-500">Reference: </span>
                  <span className="font-mono text-stone-700">
                    {item.draftMatter.draftReference}
                  </span>
                </div>
                <div>
                  <span className="text-stone-500">Case Type: </span>
                  <span className="text-stone-700">
                    {item.draftMatter.caseType}
                  </span>
                </div>
                <div>
                  <span className="text-stone-500">Route: </span>
                  <span className="text-stone-700">
                    {item.draftMatter.immigrationRoute}
                  </span>
                </div>
                <div>
                  <span className="text-stone-500">Applicant: </span>
                  <span className="text-stone-700">
                    {item.draftMatter.primaryApplicantName}
                  </span>
                </div>
                {item.draftMatter.sponsorName && (
                  <div>
                    <span className="text-stone-500">Sponsor: </span>
                    <span className="text-stone-700">
                      {item.draftMatter.sponsorName}
                    </span>
                  </div>
                )}
              </div>

              {/* Extracted Facts */}
              <div className="border-t border-stone-100 pt-4">
                <button
                  onClick={() => setFactsExpanded(!factsExpanded)}
                  className="flex items-center gap-2 text-sm font-medium text-stone-600 hover:text-stone-800 transition-colors w-full"
                >
                  <span>
                    Preliminary Facts ({item.draftMatter.extractedFacts.length})
                  </span>
                  {factsExpanded ? (
                    <ChevronUp className="size-4" />
                  ) : (
                    <ChevronDown className="size-4" />
                  )}
                </button>

                {factsExpanded && (
                  <div className="mt-3 space-y-2">
                    {item.draftMatter.extractedFacts.map((fact) => {
                      const conf = CONFIDENCE_ICONS[fact.confidence];
                      const ConfIcon = conf.icon;
                      return (
                        <div
                          key={fact.id}
                          className={`flex items-center gap-3 px-3 py-2 rounded-lg text-sm ${
                            fact.confidence === "missing"
                              ? "bg-amber-50/50"
                              : "bg-stone-50"
                          }`}
                        >
                          <ConfIcon
                            className={`size-4 shrink-0 ${conf.color}`}
                          />
                          <span className="text-stone-500 w-36 shrink-0">
                            {fact.label}
                          </span>
                          <span className="text-stone-700 flex-1">
                            {fact.value || (
                              <span className="italic text-stone-400">
                                Not found
                              </span>
                            )}
                          </span>
                          {fact.source && (
                            <span className="text-xs text-stone-400 shrink-0">
                              {fact.source}
                            </span>
                          )}
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>
            </div>
          </section>
        </div>

        {/* Right: Actions Panel */}
        <div className="w-72 shrink-0">
          <div className="sticky top-20 bg-white rounded-xl border border-stone-200 overflow-hidden">
            <div className="px-5 py-4 border-b border-stone-100">
              <h2 className="text-sm font-semibold text-stone-700">Actions</h2>
            </div>
            <div className="px-5 py-4 space-y-3">
              <button
                onClick={() => setShowConvertModal(true)}
                className="w-full px-4 py-2.5 bg-[#0E4369] hover:bg-[#0B3654] text-white text-sm font-medium rounded-lg transition-colors"
              >
                Convert to Matter
              </button>
              <button
                onClick={handleClarify}
                className="w-full px-4 py-2.5 border border-stone-200 text-stone-700 text-sm font-medium rounded-lg hover:bg-stone-50 transition-colors"
              >
                Request Clarification
              </button>
              <button
                onClick={handleReject}
                className="w-full px-4 py-2.5 border border-red-200 text-red-600 text-sm font-medium rounded-lg hover:bg-red-50 transition-colors"
              >
                Reject Enquiry
              </button>

              <div className="pt-3 border-t border-stone-100">
                <label className="block text-xs font-medium text-stone-500 mb-1.5">
                  Handover Notes
                </label>
                <textarea
                  value={notes}
                  onChange={(e) => setNotes(e.target.value)}
                  onBlur={() => updateNotes(intakeId, notes)}
                  placeholder="Add notes for the assigned lawyer..."
                  rows={4}
                  className="w-full px-3 py-2 text-sm border border-stone-200 rounded-lg resize-none focus:outline-none focus:ring-2 focus:ring-[#0E4369]/20 focus:border-[#0E4369] placeholder-stone-400"
                />
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Conversion Modal */}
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
