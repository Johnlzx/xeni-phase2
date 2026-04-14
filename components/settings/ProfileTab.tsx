"use client";

import { useState } from "react";
import { Check } from "lucide-react";
import { toast } from "sonner";

export function ProfileTab() {
  const [givenName, setGivenName] = useState("John");
  const [surname, setSurname] = useState("Anderson");
  const [phone, setPhone] = useState("+44 7700 900456");
  const [saved, setSaved] = useState(false);

  const handleSave = () => {
    setSaved(true);
    toast.success("Profile updated");
    setTimeout(() => setSaved(false), 2000);
  };

  return (
    <div>
      <h2 className="text-lg font-semibold text-stone-900 mb-1">Public profile</h2>
      <div className="border-b border-stone-200 mb-8" />

      <div className="space-y-6 max-w-lg">
        {/* Profile picture */}
        <div>
          <label className="block text-sm font-medium text-stone-700 mb-3">
            Profile picture
          </label>
          <div className="flex items-center gap-4">
            <div className="size-20 rounded-full bg-gradient-to-br from-blue-400 to-blue-600 flex items-center justify-center">
              <span className="text-2xl font-semibold text-white">JA</span>
            </div>
            <button className="px-4 py-2 text-sm font-medium text-stone-700 bg-white border border-stone-300 rounded-lg hover:bg-stone-50 transition-colors">
              Upload Photo
            </button>
          </div>
        </div>

        {/* Email */}
        <div>
          <label className="block text-sm font-medium text-stone-700 mb-1.5">
            Email Address
          </label>
          <input
            type="email"
            value="john.liu@cosx.co"
            disabled
            className="w-full px-3 py-2.5 text-sm text-stone-500 bg-stone-50 border border-stone-200 rounded-lg cursor-not-allowed"
          />
        </div>

        {/* Given Name */}
        <div>
          <label className="block text-sm font-medium text-stone-700 mb-1.5">
            Given Name
          </label>
          <input
            type="text"
            value={givenName}
            onChange={(e) => setGivenName(e.target.value)}
            className="w-full px-3 py-2.5 text-sm text-stone-900 bg-white border border-stone-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-[#0E4268]/20 focus:border-[#0E4268] transition-colors"
          />
        </div>

        {/* Surname */}
        <div>
          <label className="block text-sm font-medium text-stone-700 mb-1.5">
            Surname
          </label>
          <input
            type="text"
            value={surname}
            onChange={(e) => setSurname(e.target.value)}
            className="w-full px-3 py-2.5 text-sm text-stone-900 bg-white border border-stone-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-[#0E4268]/20 focus:border-[#0E4268] transition-colors"
          />
        </div>

        {/* Phone */}
        <div>
          <label className="block text-sm font-medium text-stone-700 mb-1.5">
            Phone Number
          </label>
          <input
            type="tel"
            value={phone}
            onChange={(e) => setPhone(e.target.value)}
            className="w-full px-3 py-2.5 text-sm text-stone-900 bg-white border border-stone-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-[#0E4268]/20 focus:border-[#0E4268] transition-colors"
          />
        </div>

        {/* Save */}
        <button
          onClick={handleSave}
          className="flex items-center gap-2 px-5 py-2.5 text-sm font-medium text-white bg-[#0E4268] rounded-lg hover:bg-[#0a3555] transition-colors"
        >
          {saved && <Check size={14} />}
          {saved ? "Saved" : "Save"}
        </button>
      </div>
    </div>
  );
}
