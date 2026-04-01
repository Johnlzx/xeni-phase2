"use client";

import { useState } from "react";
import Link from "next/link";
import {
  ArrowLeft,
  User,
  Building2,
  Calendar,
  Clock,
  Briefcase,
  UserCheck,
  Users,
  Link2,
  FileText,
  CheckCircle2,
  AlertCircle,
  ChevronRight,
} from "lucide-react";
import { Badge } from "@/components/ui/custom-badge";
import { MATTER_STATUSES, ROUTES } from "@/data/constants";
import { formatDate } from "@/lib/utils";
import type {
  Matter,
  Application,
  ApplicationStatus,
  MatterPartyRole,
  ApplicationPartyRole,
} from "@/types/matter";

const PARTY_ROLE_LABELS: Record<MatterPartyRole, string> = {
  primary_applicant: "Primary Applicant",
  sponsor: "Sponsor",
  sponsor_contact: "Sponsor Contact",
  billing_contact: "Billing Contact",
  legal_representative: "Legal Representative",
  caseworker: "Caseworker",
  referring_agent: "Referring Agent",
};

const APP_PARTY_ROLE_LABELS: Record<ApplicationPartyRole, string> = {
  applicant: "Applicant",
  sponsor: "Sponsor",
  dependant: "Dependant",
  financial_sponsor: "Financial Sponsor",
  host: "Host",
  referee: "Referee",
};

const APP_STATUS_CONFIG: Record<ApplicationStatus, { label: string; variant: string }> = {
  draft: { label: "Draft", variant: "default" },
  "in-progress": { label: "In Progress", variant: "info" },
  "pending-docs": { label: "Pending Docs", variant: "warning" },
  ready: { label: "Ready", variant: "success" },
  submitted: { label: "Submitted", variant: "info" },
  approved: { label: "Approved", variant: "success" },
  refused: { label: "Refused", variant: "error" },
};

type Tab = "overview" | "applications";

export function MatterDetailPage({ matter }: { matter: Matter }) {
  const [activeTab, setActiveTab] = useState<Tab>("overview");
  const statusConfig = MATTER_STATUSES[matter.status];

  const tabs: { id: Tab; label: string; count?: number }[] = [
    { id: "overview", label: "Overview" },
    { id: "applications", label: "Applications", count: matter.applications.length },
  ];

  return (
    <div className="h-full flex flex-col bg-[#F8FAFC]">
      {/* Breadcrumb + Tabs header */}
      <div className="shrink-0 bg-white border-b border-stone-200">
        <div className="px-6 pt-3 pb-0">
          {/* Breadcrumb */}
          <div className="flex items-center gap-2 mb-3">
            <Link
              href={ROUTES.MATTERS}
              className="inline-flex items-center gap-1 text-xs text-stone-400 hover:text-stone-600 transition-colors"
            >
              <ArrowLeft className="size-3" />
              Matters
            </Link>
            <span className="text-stone-300 text-xs">/</span>
            <span className="text-xs font-mono text-stone-500">
              {matter.reference}
            </span>
          </div>

          {/* Tabs */}
          <div className="flex items-center gap-1">
            {tabs.map((tab) => (
              <button
                key={tab.id}
                onClick={() => setActiveTab(tab.id)}
                className={`px-3 py-2 text-sm font-medium border-b-2 transition-colors ${
                  activeTab === tab.id
                    ? "border-stone-900 text-stone-900"
                    : "border-transparent text-stone-400 hover:text-stone-600"
                }`}
              >
                {tab.label}
                {tab.count !== undefined && (
                  <span className="ml-1.5 text-xs tabular-nums text-stone-400">
                    {tab.count}
                  </span>
                )}
              </button>
            ))}
          </div>
        </div>
      </div>

      {/* Content area: main + properties sidebar */}
      <div className="flex-1 flex min-h-0 overflow-hidden">
        {/* Main content */}
        <div className="flex-1 overflow-y-auto">
          <div className="px-6 py-6 max-w-3xl">
            {activeTab === "overview" ? (
              <OverviewTab matter={matter} />
            ) : (
              <ApplicationsTab matter={matter} />
            )}
          </div>
        </div>

        {/* Properties sidebar */}
        <div className="w-72 shrink-0 border-l border-stone-200 bg-white overflow-y-auto">
          <PropertiesPanel matter={matter} />
        </div>
      </div>
    </div>
  );
}

/* ─── Overview Tab ─── */

function OverviewTab({ matter }: { matter: Matter }) {
  const statusConfig = MATTER_STATUSES[matter.status];

  return (
    <div className="space-y-6">
      {/* Title */}
      <div>
        <h1 className="text-xl font-semibold text-stone-900">
          {matter.applicantName}
        </h1>
        <p className="text-sm text-stone-500 mt-1">{matter.caseType}</p>
      </div>

      {/* Inline properties */}
      <div className="flex flex-wrap items-center gap-3 text-sm">
        <Badge variant={statusConfig.variant as "warning" | "info" | "success" | "default"}>
          {statusConfig.label}
        </Badge>
        <span className="flex items-center gap-1.5 text-stone-500">
          <Briefcase className="size-3.5" />
          {matter.immigrationRoute}
        </span>
        {matter.sponsorName && (
          <span className="flex items-center gap-1.5 text-stone-500">
            <Building2 className="size-3.5" />
            {matter.sponsorName}
          </span>
        )}
        <span className="flex items-center gap-1.5 text-stone-500">
          <Calendar className="size-3.5" />
          {formatDate(matter.createdAt, "short")}
        </span>
        <span className="flex items-center gap-1.5 text-stone-500">
          <FileText className="size-3.5" />
          {matter.applications.length} application{matter.applications.length !== 1 ? "s" : ""}
        </span>
      </div>

      {/* Applications summary */}
      <section className="bg-white rounded-xl border border-stone-200 overflow-hidden">
        <div className="px-4 py-3 border-b border-stone-100 flex items-center justify-between">
          <h2 className="text-xs font-semibold text-stone-600 uppercase tracking-wide">
            Applications
          </h2>
          <span className="text-xs text-stone-400">
            {matter.applications.length} total
          </span>
        </div>
        <div className="divide-y divide-stone-100">
          {matter.applications.map((app) => {
            const appStatusConf = APP_STATUS_CONFIG[app.status];
            const isLead = !app.leadApplicationId;
            return (
              <div key={app.id} className="px-4 py-3 flex items-center gap-3">
                <div className="flex-1 min-w-0">
                  <div className="flex items-center gap-2">
                    <span className="text-sm font-medium text-stone-800">
                      {app.applicantName}
                    </span>
                    {isLead && (
                      <span className="text-[10px] px-1.5 py-0.5 rounded bg-stone-100 text-stone-500 font-medium">
                        Lead
                      </span>
                    )}
                    <Badge
                      variant={appStatusConf.variant as "warning" | "info" | "success" | "default" | "error"}
                      className="text-[10px]"
                    >
                      {appStatusConf.label}
                    </Badge>
                  </div>
                  <p className="text-xs text-stone-400 mt-0.5">
                    {app.visaRoute} · {app.reference}
                  </p>
                </div>
              </div>
            );
          })}
        </div>
      </section>

      {/* Notes */}
      {matter.notes && (
        <section className="bg-white rounded-xl border border-stone-200 overflow-hidden">
          <div className="px-4 py-3 border-b border-stone-100">
            <h2 className="text-xs font-semibold text-stone-600 uppercase tracking-wide">
              Notes
            </h2>
          </div>
          <div className="px-4 py-3">
            <p className="text-sm text-stone-700 whitespace-pre-wrap leading-relaxed">
              {matter.notes}
            </p>
          </div>
        </section>
      )}

      {/* Matter Parties */}
      <section className="bg-white rounded-xl border border-stone-200 overflow-hidden">
        <div className="px-4 py-3 border-b border-stone-100">
          <h2 className="text-xs font-semibold text-stone-600 uppercase tracking-wide">
            Parties
          </h2>
        </div>
        <div className="divide-y divide-stone-100">
          {matter.parties.map((party, idx) => (
            <div key={idx} className="px-4 py-2.5 flex items-center gap-3">
              <div className="size-7 rounded-full bg-stone-100 flex items-center justify-center shrink-0">
                {party.orgName ? (
                  <Building2 className="size-3.5 text-stone-500" />
                ) : (
                  <User className="size-3.5 text-stone-500" />
                )}
              </div>
              <div className="flex-1 min-w-0">
                <p className="text-sm text-stone-700 truncate">
                  {party.personName || party.orgName}
                </p>
                <p className="text-[11px] text-stone-400">
                  {PARTY_ROLE_LABELS[party.role]}
                </p>
              </div>
              {party.personEmail && (
                <span className="text-[11px] text-stone-400 truncate">
                  {party.personEmail}
                </span>
              )}
            </div>
          ))}
        </div>
      </section>
    </div>
  );
}

/* ─── Applications Tab ─── */

function ApplicationsTab({ matter }: { matter: Matter }) {
  return (
    <div className="space-y-4">
      <h2 className="text-sm font-semibold text-stone-700">
        Applications ({matter.applications.length})
      </h2>

      {matter.applications.map((app) => {
        const appStatusConf = APP_STATUS_CONFIG[app.status];
        const isLead = !app.leadApplicationId;
        const leadApp = app.leadApplicationId
          ? matter.applications.find((a) => a.id === app.leadApplicationId)
          : null;

        return (
          <div
            key={app.id}
            className="bg-white rounded-xl border border-stone-200 overflow-hidden"
          >
            {/* App header */}
            <div className="px-5 py-4 border-b border-stone-100">
              <div className="flex items-center gap-2 mb-1">
                <span className="text-base font-semibold text-stone-900">
                  {app.applicantName}
                </span>
                {isLead && (
                  <span className="text-[10px] px-1.5 py-0.5 rounded bg-[#0E4268]/10 text-[#0E4268] font-medium">
                    Lead Application
                  </span>
                )}
                <Badge
                  variant={appStatusConf.variant as "warning" | "info" | "success" | "default" | "error"}
                >
                  {appStatusConf.label}
                </Badge>
              </div>
              <div className="flex items-center gap-3 text-xs text-stone-400">
                <span className="font-mono">{app.reference}</span>
                <span>{app.visaRoute}</span>
                <span>
                  {app.applicationType === "initial"
                    ? "Initial Application"
                    : app.applicationType === "extension"
                      ? "Extension"
                      : app.applicationType === "switch"
                        ? "Switch"
                        : "Change of Employment"}
                </span>
                {leadApp && (
                  <span className="flex items-center gap-1 text-blue-500">
                    <Link2 className="size-3" />
                    Linked to {leadApp.applicantName} ({leadApp.reference})
                  </span>
                )}
              </div>
            </div>

            {/* Parties */}
            <div className="px-5 py-3">
              <p className="text-[11px] font-medium text-stone-400 uppercase tracking-wide mb-2">
                Parties ({app.parties.length})
              </p>
              <div className="grid grid-cols-2 gap-2">
                {app.parties.map((party, idx) => (
                  <div
                    key={idx}
                    className="flex items-center gap-2 px-3 py-2 bg-stone-50 rounded-lg"
                  >
                    <div className="size-6 rounded-full bg-stone-200 flex items-center justify-center shrink-0">
                      {party.orgName ? (
                        <Building2 className="size-3 text-stone-500" />
                      ) : (
                        <User className="size-3 text-stone-500" />
                      )}
                    </div>
                    <div className="min-w-0">
                      <p className="text-xs font-medium text-stone-700 truncate">
                        {party.personName || party.orgName}
                      </p>
                      <p className="text-[10px] text-stone-400">
                        {APP_PARTY_ROLE_LABELS[party.role]}
                        {party.relationship && (
                          <span className="ml-1">
                            ({party.relationship.replace("_", " ")})
                          </span>
                        )}
                      </p>
                    </div>
                  </div>
                ))}
              </div>
            </div>

            {/* Dates */}
            <div className="px-5 py-2.5 border-t border-stone-100 flex items-center gap-4 text-[11px] text-stone-400">
              <span className="flex items-center gap-1">
                <Calendar className="size-3" />
                Created {formatDate(app.createdAt, "short")}
              </span>
              <span className="flex items-center gap-1">
                <Clock className="size-3" />
                Updated {formatDate(app.updatedAt, "relative")}
              </span>
            </div>
          </div>
        );
      })}
    </div>
  );
}

/* ─── Properties Sidebar ─── */

function PropertiesPanel({ matter }: { matter: Matter }) {
  const statusConfig = MATTER_STATUSES[matter.status];

  const primaryApplicant = matter.parties.find((p) => p.role === "primary_applicant");
  const sponsor = matter.parties.find((p) => p.role === "sponsor");
  const legalRep = matter.parties.find((p) => p.role === "legal_representative");
  const caseworker = matter.parties.find((p) => p.role === "caseworker");
  const referringAgent = matter.parties.find((p) => p.role === "referring_agent");

  const appStats = {
    total: matter.applications.length,
    inProgress: matter.applications.filter((a) =>
      ["in-progress", "pending-docs"].includes(a.status),
    ).length,
    ready: matter.applications.filter((a) =>
      ["ready", "submitted", "approved"].includes(a.status),
    ).length,
    draft: matter.applications.filter((a) => a.status === "draft").length,
  };

  return (
    <div className="px-5 py-4 space-y-5">
      {/* Properties header */}
      <h3 className="text-xs font-semibold text-stone-500 uppercase tracking-wide">
        Properties
      </h3>

      {/* Status */}
      <PropertyRow label="Status">
        <Badge variant={statusConfig.variant as "warning" | "info" | "success" | "default"}>
          {statusConfig.label}
        </Badge>
      </PropertyRow>

      {/* Route */}
      <PropertyRow label="Route">
        <span className="text-sm text-stone-700">
          {matter.immigrationRoute}
        </span>
      </PropertyRow>

      {/* Lead */}
      {legalRep && (
        <PropertyRow label="Lead">
          <div className="flex items-center gap-1.5">
            <div className="size-5 rounded-full bg-[#0E4268] text-white text-[9px] font-medium flex items-center justify-center">
              {legalRep.personName?.split(" ").map((n) => n[0]).join("")}
            </div>
            <span className="text-sm text-stone-700">
              {legalRep.personName}
            </span>
          </div>
        </PropertyRow>
      )}

      {/* Caseworker */}
      {caseworker && (
        <PropertyRow label="Caseworker">
          <div className="flex items-center gap-1.5">
            <div className="size-5 rounded-full bg-stone-400 text-white text-[9px] font-medium flex items-center justify-center">
              {caseworker.personName?.split(" ").map((n) => n[0]).join("")}
            </div>
            <span className="text-sm text-stone-700">
              {caseworker.personName}
            </span>
          </div>
        </PropertyRow>
      )}

      <div className="border-t border-stone-100" />

      {/* Dates */}
      <PropertyRow label="Created">
        <span className="text-sm text-stone-700 flex items-center gap-1.5">
          <Calendar className="size-3.5 text-stone-400" />
          {formatDate(matter.createdAt, "long")}
        </span>
      </PropertyRow>
      <PropertyRow label="Updated">
        <span className="text-sm text-stone-700 flex items-center gap-1.5">
          <Clock className="size-3.5 text-stone-400" />
          {formatDate(matter.updatedAt, "relative")}
        </span>
      </PropertyRow>

      <div className="border-t border-stone-100" />

      {/* Key Parties */}
      <h3 className="text-xs font-semibold text-stone-500 uppercase tracking-wide">
        Key Parties
      </h3>

      {primaryApplicant && (
        <PropertyRow label="Applicant">
          <div className="flex items-center gap-1.5">
            <User className="size-3.5 text-stone-400" />
            <span className="text-sm text-stone-700">
              {primaryApplicant.personName}
            </span>
          </div>
        </PropertyRow>
      )}

      {sponsor && (
        <PropertyRow label="Sponsor">
          <div className="flex items-center gap-1.5">
            <Building2 className="size-3.5 text-stone-400" />
            <span className="text-sm text-stone-700">
              {sponsor.orgName || sponsor.personName}
            </span>
          </div>
        </PropertyRow>
      )}

      {referringAgent && (
        <PropertyRow label="Referrer">
          <div className="flex items-center gap-1.5">
            <Users className="size-3.5 text-stone-400" />
            <span className="text-sm text-stone-700">
              {referringAgent.orgName || referringAgent.personName}
            </span>
          </div>
        </PropertyRow>
      )}

      <div className="border-t border-stone-100" />

      {/* Applications summary */}
      <h3 className="text-xs font-semibold text-stone-500 uppercase tracking-wide">
        Applications
      </h3>
      <div className="space-y-1.5">
        {matter.applications.map((app) => {
          const conf = APP_STATUS_CONFIG[app.status];
          return (
            <div
              key={app.id}
              className="flex items-center gap-2 text-xs"
            >
              <span
                className={`size-2 rounded-full shrink-0 ${
                  conf.variant === "success"
                    ? "bg-emerald-400"
                    : conf.variant === "info"
                      ? "bg-blue-400"
                      : conf.variant === "warning"
                        ? "bg-amber-400"
                        : "bg-stone-300"
                }`}
              />
              <span className="text-stone-700 truncate">
                {app.applicantName}
              </span>
              <span className="text-stone-400 ml-auto shrink-0">
                {conf.label}
              </span>
            </div>
          );
        })}
      </div>
    </div>
  );
}

function PropertyRow({
  label,
  children,
}: {
  label: string;
  children: React.ReactNode;
}) {
  return (
    <div className="flex items-start justify-between gap-4">
      <span className="text-xs text-stone-400 shrink-0 pt-0.5">{label}</span>
      <div className="text-right">{children}</div>
    </div>
  );
}
