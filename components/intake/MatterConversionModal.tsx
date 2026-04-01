"use client";

import { useState } from "react";
import {
  X,
  CheckCircle2,
  AlertTriangle,
  XCircle,
  HelpCircle,
  Trash2,
  Plus,
  AlertCircle,
} from "lucide-react";
import { MOCK_USERS } from "@/data/users";
import type { IntakeItem, ExtractedFact, FactConfidence } from "@/types/intake";

const CONFIDENCE_CONFIG: Record<
  FactConfidence,
  { icon: React.ElementType; color: string; label: string }
> = {
  high: { icon: CheckCircle2, color: "text-emerald-500", label: "High" },
  medium: { icon: AlertTriangle, color: "text-amber-500", label: "Medium" },
  low: { icon: XCircle, color: "text-red-400", label: "Low" },
  missing: { icon: HelpCircle, color: "text-stone-400", label: "Missing" },
};

interface MatterConversionModalProps {
  item: IntakeItem;
  onConvert: () => void;
  onClose: () => void;
}

export function MatterConversionModal({
  item,
  onConvert,
  onClose,
}: MatterConversionModalProps) {
  const lawyers = MOCK_USERS.filter((u) => u.role === "lawyer");
  const assistants = MOCK_USERS.filter(
    (u) => u.role === "assistant" || u.role === "lawyer",
  );

  const [reference, setReference] = useState(item.draftMatter.draftReference);
  const [caseType, setCaseType] = useState(item.draftMatter.caseType);
  const [route, setRoute] = useState(item.draftMatter.immigrationRoute);
  const [legalRepId, setLegalRepId] = useState("");
  const [caseworkerId, setCaseworkerId] = useState("");
  const [matterNotes, setMatterNotes] = useState("");
  const [facts, setFacts] = useState<ExtractedFact[]>([
    ...item.draftMatter.extractedFacts,
  ]);
  const [showValidation, setShowValidation] = useState(false);

  const handleSubmit = () => {
    if (!legalRepId) {
      setShowValidation(true);
      return;
    }
    onConvert();
  };

  const removeFact = (factId: string) => {
    setFacts(facts.filter((f) => f.id !== factId));
  };

  const updateFactValue = (factId: string, value: string) => {
    setFacts(
      facts.map((f) => (f.id === factId ? { ...f, value, confidence: value ? "medium" as FactConfidence : "missing" as FactConfidence } : f)),
    );
  };

  const addFact = () => {
    const newFact: ExtractedFact = {
      id: `f-new-${Date.now()}`,
      label: "",
      value: "",
      confidence: "missing",
      source: "Manual entry",
    };
    setFacts([...facts, newFact]);
  };

  const updateFactLabel = (factId: string, label: string) => {
    setFacts(facts.map((f) => (f.id === factId ? { ...f, label } : f)));
  };

  return (
    <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50">
      <div className="bg-white rounded-2xl shadow-xl w-full max-w-2xl mx-4 max-h-[85vh] flex flex-col">
        {/* Header */}
        <div className="shrink-0 flex items-center justify-between px-6 py-4 border-b border-stone-100">
          <h2 className="text-lg font-semibold text-gray-900">
            Convert Enquiry to Matter
          </h2>
          <button
            onClick={onClose}
            className="p-1.5 rounded-lg hover:bg-gray-100 transition-colors"
          >
            <X className="w-5 h-5 text-gray-500" />
          </button>
        </div>

        {/* Content */}
        <div className="flex-1 overflow-auto p-6 space-y-6">
          {/* Section 1: Matter Details */}
          <div>
            <h3 className="text-sm font-semibold text-stone-700 mb-3">
              Matter Details
            </h3>
            <div className="space-y-3">
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-stone-500 mb-1">
                    Reference
                  </label>
                  <input
                    type="text"
                    value={reference}
                    onChange={(e) => setReference(e.target.value)}
                    className="w-full px-3 py-2 text-sm border border-stone-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-[#0E4369]/20 focus:border-[#0E4369]"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-stone-500 mb-1">
                    Status
                  </label>
                  <input
                    type="text"
                    value="Open"
                    disabled
                    className="w-full px-3 py-2 text-sm border border-stone-200 rounded-lg bg-stone-50 text-stone-500"
                  />
                </div>
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-stone-500 mb-1">
                    Case Type
                  </label>
                  <input
                    type="text"
                    value={caseType}
                    onChange={(e) => setCaseType(e.target.value)}
                    className="w-full px-3 py-2 text-sm border border-stone-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-[#0E4369]/20 focus:border-[#0E4369]"
                  />
                </div>
                <div>
                  <label className="block text-xs font-medium text-stone-500 mb-1">
                    Immigration Route
                  </label>
                  <input
                    type="text"
                    value={route}
                    onChange={(e) => setRoute(e.target.value)}
                    className="w-full px-3 py-2 text-sm border border-stone-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-[#0E4369]/20 focus:border-[#0E4369]"
                  />
                </div>
              </div>
              <div>
                <label className="block text-xs font-medium text-stone-500 mb-1">
                  Notes
                </label>
                <textarea
                  value={matterNotes}
                  onChange={(e) => setMatterNotes(e.target.value)}
                  rows={2}
                  placeholder="Add notes about this matter..."
                  className="w-full px-3 py-2 text-sm border border-stone-200 rounded-lg resize-none focus:outline-none focus:ring-2 focus:ring-[#0E4369]/20 focus:border-[#0E4369] placeholder-stone-400"
                />
              </div>
            </div>
          </div>

          {/* Section 2: Party Assignments */}
          <div>
            <h3 className="text-sm font-semibold text-stone-700 mb-3">
              Party Assignments
            </h3>
            <div className="space-y-3">
              {/* Primary Applicant - locked */}
              <div className="flex items-center gap-3">
                <label className="text-xs font-medium text-stone-500 w-40 shrink-0">
                  Primary Applicant
                </label>
                <div className="flex-1 px-3 py-2 text-sm bg-stone-50 border border-stone-200 rounded-lg text-stone-600 flex items-center gap-2">
                  <CheckCircle2 className="size-3.5 text-emerald-500" />
                  {item.draftMatter.primaryApplicantName}
                  <span className="text-xs text-stone-400 ml-auto">
                    Auto-assigned
                  </span>
                </div>
              </div>

              {/* Sponsor - if detected */}
              {item.draftMatter.sponsorName && (
                <div className="flex items-center gap-3">
                  <label className="text-xs font-medium text-stone-500 w-40 shrink-0">
                    Sponsor
                  </label>
                  <div className="flex-1 px-3 py-2 text-sm bg-stone-50 border border-stone-200 rounded-lg text-stone-600 flex items-center gap-2">
                    <CheckCircle2 className="size-3.5 text-emerald-500" />
                    {item.draftMatter.sponsorName}
                    <span className="text-xs text-stone-400 ml-auto">
                      Detected from CoS
                    </span>
                  </div>
                </div>
              )}

              {/* Legal Representative - required */}
              <div className="flex items-start gap-3">
                <label className="text-xs font-medium text-stone-500 w-40 shrink-0 pt-2">
                  Legal Representative{" "}
                  <span className="text-red-500">*</span>
                </label>
                <div className="flex-1">
                  <select
                    value={legalRepId}
                    onChange={(e) => {
                      setLegalRepId(e.target.value);
                      setShowValidation(false);
                    }}
                    className={`w-full px-3 py-2 text-sm border rounded-lg bg-white focus:outline-none focus:ring-2 focus:ring-[#0E4369]/20 focus:border-[#0E4369] ${
                      showValidation && !legalRepId
                        ? "border-red-300"
                        : "border-stone-200"
                    }`}
                  >
                    <option value="">Select a lawyer...</option>
                    {lawyers.map((l) => (
                      <option key={l.id} value={l.id}>
                        {l.name}
                      </option>
                    ))}
                  </select>
                  {showValidation && !legalRepId && (
                    <p className="flex items-center gap-1 text-xs text-red-500 mt-1">
                      <AlertCircle className="size-3" />
                      Legal representative is required
                    </p>
                  )}
                </div>
              </div>

              {/* Caseworker - optional */}
              <div className="flex items-center gap-3">
                <label className="text-xs font-medium text-stone-500 w-40 shrink-0">
                  Caseworker
                  <span className="text-stone-400 font-normal ml-1">
                    (optional)
                  </span>
                </label>
                <select
                  value={caseworkerId}
                  onChange={(e) => setCaseworkerId(e.target.value)}
                  className="flex-1 px-3 py-2 text-sm border border-stone-200 rounded-lg bg-white focus:outline-none focus:ring-2 focus:ring-[#0E4369]/20 focus:border-[#0E4369]"
                >
                  <option value="">None</option>
                  {assistants.map((a) => (
                    <option key={a.id} value={a.id}>
                      {a.name}
                    </option>
                  ))}
                </select>
              </div>
            </div>
          </div>

          {/* Section 3: Preliminary Facts */}
          <div>
            <h3 className="text-sm font-semibold text-stone-700 mb-3">
              Preliminary Facts ({facts.length})
            </h3>
            <div className="space-y-2">
              {facts.map((fact) => {
                const conf = CONFIDENCE_CONFIG[fact.confidence];
                const ConfIcon = conf.icon;
                return (
                  <div
                    key={fact.id}
                    className={`flex items-center gap-2 px-3 py-2 rounded-lg text-sm ${
                      fact.confidence === "missing"
                        ? "bg-amber-50/50 border border-amber-100"
                        : "bg-stone-50"
                    }`}
                  >
                    <ConfIcon className={`size-4 shrink-0 ${conf.color}`} />
                    {fact.id.startsWith("f-new-") ? (
                      <input
                        type="text"
                        value={fact.label}
                        onChange={(e) =>
                          updateFactLabel(fact.id, e.target.value)
                        }
                        placeholder="Fact label..."
                        className="w-32 shrink-0 px-2 py-0.5 text-xs border border-stone-200 rounded bg-white focus:outline-none focus:ring-1 focus:ring-[#0E4369]/20"
                      />
                    ) : (
                      <span className="text-stone-500 w-32 shrink-0 text-xs">
                        {fact.label}
                      </span>
                    )}
                    <input
                      type="text"
                      value={fact.value}
                      onChange={(e) =>
                        updateFactValue(fact.id, e.target.value)
                      }
                      placeholder="Enter value..."
                      className="flex-1 px-2 py-0.5 text-xs border border-stone-200 rounded bg-white focus:outline-none focus:ring-1 focus:ring-[#0E4369]/20"
                    />
                    <button
                      onClick={() => removeFact(fact.id)}
                      className="p-1 text-stone-400 hover:text-red-500 transition-colors shrink-0"
                    >
                      <Trash2 className="size-3.5" />
                    </button>
                  </div>
                );
              })}
              <button
                onClick={addFact}
                className="flex items-center gap-1.5 text-xs text-stone-500 hover:text-stone-700 px-3 py-2 transition-colors"
              >
                <Plus className="size-3.5" />
                Add fact
              </button>
            </div>
          </div>
        </div>

        {/* Footer */}
        <div className="shrink-0 px-6 py-4 border-t border-stone-100 bg-stone-50/50">
          <p className="text-xs text-stone-400 mb-3">
            Creating this matter will remove the enquiry from the intake queue
            and send a confirmation email to{" "}
            {item.enquiry.senderEmail}.
          </p>
          <div className="flex items-center justify-end gap-3">
            <button
              onClick={onClose}
              className="px-4 py-2.5 text-sm font-medium text-gray-700 hover:bg-gray-100 rounded-lg transition-colors"
            >
              Cancel
            </button>
            <button
              onClick={onClose}
              className="px-4 py-2.5 text-sm font-medium text-stone-600 border border-stone-200 rounded-lg hover:bg-stone-50 transition-colors"
            >
              Save as Draft
            </button>
            <button
              onClick={handleSubmit}
              className="px-4 py-2.5 text-sm font-medium text-white bg-[#0E4369] hover:bg-[#0B3654] rounded-lg transition-colors"
            >
              Create Matter
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
