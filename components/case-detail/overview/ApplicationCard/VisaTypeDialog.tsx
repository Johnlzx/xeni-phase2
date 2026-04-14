"use client";

import { useState, useEffect } from "react";
import {
  FileText,
  Check,
  Circle,
  ArrowRight,
} from "lucide-react";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
  DialogDescription,
  DialogFooter,
} from "@/components/ui/dialog";
import { cn } from "@/lib/utils";
import { VisaType } from "@/types";
import { useCaseDetailStore, useDocumentGroups } from "@/store/case-detail-store";
import { VISA_TYPE_ICONS } from "@/data/visa-types";

// Visa Types Configuration
export const VISA_TYPES_CONFIG: {
  id: VisaType;
  name: string;
  shortName: string;
  description: string;
  icon: React.ElementType;
  processingTime: string;
  color: string;
  bgColor: string;
  borderColor: string;
}[] = [
  {
    id: "skilled-worker",
    name: "Skilled Worker Visa",
    shortName: "Skilled Worker",
    description: "Job offer from a UK employer with sponsor licence",
    icon: VISA_TYPE_ICONS["skilled-worker"],
    processingTime: "3 weeks",
    color: "text-blue-600",
    bgColor: "bg-blue-50",
    borderColor: "border-blue-200",
  },
  {
    id: "naturalisation",
    name: "Naturalisation",
    shortName: "Naturalisation",
    description: "Apply for British citizenship through naturalisation",
    icon: VISA_TYPE_ICONS["naturalisation"],
    processingTime: "6 months",
    color: "text-violet-600",
    bgColor: "bg-violet-50",
    borderColor: "border-violet-200",
  },
  {
    id: "visitor",
    name: "Visitor Visa",
    shortName: "Visitor",
    description: "Tourism, family visits, or business meetings",
    icon: VISA_TYPE_ICONS["visitor"],
    processingTime: "3 weeks",
    color: "text-sky-600",
    bgColor: "bg-sky-50",
    borderColor: "border-sky-200",
  },
  {
    id: "partner-spouse",
    name: "Partner/Spouse Visa (outside the UK)",
    shortName: "Partner/Spouse",
    description: "Join British citizens or settled partners from outside the UK",
    icon: VISA_TYPE_ICONS["partner-spouse"],
    processingTime: "24 weeks",
    color: "text-rose-600",
    bgColor: "bg-rose-50",
    borderColor: "border-rose-200",
  },
  {
    id: "au-partner",
    name: "Partner Visa (Australia, subclass 820/801)",
    shortName: "AU Partner",
    description: "Onshore partner visa for Australia — temporary (820) and permanent (801) stages",
    icon: VISA_TYPE_ICONS["au-partner"],
    processingTime: "12–24 months",
    color: "text-teal-600",
    bgColor: "bg-teal-50",
    borderColor: "border-teal-200",
  },
];

// Get visa config by ID
export function getVisaConfig(visaId: VisaType) {
  return VISA_TYPES_CONFIG.find((v) => v.id === visaId);
}

// Ready for Analysis
function ReadyForAnalysisStep({
  selectedVisa,
  onStartAnalysis,
  onClose,
  isStarting,
}: {
  selectedVisa: VisaType | null;
  onStartAnalysis: () => void;
  onClose: () => void;
  isStarting: boolean;
}) {
  const documentGroups = useDocumentGroups();
  const setActiveNav = useCaseDetailStore((state) => state.setActiveNav);
  const uploadDocuments = useCaseDetailStore((state) => state.uploadDocuments);
  const visaConfig = selectedVisa ? getVisaConfig(selectedVisa) : null;

  const [uploadedFiles, setUploadedFiles] = useState<File[]>([]);
  const [isUploading, setIsUploading] = useState(false);

  // Get ready files (reviewed status, excluding unclassified)
  const readyGroups = documentGroups.filter(
    (g) => g.id !== "unclassified" && g.status === "reviewed",
  );
  const pendingGroups = documentGroups.filter(
    (g) => g.id !== "unclassified" && g.status === "pending",
  );

  const readyFiles = readyGroups.flatMap((g) =>
    g.files.filter((f) => !f.isRemoved),
  );
  const totalPages = readyFiles.reduce((sum, f) => sum + (f.pages || 1), 0);

  const hasNoReadyDocuments = readyFiles.length === 0;

  // Handle going to documents page
  const handleGoToDocuments = () => {
    onClose();
    setActiveNav("documents");
  };

  // Handle file selection
  const handleFileSelect = (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = e.target.files;
    if (files) {
      setUploadedFiles(Array.from(files));
    }
  };

  // Handle drag and drop
  const handleDrop = (e: React.DragEvent) => {
    e.preventDefault();
    const files = e.dataTransfer.files;
    if (files) {
      setUploadedFiles(Array.from(files));
    }
  };

  // Handle submit upload
  const handleSubmitUpload = async () => {
    setIsUploading(true);
    // Simulate upload and trigger document processing
    uploadDocuments();
    onClose();
  };

  // Remove a file from selection
  const handleRemoveFile = (index: number) => {
    setUploadedFiles((prev) => prev.filter((_, i) => i !== index));
  };

  // Empty state - no ready documents
  if (hasNoReadyDocuments) {
    return (
      <>
        <DialogHeader className="px-6 pt-6 pb-4">
          <div className="flex items-center gap-3 mb-1">
            <div className="size-10 rounded-xl bg-amber-50 flex items-center justify-center">
              <FileText size={20} className="text-amber-600" />
            </div>
            <div>
              <DialogTitle className="text-balance">
                Upload Documents
              </DialogTitle>
              <DialogDescription className="text-pretty mt-0.5">
                Add files to continue with your application
              </DialogDescription>
            </div>
          </div>
        </DialogHeader>

        <div className="px-6 pb-6">
          {/* Uploaded Files Display */}
          {uploadedFiles.length > 0 && (
            <div className="mb-4">
              <div className="flex flex-wrap gap-2">
                {uploadedFiles.map((file, index) => (
                  <div
                    key={`${file.name}-${index}`}
                    className="inline-flex items-center gap-2 px-3 py-2 rounded-lg border border-stone-200 bg-white"
                  >
                    <div className="size-6 rounded bg-rose-100 flex items-center justify-center shrink-0">
                      <FileText size={12} className="text-rose-600" />
                    </div>
                    <span className="text-sm text-stone-700 max-w-[180px] truncate">
                      {file.name}
                    </span>
                    <button
                      type="button"
                      onClick={() => handleRemoveFile(index)}
                      className="size-5 rounded-full flex items-center justify-center text-stone-400 hover:text-stone-600 hover:bg-stone-100 transition-colors"
                      aria-label={`Remove ${file.name}`}
                    >
                      <span className="text-lg leading-none">&times;</span>
                    </button>
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* Upload Zone */}
          <label
            className={cn(
              "block border-2 border-dashed rounded-xl p-8 text-center cursor-pointer transition-colors",
              "border-stone-200 hover:border-stone-300 hover:bg-stone-50",
            )}
            onDragOver={(e) => e.preventDefault()}
            onDrop={handleDrop}
          >
            <input
              type="file"
              className="hidden"
              multiple
              accept=".pdf,.jpg,.jpeg,.png"
              onChange={handleFileSelect}
            />
            <div className="size-12 mx-auto mb-3 rounded-full bg-stone-100 flex items-center justify-center">
              <ArrowRight size={24} className="text-stone-400 -rotate-90" />
            </div>
            <p className="text-sm font-medium text-stone-800">
              Drop files here or click to browse
            </p>
            <p className="text-xs text-stone-500 mt-1">
              PDF, JPG, PNG supported
            </p>
          </label>

          {/* Info text */}
          <p className="text-xs text-stone-500 mt-4 text-center text-pretty">
            After upload, you&apos;ll need to review and confirm documents in the Documents section
          </p>
        </div>

        <DialogFooter className="px-6 py-4 border-t border-stone-100 bg-stone-50 flex-row justify-end gap-3">
          <button
            onClick={onClose}
            className="px-4 py-2 text-sm text-stone-600 hover:bg-stone-100 rounded-lg transition-colors"
          >
            Cancel
          </button>
          {uploadedFiles.length > 0 ? (
            <button
              onClick={handleSubmitUpload}
              disabled={isUploading}
              className={cn(
                "px-4 py-2 text-sm font-medium rounded-lg transition-colors",
                isUploading
                  ? "bg-stone-100 text-stone-400"
                  : "bg-[#0E4268] text-white hover:bg-[#0a3555]",
              )}
            >
              {isUploading ? "Uploading..." : "Upload"}
            </button>
          ) : (
            <button
              onClick={handleGoToDocuments}
              className="px-4 py-2 text-sm font-medium rounded-lg bg-[#0E4268] text-white hover:bg-[#0a3555] transition-colors"
            >
              Go to Documents
            </button>
          )}
        </DialogFooter>
      </>
    );
  }

  // Has ready documents
  return (
    <>
      <DialogHeader className="px-6 pt-6 pb-4 border-b border-stone-100">
        <div className="flex items-center gap-2 mb-2">
          {visaConfig && (
            <div
              className={cn(
                "size-8 rounded-lg flex items-center justify-center",
                visaConfig.bgColor,
              )}
            >
              <visaConfig.icon size={16} className={visaConfig.color} />
            </div>
          )}
          <DialogTitle className="text-balance">Ready for Analysis</DialogTitle>
        </div>
        <DialogDescription className="text-pretty">
          The following reviewed documents will be analyzed to extract
          information for your {visaConfig?.shortName} application
        </DialogDescription>
      </DialogHeader>

      <div className="p-6">
        {/* Document List */}
        <div className="space-y-2 max-h-[280px] overflow-y-auto">
          {/* Ready Groups */}
          {readyGroups.map((group) => {
            const files = group.files.filter((f) => !f.isRemoved);
            const pages = files.reduce((sum, f) => sum + (f.pages || 1), 0);
            return (
              <div
                key={group.id}
                className="flex items-center justify-between py-2 px-3 rounded-lg bg-emerald-50/50"
              >
                <div className="flex items-center gap-2">
                  <Check className="size-4 text-emerald-600" />
                  <span className="text-sm text-stone-700">{group.title}</span>
                </div>
                <span className="text-xs text-stone-500 tabular-nums">
                  {pages} {pages === 1 ? "page" : "pages"}
                </span>
              </div>
            );
          })}

          {/* Pending Groups */}
          {pendingGroups.map((group) => {
            const files = group.files.filter((f) => !f.isRemoved);
            const pages = files.reduce((sum, f) => sum + (f.pages || 1), 0);
            if (pages === 0) return null;
            return (
              <div
                key={group.id}
                className="flex items-center justify-between py-2 px-3 rounded-lg bg-stone-50"
              >
                <div className="flex items-center gap-2">
                  <Circle className="size-4 text-stone-400" />
                  <span className="text-sm text-stone-500">{group.title}</span>
                  <span className="text-xs text-stone-400">(pending review)</span>
                </div>
                <span className="text-xs text-stone-400 tabular-nums">
                  {pages} {pages === 1 ? "page" : "pages"}
                </span>
              </div>
            );
          })}
        </div>

        {/* Summary */}
        <div className="mt-4 pt-4 border-t border-stone-100">
          <div className="flex items-center gap-2 text-xs text-stone-600">
            <FileText className="size-3.5" />
            <span className="tabular-nums">
              {readyGroups.length}{" "}
              {readyGroups.length === 1 ? "category" : "categories"} ready
            </span>
            <span className="text-stone-400">·</span>
            <span className="tabular-nums">{totalPages} pages total</span>
          </div>
        </div>
      </div>

      <DialogFooter className="px-6 py-4 border-t border-stone-100 bg-stone-50 flex-row justify-end gap-2">
        <button
          onClick={onClose}
          className="px-4 py-2 text-sm text-stone-600 hover:bg-stone-100 rounded-lg transition-colors"
        >
          Cancel
        </button>
        <button
          onClick={onStartAnalysis}
          disabled={isStarting}
          className={cn(
            "px-4 py-2 text-sm font-medium rounded-lg transition-colors flex items-center gap-2",
            !isStarting
              ? "bg-[#0E4268] text-white hover:bg-[#0a3555]"
              : "bg-stone-100 text-stone-400 cursor-not-allowed",
          )}
        >
          {isStarting ? "Starting..." : "Start Analysis"}
          {!isStarting && <ArrowRight size={14} />}
        </button>
      </DialogFooter>
    </>
  );
}

// Visa Type Selection Step - shown when no visa type is selected
function VisaTypeSelectionStep({
  onSelect,
  onClose,
}: {
  onSelect: (visaType: VisaType) => void;
  onClose: () => void;
}) {
  const [hoveredVisa, setHoveredVisa] = useState<VisaType | null>(null);

  return (
    <>
      <DialogHeader className="px-6 pt-6 pb-4 border-b border-stone-100">
        <DialogTitle className="text-balance">Select Visa Type</DialogTitle>
        <DialogDescription className="text-pretty">
          Choose the visa route for this application to begin gap analysis
        </DialogDescription>
      </DialogHeader>

      <div className="p-4">
        <div className="space-y-2">
          {VISA_TYPES_CONFIG.map((visa) => {
            const isHovered = hoveredVisa === visa.id;
            return (
              <button
                key={visa.id}
                onClick={() => onSelect(visa.id)}
                onMouseEnter={() => setHoveredVisa(visa.id)}
                onMouseLeave={() => setHoveredVisa(null)}
                className={cn(
                  "w-full flex items-center gap-3 p-3 rounded-xl border transition-all text-left",
                  isHovered
                    ? `${visa.borderColor} ${visa.bgColor}`
                    : "border-stone-200 hover:border-stone-300",
                )}
              >
                <div
                  className={cn(
                    "size-10 rounded-lg flex items-center justify-center shrink-0",
                    visa.bgColor,
                  )}
                >
                  <visa.icon size={20} className={visa.color} />
                </div>
                <div className="flex-1 min-w-0">
                  <div className="text-sm font-medium text-stone-900">
                    {visa.name}
                  </div>
                  <div className="text-xs text-stone-500 mt-0.5">
                    {visa.description}
                  </div>
                </div>
                <div className="shrink-0 text-xs text-stone-400">
                  {visa.processingTime}
                </div>
              </button>
            );
          })}
        </div>
      </div>

      <DialogFooter className="px-6 py-4 border-t border-stone-100 bg-stone-50 flex-row justify-end">
        <button
          onClick={onClose}
          className="px-4 py-2 text-sm text-stone-600 hover:bg-stone-100 rounded-lg transition-colors"
        >
          Cancel
        </button>
      </DialogFooter>
    </>
  );
}

// Party Selection Step — pick who the application is for
function PartySelectionStep({
  visaType,
  onSelect,
  onBack,
  onClose,
}: {
  visaType: VisaType;
  onSelect: (partyId: string) => void;
  onBack: () => void;
  onClose: () => void;
}) {
  const parties = useCaseDetailStore((state) => state.parties);
  const addParty = useCaseDetailStore((state) => state.addParty);
  const visaConfig = getVisaConfig(visaType);
  const [showAddForm, setShowAddForm] = useState(false);
  const [newName, setNewName] = useState("");
  const [newRole, setNewRole] = useState<"dependant" | "applicant">("dependant");
  const [newRelationship, setNewRelationship] = useState("");

  const handleAddParty = () => {
    if (!newName.trim()) return;
    const id = addParty({
      role: newRole,
      name: newName.trim(),
      relationship: newRelationship.trim() || undefined,
    });
    setNewName("");
    setNewRelationship("");
    setShowAddForm(false);
    onSelect(id);
  };

  return (
    <>
      <DialogHeader className="px-6 pt-6 pb-4 border-b border-stone-100">
        <div className="flex items-center gap-2 mb-1">
          {visaConfig && (
            <div className={cn("size-8 rounded-lg flex items-center justify-center", visaConfig.bgColor)}>
              <visaConfig.icon size={16} className={visaConfig.color} />
            </div>
          )}
          <div>
            <DialogTitle className="text-balance">Who is this application for?</DialogTitle>
            <DialogDescription className="text-pretty mt-0.5">
              Select a party from this matter, or add a new one
            </DialogDescription>
          </div>
        </div>
      </DialogHeader>

      <div className="p-4 space-y-2">
        {parties.map((party) => (
          <button
            key={party.id}
            onClick={() => onSelect(party.id)}
            className="w-full flex items-center gap-3 p-3 rounded-xl border border-stone-200 hover:border-stone-300 hover:bg-stone-50 transition-all text-left"
          >
            <div className="size-10 rounded-full bg-stone-100 flex items-center justify-center shrink-0">
              <span className="text-sm font-semibold text-stone-600">
                {party.name.split(" ").map(n => n[0]).join("").slice(0, 2)}
              </span>
            </div>
            <div className="flex-1 min-w-0">
              <div className="text-sm font-medium text-stone-900">{party.name}</div>
              <div className="text-xs text-stone-500 capitalize">
                {party.role}{party.relationship ? ` · ${party.relationship}` : ""}
              </div>
            </div>
            {party.passport && (
              <span className="text-[10px] text-stone-400 bg-stone-100 px-1.5 py-0.5 rounded">
                Passport on file
              </span>
            )}
          </button>
        ))}

        {/* Add new party inline */}
        {showAddForm ? (
          <div className="p-3 rounded-xl border border-stone-200 bg-stone-50 space-y-2">
            <input
              type="text"
              value={newName}
              onChange={(e) => setNewName(e.target.value)}
              placeholder="Full name"
              className="w-full text-sm px-3 py-2 border border-stone-200 rounded-lg bg-white focus:outline-none focus:ring-2 focus:ring-[#0E4268]/20 focus:border-[#0E4268]"
              autoFocus
              onKeyDown={(e) => { if (e.key === "Enter") handleAddParty(); }}
            />
            <div className="flex gap-2">
              <select
                value={newRole}
                onChange={(e) => setNewRole(e.target.value as "dependant" | "applicant")}
                className="text-sm px-2 py-1.5 border border-stone-200 rounded-lg bg-white"
              >
                <option value="dependant">Dependant</option>
                <option value="applicant">Applicant</option>
              </select>
              <input
                type="text"
                value={newRelationship}
                onChange={(e) => setNewRelationship(e.target.value)}
                placeholder="Relationship (e.g., spouse, child)"
                className="flex-1 text-sm px-3 py-1.5 border border-stone-200 rounded-lg bg-white focus:outline-none focus:ring-2 focus:ring-[#0E4268]/20"
              />
            </div>
            <div className="flex justify-end gap-2">
              <button
                onClick={() => setShowAddForm(false)}
                className="px-3 py-1.5 text-xs text-stone-500 hover:bg-stone-100 rounded-lg"
              >
                Cancel
              </button>
              <button
                onClick={handleAddParty}
                disabled={!newName.trim()}
                className={cn(
                  "px-3 py-1.5 text-xs font-medium rounded-lg",
                  newName.trim()
                    ? "bg-[#0E4268] text-white hover:bg-[#0a3555]"
                    : "bg-stone-200 text-stone-400",
                )}
              >
                Add & Select
              </button>
            </div>
          </div>
        ) : (
          <button
            onClick={() => setShowAddForm(true)}
            className="w-full flex items-center gap-3 p-3 rounded-xl border-2 border-dashed border-stone-200 hover:border-stone-300 hover:bg-stone-50 transition-all text-left"
          >
            <div className="size-10 rounded-full bg-stone-100 flex items-center justify-center shrink-0">
              <span className="text-lg text-stone-400">+</span>
            </div>
            <div>
              <div className="text-sm font-medium text-stone-600">Add new party</div>
              <div className="text-xs text-stone-400">Add a person not yet listed</div>
            </div>
          </button>
        )}
      </div>

      <DialogFooter className="px-6 py-4 border-t border-stone-100 bg-stone-50 flex-row justify-between">
        <button
          onClick={onBack}
          className="px-4 py-2 text-sm text-stone-600 hover:bg-stone-100 rounded-lg transition-colors"
        >
          Back
        </button>
        <button
          onClick={onClose}
          className="px-4 py-2 text-sm text-stone-600 hover:bg-stone-100 rounded-lg transition-colors"
        >
          Cancel
        </button>
      </DialogFooter>
    </>
  );
}

interface VisaTypeDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

type DialogStep = "select_visa" | "select_party" | "confirm_analysis";

export function VisaTypeDialog({ open, onOpenChange }: VisaTypeDialogProps) {
  const currentVisaType = useCaseDetailStore((state) => state.selectedVisaType);
  const setSelectedVisaType = useCaseDetailStore((state) => state.setSelectedVisaType);
  const createApplication = useCaseDetailStore((state) => state.createApplication);
  const applications = useCaseDetailStore((state) => state.applications);
  const parties = useCaseDetailStore((state) => state.parties);
  const startAnalysis = useCaseDetailStore((state) => state.startAnalysis);

  const [isStarting, setIsStarting] = useState(false);
  const [dialogVisaType, setDialogVisaType] = useState<VisaType | null>(null);
  const [selectedPartyId, setSelectedPartyId] = useState<string | null>(null);
  const [step, setStep] = useState<DialogStep>("select_visa");

  // The effective visa type: either already set in store, or just selected in dialog
  const effectiveVisaType = currentVisaType ?? dialogVisaType;

  // Determine initial step when dialog opens
  useEffect(() => {
    if (open) {
      setIsStarting(false);
      setDialogVisaType(null);
      setSelectedPartyId(null);

      if (currentVisaType && applications.length > 0) {
        // Existing application with visa type — go straight to confirm
        setStep("confirm_analysis");
      } else if (currentVisaType) {
        // Visa type set but no application — need party selection (or skip if only 1 party)
        if (parties.length <= 1) {
          setStep("confirm_analysis");
        } else {
          setStep("select_party");
        }
      } else {
        // No visa type — start with visa selection
        setStep("select_visa");
      }
    }
  }, [open, currentVisaType, applications.length, parties.length]);

  const handleClose = () => {
    onOpenChange(false);
  };

  const handleVisaSelect = (visaType: VisaType) => {
    setDialogVisaType(visaType);
    setSelectedVisaType(visaType);

    // If only 1 party (or no parties), skip party selection
    if (parties.length <= 1) {
      setSelectedPartyId(parties[0]?.id ?? null);
      setStep("confirm_analysis");
    } else {
      setStep("select_party");
    }
  };

  const handlePartySelect = (partyId: string) => {
    setSelectedPartyId(partyId);
    setStep("confirm_analysis");
  };

  const handleStartAnalysis = async () => {
    setIsStarting(true);
    const visa = effectiveVisaType!;

    // Create application if needed
    if (applications.length === 0 || dialogVisaType) {
      const party = parties.find((p) => p.id === selectedPartyId);
      createApplication(visa, party?.name, selectedPartyId ?? undefined);
    }

    onOpenChange(false);
    await startAnalysis();
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-2xl bg-white p-0" hideCloseButton>
        {step === "select_visa" && (
          <VisaTypeSelectionStep
            onSelect={handleVisaSelect}
            onClose={handleClose}
          />
        )}
        {step === "select_party" && effectiveVisaType && (
          <PartySelectionStep
            visaType={effectiveVisaType}
            onSelect={handlePartySelect}
            onBack={() => setStep("select_visa")}
            onClose={handleClose}
          />
        )}
        {step === "confirm_analysis" && (
          <ReadyForAnalysisStep
            selectedVisa={effectiveVisaType}
            onStartAnalysis={handleStartAnalysis}
            onClose={handleClose}
            isStarting={isStarting}
          />
        )}
      </DialogContent>
    </Dialog>
  );
}
