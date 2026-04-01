"use client";

import { useState } from "react";
import { X, AlertCircle } from "lucide-react";
import { MOCK_USERS } from "@/data/users";
import { useMatterStore, generateMatterReference } from "@/store/matter-store";
import type { Matter } from "@/types/matter";

interface CreateMatterModalProps {
  isOpen: boolean;
  onClose: () => void;
}

export function CreateMatterModal({ isOpen, onClose }: CreateMatterModalProps) {
  const addMatter = useMatterStore((s) => s.addMatter);
  const lawyers = MOCK_USERS.filter((u) => u.role === "lawyer");
  const assistants = MOCK_USERS.filter(
    (u) => u.role === "assistant" || u.role === "lawyer",
  );

  const [caseType, setCaseType] = useState("");
  const [immigrationRoute, setImmigrationRoute] = useState("");
  const [applicantName, setApplicantName] = useState("");
  const [applicantEmail, setApplicantEmail] = useState("");
  const [sponsorName, setSponsorName] = useState("");
  const [legalRepId, setLegalRepId] = useState("");
  const [caseworkerId, setCaseworkerId] = useState("");
  const [notes, setNotes] = useState("");
  const [showValidation, setShowValidation] = useState(false);

  if (!isOpen) return null;

  const canSubmit = caseType && applicantName && legalRepId;

  const handleSubmit = () => {
    if (!canSubmit) {
      setShowValidation(true);
      return;
    }

    const now = new Date().toISOString();
    const ref = generateMatterReference();
    const refNum = ref.split("-").slice(1).join("-");
    const legalRepUser = lawyers.find((l) => l.id === legalRepId);
    const caseworkerUser = caseworkerId ? assistants.find((a) => a.id === caseworkerId) : null;

    const newMatter: Matter = {
      id: `mtr-${Date.now()}`,
      reference: ref,
      caseType,
      immigrationRoute: immigrationRoute || caseType,
      applicantName,
      applicantEmail,
      sponsorName: sponsorName || undefined,
      status: "open",
      assignedLawyerId: legalRepId,
      assignedCaseworkerId: caseworkerId || null,
      notes,
      parties: [
        { role: "primary_applicant", personName: applicantName, personEmail: applicantEmail || undefined },
        ...(sponsorName ? [{ role: "sponsor" as const, orgName: sponsorName }] : []),
        ...(legalRepUser ? [{ role: "legal_representative" as const, personName: legalRepUser.name, personEmail: legalRepUser.email }] : []),
        ...(caseworkerUser ? [{ role: "caseworker" as const, personName: caseworkerUser.name, personEmail: caseworkerUser.email }] : []),
      ],
      applications: [
        {
          id: `app-${Date.now()}-01`,
          reference: `APP-${refNum}-01`,
          applicationType: "initial" as const,
          visaRoute: immigrationRoute || caseType,
          status: "draft" as const,
          applicantName,
          leadApplicationId: null,
          parties: [
            { role: "applicant" as const, personName: applicantName, personEmail: applicantEmail || undefined },
            ...(sponsorName ? [{ role: "sponsor" as const, orgName: sponsorName }] : []),
          ],
          createdAt: now,
          updatedAt: now,
        },
      ],
      createdAt: now,
      updatedAt: now,
    };

    addMatter(newMatter);
    onClose();
  };

  return (
    <div className="fixed inset-0 bg-black/50 flex items-center justify-center z-50">
      <div className="bg-white rounded-2xl shadow-xl w-full max-w-xl mx-4 max-h-[85vh] flex flex-col">
        {/* Header */}
        <div className="shrink-0 flex items-center justify-between px-6 py-4 border-b border-stone-100">
          <h2 className="text-lg font-semibold text-gray-900">
            Create New Matter
          </h2>
          <button
            onClick={onClose}
            className="p-1.5 rounded-lg hover:bg-gray-100 transition-colors"
          >
            <X className="w-5 h-5 text-gray-500" />
          </button>
        </div>

        {/* Content */}
        <div className="flex-1 overflow-auto p-6 space-y-5">
          {/* Case Type */}
          <div>
            <label className="block text-sm font-medium text-stone-700 mb-1.5">
              Case Type <span className="text-red-500">*</span>
            </label>
            <input
              type="text"
              value={caseType}
              onChange={(e) => setCaseType(e.target.value)}
              placeholder="e.g. Skilled Worker Extension"
              className={`w-full px-4 py-2.5 border rounded-lg text-sm text-gray-900 placeholder-gray-400 focus:outline-none focus:ring-2 focus:ring-[#0E4369]/20 focus:border-[#0E4369] transition-colors ${
                showValidation && !caseType
                  ? "border-red-300"
                  : "border-gray-200"
              }`}
            />
          </div>

          {/* Immigration Route */}
          <div>
            <label className="block text-sm font-medium text-stone-700 mb-1.5">
              Immigration Route
            </label>
            <input
              type="text"
              value={immigrationRoute}
              onChange={(e) => setImmigrationRoute(e.target.value)}
              placeholder="e.g. Skilled Worker"
              className="w-full px-4 py-2.5 border border-gray-200 rounded-lg text-sm text-gray-900 placeholder-gray-400 focus:outline-none focus:ring-2 focus:ring-[#0E4369]/20 focus:border-[#0E4369] transition-colors"
            />
          </div>

          {/* Applicant Name */}
          <div>
            <label className="block text-sm font-medium text-stone-700 mb-1.5">
              Applicant Name <span className="text-red-500">*</span>
            </label>
            <input
              type="text"
              value={applicantName}
              onChange={(e) => setApplicantName(e.target.value)}
              placeholder="Full name"
              className={`w-full px-4 py-2.5 border rounded-lg text-sm text-gray-900 placeholder-gray-400 focus:outline-none focus:ring-2 focus:ring-[#0E4369]/20 focus:border-[#0E4369] transition-colors ${
                showValidation && !applicantName
                  ? "border-red-300"
                  : "border-gray-200"
              }`}
            />
          </div>

          {/* Applicant Email */}
          <div>
            <label className="block text-sm font-medium text-stone-700 mb-1.5">
              Applicant Email
            </label>
            <input
              type="email"
              value={applicantEmail}
              onChange={(e) => setApplicantEmail(e.target.value)}
              placeholder="email@example.com"
              className="w-full px-4 py-2.5 border border-gray-200 rounded-lg text-sm text-gray-900 placeholder-gray-400 focus:outline-none focus:ring-2 focus:ring-[#0E4369]/20 focus:border-[#0E4369] transition-colors"
            />
          </div>

          {/* Sponsor */}
          <div>
            <label className="block text-sm font-medium text-stone-700 mb-1.5">
              Sponsor Name
            </label>
            <input
              type="text"
              value={sponsorName}
              onChange={(e) => setSponsorName(e.target.value)}
              placeholder="e.g. TechCorp Ltd"
              className="w-full px-4 py-2.5 border border-gray-200 rounded-lg text-sm text-gray-900 placeholder-gray-400 focus:outline-none focus:ring-2 focus:ring-[#0E4369]/20 focus:border-[#0E4369] transition-colors"
            />
          </div>

          {/* Legal Representative */}
          <div>
            <label className="block text-sm font-medium text-stone-700 mb-1.5">
              Legal Representative <span className="text-red-500">*</span>
            </label>
            <select
              value={legalRepId}
              onChange={(e) => {
                setLegalRepId(e.target.value);
                setShowValidation(false);
              }}
              className={`w-full px-4 py-2.5 border rounded-lg text-sm bg-white focus:outline-none focus:ring-2 focus:ring-[#0E4369]/20 focus:border-[#0E4369] transition-colors ${
                showValidation && !legalRepId
                  ? "border-red-300"
                  : "border-gray-200"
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

          {/* Caseworker */}
          <div>
            <label className="block text-sm font-medium text-stone-700 mb-1.5">
              Caseworker{" "}
              <span className="text-stone-400 font-normal">(optional)</span>
            </label>
            <select
              value={caseworkerId}
              onChange={(e) => setCaseworkerId(e.target.value)}
              className="w-full px-4 py-2.5 border border-gray-200 rounded-lg text-sm bg-white focus:outline-none focus:ring-2 focus:ring-[#0E4369]/20 focus:border-[#0E4369] transition-colors"
            >
              <option value="">None</option>
              {assistants.map((a) => (
                <option key={a.id} value={a.id}>
                  {a.name}
                </option>
              ))}
            </select>
          </div>

          {/* Notes */}
          <div>
            <label className="block text-sm font-medium text-stone-700 mb-1.5">
              Notes
            </label>
            <textarea
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              rows={3}
              placeholder="Add any initial notes..."
              className="w-full px-4 py-2.5 border border-gray-200 rounded-lg text-sm resize-none placeholder-gray-400 focus:outline-none focus:ring-2 focus:ring-[#0E4369]/20 focus:border-[#0E4369] transition-colors"
            />
          </div>
        </div>

        {/* Footer */}
        <div className="shrink-0 px-6 py-4 border-t border-stone-100 bg-stone-50/50 flex items-center justify-end gap-3">
          <button
            onClick={onClose}
            className="px-4 py-2.5 text-sm font-medium text-gray-700 hover:bg-gray-100 rounded-lg transition-colors"
          >
            Cancel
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
  );
}
