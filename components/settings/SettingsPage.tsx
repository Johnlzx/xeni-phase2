"use client";

import { useState } from "react";
import Link from "next/link";
import {
  User,
  Users,
  Shield,
  Puzzle,
} from "lucide-react";
import { cn } from "@/lib/utils";
import { XeniLogo } from "@/components/case-detail/XeniLogo";
import { ProfileTab } from "./ProfileTab";
import { IntegrationsTab } from "./IntegrationsTab";

type SettingsTab = "profile" | "team" | "security" | "integrations";

const TABS: { id: SettingsTab; label: string; icon: typeof User }[] = [
  { id: "profile", label: "Profile", icon: User },
  { id: "team", label: "Team", icon: Users },
  { id: "security", label: "Security", icon: Shield },
  { id: "integrations", label: "Integrations", icon: Puzzle },
];

function PlaceholderTab({ title }: { title: string }) {
  return (
    <div>
      <h2 className="text-lg font-semibold text-stone-900 mb-1">{title}</h2>
      <div className="border-b border-stone-200 mb-8" />
      <div className="flex flex-col items-center justify-center py-20 text-center">
        <div className="size-12 rounded-xl bg-stone-100 flex items-center justify-center mb-3">
          <Shield className="size-5 text-stone-400" />
        </div>
        <p className="text-sm text-stone-500">This section is under development.</p>
      </div>
    </div>
  );
}

export function SettingsPage() {
  const [activeTab, setActiveTab] = useState<SettingsTab>("profile");

  return (
    <div className="min-h-[100dvh] bg-[#FAFAFA]">
      {/* Header */}
      <header className="h-14 bg-white border-b border-stone-200 px-6 flex items-center justify-between sticky top-0 z-40">
        <Link
          href="/matters"
          className="hover:opacity-80 transition-opacity"
          aria-label="Back to matters"
        >
          <XeniLogo size="md" />
        </Link>
        <div className="flex items-center gap-3">
          <span className="text-sm text-stone-500">
            Hello, <span className="font-semibold text-stone-800">John Anderson</span>
          </span>
          <div className="size-8 rounded-full bg-[#0E4268] text-white font-medium flex items-center justify-center text-sm">
            JA
          </div>
        </div>
      </header>

      {/* Title */}
      <div className="px-8 pt-6 pb-4">
        <h1 className="text-2xl font-semibold text-stone-900 tracking-tight">Settings</h1>
      </div>

      <div className="border-b border-stone-200" />

      {/* Content: sidebar + panel */}
      <div className="max-w-5xl mx-auto px-8 py-8 flex gap-10">
        {/* Sidebar nav */}
        <nav className="w-48 shrink-0 space-y-1">
          {TABS.map((tab) => {
            const isActive = activeTab === tab.id;
            return (
              <button
                key={tab.id}
                onClick={() => setActiveTab(tab.id)}
                className={cn(
                  "w-full flex items-center gap-2.5 px-3 py-2 rounded-lg text-left text-sm transition-colors",
                  isActive
                    ? "bg-stone-100 text-stone-900 font-medium border-l-2 border-[#0E4268] -ml-px"
                    : "text-stone-600 hover:bg-stone-50 hover:text-stone-800",
                )}
              >
                <tab.icon size={16} className={isActive ? "text-[#0E4268]" : "text-stone-400"} />
                {tab.label}
              </button>
            );
          })}
        </nav>

        {/* Tab content */}
        <div className="flex-1 min-w-0">
          {activeTab === "profile" && <ProfileTab />}
          {activeTab === "team" && <PlaceholderTab title="Team" />}
          {activeTab === "security" && <PlaceholderTab title="Security" />}
          {activeTab === "integrations" && <IntegrationsTab />}
        </div>
      </div>
    </div>
  );
}
