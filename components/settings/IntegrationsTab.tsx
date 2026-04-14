"use client";

import { useState } from "react";
import { Check, ExternalLink, X, Mail } from "lucide-react";
import { cn } from "@/lib/utils";
import { toast } from "sonner";

// Gmail SVG icon (official colors)
function GmailIcon({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 24 24" className={className} fill="none">
      <path d="M22 6L12 13L2 6V4L12 11L22 4V6Z" fill="#EA4335" />
      <path d="M2 6L2 18H6V9.5L12 14L18 9.5V18H22V6L12 13L2 6Z" fill="#FBBC04" />
      <path d="M2 6V18H6V9.5L12 14" fill="#34A853" />
      <path d="M22 6V18H18V9.5L12 14" fill="#4285F4" />
      <path d="M2 6L12 13L22 6" fill="none" stroke="#EA4335" strokeWidth="0" />
    </svg>
  );
}

interface GmailConnection {
  email: string;
  connectedAt: string;
}

export function IntegrationsTab() {
  const [gmail, setGmail] = useState<GmailConnection | null>(null);
  const [isConnecting, setIsConnecting] = useState(false);
  const [showDisconnectConfirm, setShowDisconnectConfirm] = useState(false);

  const handleConnect = async () => {
    setIsConnecting(true);
    // Simulate OAuth flow delay
    await new Promise((r) => setTimeout(r, 1800));
    setGmail({
      email: "john.liu@cosx.co",
      connectedAt: new Date().toLocaleDateString("en-GB", {
        day: "numeric",
        month: "short",
        year: "numeric",
      }),
    });
    setIsConnecting(false);
    toast.success("Gmail connected", {
      description: "You can now send emails directly from Xeni.",
    });
  };

  const handleDisconnect = () => {
    setGmail(null);
    setShowDisconnectConfirm(false);
    toast.success("Gmail disconnected");
  };

  return (
    <div>
      <h2 className="text-lg font-semibold text-stone-900 mb-1">Integrations</h2>
      <p className="text-sm text-stone-500 mb-1">
        Connect external services to extend what Xeni can do.
      </p>
      <div className="border-b border-stone-200 mb-8" />

      {/* Gmail integration card */}
      <div className="max-w-lg">
        <div
          className={cn(
            "rounded-xl border overflow-hidden transition-colors",
            gmail ? "border-emerald-200 bg-emerald-50/30" : "border-stone-200 bg-white",
          )}
        >
          {/* Card header */}
          <div className="flex items-center gap-3 px-5 py-4 border-b border-stone-100">
            <div className="size-10 rounded-lg bg-white border border-stone-200 flex items-center justify-center shrink-0 shadow-sm">
              <GmailIcon className="size-5" />
            </div>
            <div className="flex-1 min-w-0">
              <div className="text-sm font-semibold text-stone-900">Gmail</div>
              <div className="text-xs text-stone-500">Google Workspace</div>
            </div>
            {gmail && (
              <span className="flex items-center gap-1 px-2 py-1 text-[11px] font-medium text-emerald-700 bg-emerald-100 rounded-full">
                <Check size={12} strokeWidth={2.5} />
                Connected
              </span>
            )}
          </div>

          {/* Card body */}
          <div className="px-5 py-4">
            {gmail ? (
              /* Connected state */
              <div className="space-y-3">
                <div className="flex items-center gap-2">
                  <Mail size={14} className="text-stone-400" />
                  <span className="text-sm text-stone-700">{gmail.email}</span>
                </div>
                <p className="text-xs text-stone-400">
                  Connected {gmail.connectedAt}
                </p>
                <div className="pt-1">
                  {showDisconnectConfirm ? (
                    <div className="flex items-center gap-2">
                      <span className="text-xs text-stone-500">Remove this connection?</span>
                      <button
                        onClick={handleDisconnect}
                        className="px-3 py-1.5 text-xs font-medium text-red-600 bg-red-50 border border-red-200 rounded-md hover:bg-red-100 transition-colors"
                      >
                        Confirm
                      </button>
                      <button
                        onClick={() => setShowDisconnectConfirm(false)}
                        className="px-3 py-1.5 text-xs text-stone-500 hover:bg-stone-100 rounded-md transition-colors"
                      >
                        Cancel
                      </button>
                    </div>
                  ) : (
                    <button
                      onClick={() => setShowDisconnectConfirm(true)}
                      className="text-xs text-stone-500 hover:text-red-600 transition-colors"
                    >
                      Disconnect
                    </button>
                  )}
                </div>
              </div>
            ) : (
              /* Disconnected state */
              <div className="space-y-4">
                <p className="text-sm text-stone-600 leading-relaxed">
                  Connect your Gmail account to send document requests and client communications directly from Xeni. Emails are sent on your behalf with your signature.
                </p>

                <div className="flex items-start gap-2 px-3 py-2.5 rounded-lg bg-stone-50 border border-stone-100">
                  <Mail size={14} className="text-stone-400 mt-0.5 shrink-0" />
                  <div className="text-xs text-stone-500 leading-relaxed">
                    Xeni requests <span className="font-medium text-stone-600">send-only</span> access. We never read or store your emails.
                  </div>
                </div>

                <button
                  onClick={handleConnect}
                  disabled={isConnecting}
                  className={cn(
                    "flex items-center gap-2 px-4 py-2.5 text-sm font-medium rounded-lg transition-all",
                    isConnecting
                      ? "bg-stone-100 text-stone-400 cursor-wait"
                      : "bg-[#0E4268] text-white hover:bg-[#0a3555]",
                  )}
                >
                  {isConnecting ? (
                    <>
                      <div className="size-4 border-2 border-stone-300 border-t-stone-500 rounded-full animate-spin" />
                      Connecting...
                    </>
                  ) : (
                    <>
                      <GmailIcon className="size-4" />
                      Connect Gmail
                      <ExternalLink size={13} className="text-white/60" />
                    </>
                  )}
                </button>
              </div>
            )}
          </div>
        </div>

        {/* Future integrations hint */}
        <p className="text-xs text-stone-400 mt-6">
          More integrations coming soon — Outlook, Slack, and document signing services.
        </p>
      </div>
    </div>
  );
}
