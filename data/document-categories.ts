export interface DocumentCategorySuggestion {
  name: string;
  group: string;
}

export const DOCUMENT_CATEGORY_SUGGESTIONS: DocumentCategorySuggestion[] = [
  // Personal
  { name: "Passport", group: "Personal" },
  { name: "Identity Documents", group: "Personal" },
  { name: "Relationship Evidence", group: "Personal" },
  { name: "Birth & Name Records", group: "Personal" },

  // Financial & Employment
  { name: "Bank Statements", group: "Financial & Employment" },
  { name: "Tax Evidence", group: "Financial & Employment" },
  { name: "Payslips", group: "Financial & Employment" },
  { name: "Employment Evidence", group: "Financial & Employment" },
  { name: "Sponsorship Documents", group: "Financial & Employment" },
  { name: "Business & Investment", group: "Financial & Employment" },
  { name: "Maintenance Funds", group: "Financial & Employment" },

  // Qualifications & Skills
  { name: "Education Credentials", group: "Qualifications & Skills" },
  { name: "English Language", group: "Qualifications & Skills" },
  { name: "Professional Qualifications", group: "Qualifications & Skills" },

  // Supporting
  { name: "Housing Evidence", group: "Supporting" },
  { name: "Medical Evidence", group: "Supporting" },
  { name: "Travel History", group: "Supporting" },
  { name: "Police & Character", group: "Supporting" },
  { name: "Legal Correspondence", group: "Supporting" },
  { name: "Cover Letter", group: "Supporting" },
  { name: "Supporting Statement", group: "Supporting" },
  { name: "Case Notes", group: "Supporting" },
  { name: "Email Correspondence", group: "Supporting" },
  { name: "Other Documents", group: "Supporting" },
];

// Get unique group names in order
export const DOCUMENT_CATEGORY_GROUPS = [
  "Personal",
  "Financial & Employment",
  "Qualifications & Skills",
  "Supporting",
];

// Build a lookup once at module load: category name → category group
// (e.g., "Passport" → "Personal", "Bank Statements" → "Financial & Employment").
const CATEGORY_TO_GROUP: Record<string, string> = Object.fromEntries(
  DOCUMENT_CATEGORY_SUGGESTIONS.map((s) => [s.name, s.group]),
);

// "Other" is a catch-all shown only when at least one unmatched custom
// category exists (e.g., a paralegal renamed a group or created something
// not in the suggestion list).
export const OTHER_CATEGORY_GROUP = "Other" as const;

// Map a DocumentGroup.tag (raw category name) to its parent category group.
// Falls back to OTHER_CATEGORY_GROUP if the tag isn't a known suggestion.
export function getCategoryGroupForTag(tag: string): string {
  return CATEGORY_TO_GROUP[tag] ?? OTHER_CATEGORY_GROUP;
}

// The ordered list of category groups shown in the accordion.
// "Other" is conditionally rendered only when there are unmatched groups.
export const CATEGORY_GROUP_ORDER: readonly string[] = [
  ...DOCUMENT_CATEGORY_GROUPS,
  OTHER_CATEGORY_GROUP,
];
