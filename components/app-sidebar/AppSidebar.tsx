"use client";

import { useState } from "react";
import Image from "next/image";
import Link from "next/link";
import { usePathname } from "next/navigation";
import {
  Briefcase,
  Inbox,
  Layers,
  Eye,
  FileText,
  ScrollText,
  PanelLeftClose,
  PanelLeftOpen,
} from "lucide-react";
import {
  Sidebar,
  SidebarContent,
  SidebarFooter,
  SidebarGroup,
  SidebarGroupContent,
  SidebarGroupLabel,
  SidebarHeader,
  SidebarMenu,
  SidebarMenuBadge,
  SidebarMenuButton,
  SidebarMenuItem,
  SidebarSeparator,
  useSidebar,
} from "@/components/ui/sidebar";
import {
  useCaseDetailStore,
  useDocumentGroups,
} from "@/store/case-detail-store";
import { useIntakeStore } from "@/store/intake-store";
import { useMatterStore } from "@/store/matter-store";

function SidebarHeaderContent() {
  const { state, toggleSidebar } = useSidebar();
  const isExpanded = state === "expanded";
  const [hovered, setHovered] = useState(false);

  if (isExpanded) {
    return (
      <div className="flex items-center justify-between w-full">
        <Link
          href="/cases"
          className="hover:opacity-80 transition-opacity"
          aria-label="Xeni home"
        >
          <Image
            src="/brand.png"
            alt="XENI"
            width={80}
            height={22}
            className="h-[22px] w-auto"
            priority
          />
        </Link>
        <button
          onClick={toggleSidebar}
          className="p-1 rounded-md text-stone-400 hover:text-stone-600 hover:bg-stone-100 transition-colors"
          aria-label="Collapse sidebar"
        >
          <PanelLeftClose size={18} />
        </button>
      </div>
    );
  }

  // Collapsed state: show small logo, on hover show expand icon
  return (
    <div
      className="flex items-center justify-center w-full"
      onMouseEnter={() => setHovered(true)}
      onMouseLeave={() => setHovered(false)}
    >
      {hovered ? (
        <button
          onClick={toggleSidebar}
          className="p-1 rounded-md text-stone-400 hover:text-stone-600 transition-colors"
          aria-label="Expand sidebar"
        >
          <PanelLeftOpen size={20} />
        </button>
      ) : (
        <Link
          href="/cases"
          className="hover:opacity-80 transition-opacity"
          aria-label="Xeni home"
        >
          <Image
            src="/logo.png"
            alt="X"
            width={24}
            height={26}
            className="h-[26px] w-auto"
            priority
          />
        </Link>
      )}
    </div>
  );
}

export function AppSidebar() {
  const pathname = usePathname();

  const isCasesPage = pathname === "/cases";
  const isCaseDetail = /^\/cases\/[^/]+$/.test(pathname);
  const isIntakePage = pathname === "/intake" || pathname.startsWith("/intake/");
  const isMattersPage = pathname === "/matters" || pathname.startsWith("/matters/");

  const intakePendingCount = useIntakeStore((s) =>
    s.intakes.filter((i) => i.status === "pending").length,
  );
  const matterActiveCount = useMatterStore((s) =>
    s.matters.filter((m) => m.status === "open" || m.status === "in-progress").length,
  );

  return (
    <Sidebar collapsible="icon">
      <SidebarHeader className="px-4 py-5">
        <SidebarHeaderContent />
      </SidebarHeader>

      <SidebarContent>
        {/* Main Navigation */}
        <SidebarGroup>
          <SidebarGroupContent>
            <SidebarMenu>
              <SidebarMenuItem>
                <SidebarMenuButton
                  asChild
                  isActive={isIntakePage}
                  tooltip="Intake Queue"
                >
                  <Link href="/intake">
                    <Inbox className="size-4" />
                    <span>Intake Queue</span>
                  </Link>
                </SidebarMenuButton>
                {intakePendingCount > 0 && (
                  <SidebarMenuBadge className="bg-amber-500 text-white text-[10px] font-bold min-w-[18px] h-[18px] rounded-full">
                    {intakePendingCount}
                  </SidebarMenuBadge>
                )}
              </SidebarMenuItem>

              <SidebarMenuItem>
                <SidebarMenuButton
                  asChild
                  isActive={isMattersPage}
                  tooltip="Matters"
                >
                  <Link href="/matters">
                    <Layers className="size-4" />
                    <span>Matters</span>
                  </Link>
                </SidebarMenuButton>
                {matterActiveCount > 0 && (
                  <SidebarMenuBadge className="bg-blue-500 text-white text-[10px] font-bold min-w-[18px] h-[18px] rounded-full">
                    {matterActiveCount}
                  </SidebarMenuBadge>
                )}
              </SidebarMenuItem>

              <SidebarMenuItem>
                <SidebarMenuButton
                  asChild
                  isActive={isCasesPage || isCaseDetail}
                  tooltip="Cases"
                >
                  <Link href="/cases">
                    <Briefcase className="size-4" />
                    <span>Cases</span>
                  </Link>
                </SidebarMenuButton>
              </SidebarMenuItem>
            </SidebarMenu>
          </SidebarGroupContent>
        </SidebarGroup>

        {/* Case Detail Sub-Navigation */}
        {isCaseDetail && (
          <>
            <SidebarSeparator />
            <CaseNavGroup />
          </>
        )}
      </SidebarContent>

      <SidebarFooter className="p-3">
        <button
          className="size-8 rounded-full bg-[#0E4268] text-white text-sm font-medium flex items-center justify-center shrink-0"
          aria-label="User menu"
        >
          JD
        </button>
      </SidebarFooter>
    </Sidebar>
  );
}

function CaseNavGroup() {
  const activeNav = useCaseDetailStore((s) => s.activeNav);
  const setActiveNav = useCaseDetailStore((s) => s.setActiveNav);
  const documentGroups = useDocumentGroups();

  const pendingReviewCount = documentGroups.filter(
    (g) =>
      g.id !== "unclassified" && g.status === "pending" && g.files.length > 0,
  ).length;

  return (
    <SidebarGroup>
      <SidebarGroupLabel>Case</SidebarGroupLabel>
      <SidebarGroupContent>
        <SidebarMenu>
          <SidebarMenuItem>
            <SidebarMenuButton
              isActive={activeNav === "overview"}
              onClick={() => setActiveNav("overview")}
              tooltip="Overview"
            >
              <Eye className="size-4" />
              <span>Overview</span>
            </SidebarMenuButton>
          </SidebarMenuItem>

          <SidebarMenuItem>
            <SidebarMenuButton
              isActive={activeNav === "documents"}
              onClick={() => setActiveNav("documents")}
              tooltip="Documents"
            >
              <FileText className="size-4" />
              <span>Documents</span>
            </SidebarMenuButton>
            {pendingReviewCount > 0 && (
              <SidebarMenuBadge className="bg-amber-500 text-white text-[10px] font-bold min-w-[18px] h-[18px] rounded-full">
                {pendingReviewCount}
              </SidebarMenuBadge>
            )}
          </SidebarMenuItem>

          <SidebarMenuItem>
            <SidebarMenuButton
              isActive={activeNav === "application"}
              onClick={() => setActiveNav("application")}
              tooltip="Application"
            >
              <ScrollText className="size-4" />
              <span>Application</span>
            </SidebarMenuButton>
          </SidebarMenuItem>
        </SidebarMenu>
      </SidebarGroupContent>
    </SidebarGroup>
  );
}
