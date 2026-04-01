"use client";

import { useState, useEffect, useRef } from "react";
import Link from "next/link";
import { Pencil, Check } from "lucide-react";

const EditableCaseName = ({
  name,
  onSave,
}: {
  name: string;
  onSave: (newName: string) => void;
}) => {
  const [isEditing, setIsEditing] = useState(false);
  const [editValue, setEditValue] = useState(name);
  const inputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (isEditing && inputRef.current) {
      inputRef.current.focus();
      inputRef.current.select();
    }
  }, [isEditing]);

  const handleSave = () => {
    if (editValue.trim() && editValue !== name) {
      onSave(editValue.trim());
    } else {
      setEditValue(name);
    }
    setIsEditing(false);
  };

  const handleKeyDown = (e: React.KeyboardEvent) => {
    if (e.key === "Enter") {
      handleSave();
    } else if (e.key === "Escape") {
      setEditValue(name);
      setIsEditing(false);
    }
  };

  if (isEditing) {
    return (
      <div className="flex items-center gap-1">
        <input
          ref={inputRef}
          type="text"
          value={editValue}
          onChange={(e) => setEditValue(e.target.value)}
          onBlur={handleSave}
          onKeyDown={handleKeyDown}
          className="text-sm font-medium text-stone-800 bg-white border border-stone-300 rounded px-2 py-0.5 outline-none focus:border-[#0E4268] focus:ring-1 focus:ring-[#0E4268]/20 min-w-[120px]"
        />
        <button
          onClick={handleSave}
          className="p-1 text-stone-500 hover:text-stone-700 hover:bg-stone-100 rounded transition-colors"
          aria-label="Save name"
        >
          <Check size={14} />
        </button>
      </div>
    );
  }

  return (
    <button
      onClick={() => setIsEditing(true)}
      className="group flex items-center gap-1.5 text-sm font-medium text-stone-800 hover:text-[#0E4268] px-1 py-0.5 -mx-1 rounded hover:bg-stone-50 transition-colors"
      title="Click to rename"
    >
      <span>{name}</span>
      <Pencil
        size={12}
        className="text-stone-400 opacity-0 group-hover:opacity-100 transition-opacity"
      />
    </button>
  );
};

export function CaseDetailContentHeader() {
  const [caseName, setCaseName] = useState("New Case");

  return (
    <div className="h-12 bg-white border-b border-stone-200 px-6 flex items-center gap-3">
      <Link
        href="/cases"
        className="text-sm text-stone-500 hover:text-stone-700 transition-colors"
      >
        All cases
      </Link>
      <span className="text-stone-300">/</span>
      <EditableCaseName name={caseName} onSave={setCaseName} />
    </div>
  );
}
