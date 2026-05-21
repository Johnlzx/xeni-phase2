"use client";

import React, { useState, useRef, useEffect, useCallback, useMemo } from "react";
import { useDrag, useDrop } from "react-dnd";
import { motion, AnimatePresence } from "motion/react";
import { cn } from "@/lib/utils";
import { toast } from "sonner";
import {
  X,
  Check,
  ChevronDown,
  FileStack,
  Grid3X3,
  Eye,
  Download,
  FilePlus,
  ChevronLeft,
  ChevronRight,
  FolderInput,
  Trash2,
  RotateCcw,
  Copy,
  MoreVertical,
} from "lucide-react";
import { useCaseDetailStore, useGroupChecklistBindings, bindingsToSectionIds } from "@/store/case-detail-store";
import type { DocumentFile, DocumentGroup } from "@/types/case-detail";
import { DeleteDocumentConfirmDialog } from "./DeleteDocumentConfirmDialog";
import { ReferencedDocWarningDialog } from "./ReferencedDocWarningDialog";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
  DropdownMenuSeparator,
} from "@/components/ui/dropdown-menu";
import { DocumentPreviewContent } from "./DocumentPreviewContent";

const ItemTypes = {
  PAGE: "page",
};

const NEW_DOCUMENT_TARGET_ID = "__new_logical_document__";

type PageDragItem = {
  id: string;
  pageIndex: number;
  groupId: string;
  selectedIds?: string[];
};

type SelectionModifiers = {
  shiftKey: boolean;
  metaKey: boolean;
  ctrlKey: boolean;
};

type MarqueeState = {
  surface: "preview" | "grid";
  startX: number;
  startY: number;
  currentX: number;
  currentY: number;
  mode: "replace" | "add";
};

// ============================================================================
// SIDEBAR THUMBNAIL (draggable)
// ============================================================================
const SidebarThumbnail = ({
  page,
  pageIndex,
  selectionIndex,
  groupId,
  isActive,
  isSelected,
  onClick,
  onSelect,
  selectedPageIds,
  selectedFileIdsInOrder,
  registerThumbnail,
  previewVariant = "default",
}: {
  page: DocumentFile;
  pageIndex: number;
  selectionIndex: number;
  groupId: string;
  isActive: boolean;
  isSelected: boolean;
  onClick: () => void;
  onSelect: (
    pageId: string,
    pageIndex: number,
    modifiers: SelectionModifiers,
  ) => void;
  selectedPageIds: Set<string>;
  selectedFileIdsInOrder: string[];
  registerThumbnail: (pageId: string, node: HTMLDivElement | null) => void;
  previewVariant?: "default" | "email";
}) => {
  const ref = useRef<HTMLDivElement>(null);
  const reorderFileInGroup = useCaseDetailStore(
    (state) => state.reorderFileInGroup,
  );
  const clearFileNewStatus = useCaseDetailStore(
    (state) => state.clearFileNewStatus,
  );

  useEffect(() => {
    registerThumbnail(page.id, ref.current);
    return () => registerThumbnail(page.id, null);
  }, [page.id, registerThumbnail]);

  // Clear new status when clicked
  const handleClick = (e: React.MouseEvent) => {
    if (page.isNew) {
      clearFileNewStatus(page.id);
    }
    onSelect(page.id, selectionIndex, {
      shiftKey: e.shiftKey,
      metaKey: e.metaKey,
      ctrlKey: e.ctrlKey,
    });
    onClick();
  };

  const [{ isDragging }, drag] = useDrag({
    type: ItemTypes.PAGE,
    item: (): PageDragItem => ({
      id: page.id,
      pageIndex,
      groupId,
      selectedIds: selectedPageIds.has(page.id)
        ? selectedFileIdsInOrder
        : [page.id],
    }),
    collect: (monitor) => ({ isDragging: monitor.isDragging() }),
  });

  const [{ isOver }, drop] = useDrop<
    PageDragItem,
    void,
    { isOver: boolean }
  >(
    () => ({
      accept: ItemTypes.PAGE,
      hover: (item) => {
        if (!ref.current) return;
        if (item.id === page.id) return;
        if (item.groupId !== groupId) return;
        if (item.pageIndex === pageIndex) return;

        reorderFileInGroup(groupId, item.pageIndex, pageIndex);
        item.pageIndex = pageIndex;
      },
      collect: (monitor) => ({ isOver: monitor.isOver({ shallow: true }) }),
    }),
    [page.id, pageIndex, groupId, reorderFileInGroup],
  );

  drag(drop(ref));

  // Show removed pages with visual indicator
  if (page.isRemoved) {
    return (
      <div className="group relative select-none opacity-40">
        <div className="w-full aspect-[1/1.414] rounded border border-dashed border-stone-300 overflow-hidden bg-stone-100">
          <div className="h-full flex flex-col">
            <div className="flex-1 p-2 relative">
              <DocumentPreviewContent size="sm" variant={previewVariant} />
              {/* Diagonal line indicator */}
              <div className="absolute inset-0 flex items-center justify-center pointer-events-none">
                <div
                  className="w-full h-px bg-stone-400 rotate-45 origin-center"
                  style={{ width: "140%" }}
                />
              </div>
            </div>
            <div className="px-1.5 py-1 bg-stone-200 border-t border-stone-200 flex items-center justify-center">
              <span className="text-[9px] font-medium text-stone-400 tabular-nums line-through">
                {pageIndex + 1}
              </span>
            </div>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div
      ref={ref}
      data-selectable-thumbnail
      onClick={handleClick}
      className={cn(
        "group relative cursor-pointer select-none",
        isDragging && "opacity-50",
      )}
    >
      {/* New page indicator - small blue dot */}
      {page.isNew && (
        <div className="absolute top-1 right-1 z-10">
          <div className="size-1.5 rounded-full bg-blue-500" />
        </div>
      )}

      <div
        className={cn(
        "w-full aspect-[1/1.414] rounded border overflow-hidden shadow-sm transition-all bg-white",
        isOver && "border-[#0E4268] ring-2 ring-[#0E4268]/20",
        isActive && "border-[#0E4268] ring-2 ring-[#0E4268]/20",
        isSelected && !isActive && "border-[#0E4268] ring-2 ring-[#0E4268]/30",
        !isOver &&
          !isActive &&
          !isSelected &&
          "border-stone-200 hover:border-stone-300 hover:shadow-md",
      )}
    >
        <div className="h-full flex flex-col">
          <div className="flex-1 p-2">
            <DocumentPreviewContent size="sm" variant={previewVariant} />
          </div>

          <div className="px-1.5 py-1 bg-stone-50 border-t border-stone-100 flex items-center justify-center">
            <span className="text-[9px] font-medium text-stone-500 tabular-nums">
              {pageIndex + 1}
            </span>
          </div>
        </div>
      </div>
    </div>
  );
};

// ============================================================================
// GRID MODE THUMBNAIL (for tiled view) - with selection support
// ============================================================================
const GridThumbnail = ({
  page,
  pageIndex,
  selectionIndex,
  groupId,
  isSelected,
  onSelect,
  selectedPageIds,
  selectedFileIdsInOrder,
  registerThumbnail,
  previewVariant = "default",
}: {
  page: DocumentFile;
  pageIndex: number;
  selectionIndex: number;
  groupId: string;
  isSelected: boolean;
  onSelect: (
    pageId: string,
    pageIndex: number,
    modifiers: SelectionModifiers,
  ) => void;
  selectedPageIds: Set<string>;
  selectedFileIdsInOrder: string[];
  registerThumbnail: (pageId: string, node: HTMLDivElement | null) => void;
  previewVariant?: "default" | "email";
}) => {
  const ref = useRef<HTMLDivElement>(null);
  const reorderFileInGroup = useCaseDetailStore(
    (state) => state.reorderFileInGroup,
  );
  const clearFileNewStatus = useCaseDetailStore(
    (state) => state.clearFileNewStatus,
  );

  useEffect(() => {
    registerThumbnail(page.id, ref.current);
    return () => registerThumbnail(page.id, null);
  }, [page.id, registerThumbnail]);

  // Clear new status when selected
  const handleSelect = (
    pageId: string,
    modifiers: SelectionModifiers,
  ) => {
    if (page.isNew) {
      clearFileNewStatus(page.id);
    }
    onSelect(pageId, selectionIndex, modifiers);
  };

  const [{ isDragging }, drag] = useDrag({
    type: ItemTypes.PAGE,
    item: (): PageDragItem => ({
      id: page.id,
      pageIndex,
      groupId,
      selectedIds: selectedPageIds.has(page.id)
        ? selectedFileIdsInOrder
        : [page.id],
    }),
    collect: (monitor) => ({ isDragging: monitor.isDragging() }),
  });

  const [{ isOver }, drop] = useDrop<
    PageDragItem,
    void,
    { isOver: boolean }
  >(
    () => ({
      accept: ItemTypes.PAGE,
      hover: (item) => {
        if (!ref.current) return;
        if (item.id === page.id) return;
        if (item.groupId !== groupId) return;
        if (item.pageIndex === pageIndex) return;

        reorderFileInGroup(groupId, item.pageIndex, pageIndex);
        item.pageIndex = pageIndex;
      },
      collect: (monitor) => ({ isOver: monitor.isOver({ shallow: true }) }),
    }),
    [page.id, pageIndex, groupId, reorderFileInGroup],
  );

  drag(drop(ref));

  // Show removed pages with visual indicator
  if (page.isRemoved) {
    return (
      <div className="group relative select-none opacity-40">
        <div className="w-full aspect-[1/1.414] rounded border border-dashed border-stone-300 overflow-hidden bg-stone-100">
          <div className="h-full flex flex-col">
            <div className="flex-1 p-3 relative">
              <DocumentPreviewContent size="md" variant={previewVariant} />
              {/* Diagonal line indicator */}
              <div className="absolute inset-0 flex items-center justify-center pointer-events-none">
                <div
                  className="w-full h-px bg-stone-400 rotate-45 origin-center"
                  style={{ width: "140%" }}
                />
              </div>
            </div>
            <div className="px-2 py-1.5 bg-stone-200 border-t border-stone-200 flex items-center justify-center">
              <span className="text-[10px] font-medium text-stone-400 tabular-nums line-through">
                {pageIndex + 1}
              </span>
            </div>
          </div>
        </div>
      </div>
    );
  }

  const handleSelectClick = (e: React.MouseEvent) => {
    e.stopPropagation();
    handleSelect(page.id, {
      shiftKey: e.shiftKey,
      metaKey: e.metaKey,
      ctrlKey: e.ctrlKey,
    });
  };

  const handleThumbnailClick = (e: React.MouseEvent) => {
    handleSelect(page.id, {
      shiftKey: e.shiftKey,
      metaKey: e.metaKey,
      ctrlKey: e.ctrlKey,
    });
  };

  return (
    <div
      ref={ref}
      data-selectable-thumbnail
      onClick={handleThumbnailClick}
      className={cn(
        "group relative cursor-grab active:cursor-grabbing select-none",
        isDragging && "opacity-50",
      )}
    >
      {/* New page indicator - small blue dot */}
      {page.isNew && (
        <div className="absolute top-1 right-1 z-10">
          <div className="size-1.5 rounded-full bg-blue-500" />
        </div>
      )}

      <div
        className={cn(
          "w-full aspect-[1/1.414] rounded border overflow-hidden shadow-sm transition-all hover:shadow-md bg-white",
          isOver && "border-[#0E4268] ring-2 ring-[#0E4268]/20",
          isSelected && "border-[#0E4268] ring-2 ring-[#0E4268]/30",
          !isOver && !isSelected && "border-stone-200 hover:border-stone-300",
        )}
      >
        <div className="h-full flex flex-col">
          {/* Selection checkbox area - top left */}
          <button
            onClick={handleSelectClick}
            className={cn(
              "absolute top-1.5 left-1.5 z-10 size-5 rounded border-2 flex items-center justify-center transition-all",
              isSelected
                ? "bg-[#0E4268] border-[#0E4268] text-white"
                : "bg-white/90 border-stone-300 text-transparent hover:border-stone-400 group-hover:opacity-100 opacity-0",
            )}
            aria-label={isSelected ? "Deselect page" : "Select page"}
          >
            {isSelected && <Check size={12} strokeWidth={3} />}
          </button>

          <div className="flex-1 p-3">
            <DocumentPreviewContent size="md" variant={previewVariant} />
          </div>

          <div className="px-2 py-1.5 bg-stone-50 border-t border-stone-100 flex items-center justify-center">
            <span className="text-[10px] font-medium text-stone-500 tabular-nums">
              {pageIndex + 1}
            </span>
          </div>
        </div>
      </div>
    </div>
  );
};

// ============================================================================
// LOGICAL DOCUMENT DROP TARGETS
// ============================================================================
const LogicalDocumentDropTarget = ({
  group,
  isCreateNew = false,
  onDrop,
}: {
  group?: DocumentGroup;
  isCreateNew?: boolean;
  onDrop: (
    targetGroupId: string,
    targetGroupTitle: string,
    draggedFileId: string,
    selectedIds: string[] | undefined,
  ) => void;
}) => {
  const ref = useRef<HTMLDivElement>(null);

  const [{ isOver }, drop] = useDrop<
    PageDragItem,
    void,
    { isOver: boolean }
  >(
    () => ({
      accept: ItemTypes.PAGE,
      drop: (item) => {
        onDrop(
          isCreateNew ? NEW_DOCUMENT_TARGET_ID : group!.id,
          isCreateNew ? "New logical document" : group!.title,
          item.id,
          item.selectedIds,
        );
      },
      collect: (monitor) => ({ isOver: monitor.isOver({ shallow: true }) }),
    }),
    [group, isCreateNew, onDrop],
  );

  drop(ref);

  const activeFiles = group?.files.filter((f) => !f.isRemoved) ?? [];
  const displayType = group
    ? group.tag
        .split("-")
        .map((word) => word.toUpperCase())
        .join(" ")
    : "NEW";

  return (
    <div
      ref={ref}
      className={cn(
        "px-2.5 py-2 rounded-lg border transition-all cursor-default",
        isOver
          ? "border-[#0E4268] ring-2 ring-[#0E4268]/20 bg-[#0E4268]/5"
          : isCreateNew
            ? "border-dashed border-[#0E4268]/30 bg-[#0E4268]/5 hover:border-[#0E4268]/50"
            : "border-stone-200 bg-stone-50 hover:border-stone-300",
      )}
    >
      <div className="flex items-start gap-2">
        <div
          className={cn(
            "mt-0.5 flex size-5 shrink-0 items-center justify-center rounded border",
            isCreateNew
              ? "border-[#0E4268]/30 bg-white text-[#0E4268]"
              : "border-stone-200 bg-white text-stone-400",
          )}
        >
          {isCreateNew ? <FilePlus size={12} /> : <FileStack size={12} />}
        </div>
        <div className="min-w-0 flex-1">
          <p className="text-xs font-medium text-stone-700 truncate leading-tight">
            {isCreateNew ? "Create new logical document" : group!.title}
          </p>
          <p className="text-[10px] text-stone-400 mt-0.5">
            <span className="uppercase tracking-wide">{displayType}</span>
            {!isCreateNew && (
              <>
                <span className="mx-1">&middot;</span>
                <span>{activeFiles.length}p</span>
              </>
            )}
          </p>
        </div>
      </div>
    </div>
  );
};

const LogicalDocumentDropRail = ({
  groups,
  onDrop,
  compact = false,
}: {
  groups: DocumentGroup[];
  onDrop: (
    targetGroupId: string,
    targetGroupTitle: string,
    draggedFileId: string,
    selectedIds: string[] | undefined,
  ) => void;
  compact?: boolean;
}) => {
  return (
    <div className={cn(
      "shrink-0 border-l border-stone-200 bg-white overflow-y-auto",
      compact ? "w-52" : "w-56",
    )}>
      <div className="p-3 space-y-2">
        <p className="text-[10px] font-semibold text-stone-400 uppercase tracking-wider">
          Move to
        </p>
        <LogicalDocumentDropTarget isCreateNew onDrop={onDrop} />
        {groups.length > 0 && (
          <div className="pt-1 space-y-2">
            {groups.map((g) => (
              <LogicalDocumentDropTarget
                key={g.id}
                group={g}
                onDrop={onDrop}
              />
            ))}
          </div>
        )}
        {groups.length === 0 && (
          <p className="px-1 text-[10px] leading-snug text-stone-400">
            No other documents yet.
          </p>
        )}
      </div>
    </div>
  );
};

const MarqueeOverlay = ({ marquee }: { marquee: MarqueeState | null }) => {
  if (!marquee) return null;

  const left = Math.min(marquee.startX, marquee.currentX);
  const top = Math.min(marquee.startY, marquee.currentY);
  const width = Math.abs(marquee.currentX - marquee.startX);
  const height = Math.abs(marquee.currentY - marquee.startY);

  if (width < 4 && height < 4) return null;

  return (
    <div
      className="pointer-events-none absolute z-20 rounded border border-[#0E4268] bg-[#0E4268]/10"
      style={{ left, top, width, height }}
    />
  );
};

// ============================================================================
// CATEGORY REVIEW MODAL
// ============================================================================
export interface CategoryReviewModalProps {
  group: DocumentGroup;
  allGroups: DocumentGroup[];
  onClose: () => void;
}

export function CategoryReviewModal({
  group,
  allGroups,
  onClose,
}: CategoryReviewModalProps) {
  const [viewMode, setViewMode] = useState<"preview" | "grid">("preview");
  const [currentPageIndex, setCurrentPageIndex] = useState(0);
  const [selectedPageIds, setSelectedPageIds] = useState<Set<string>>(
    new Set(),
  );
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false);
  const [showDeleteCategoryConfirm, setShowDeleteCategoryConfirm] = useState(false);
  const [showRefWarningForConfirm, setShowRefWarningForConfirm] = useState(false);
  const [lastSelectedIndex, setLastSelectedIndex] = useState<number | null>(
    null,
  );
  const [marquee, setMarquee] = useState<MarqueeState | null>(null);
  const thumbnailRefs = useRef<Record<string, HTMLDivElement | null>>({});
  const previewMarqueeRef = useRef<HTMLDivElement | null>(null);
  const gridMarqueeRef = useRef<HTMLDivElement | null>(null);
  const marqueeBaseSelectionRef = useRef<Set<string>>(new Set());

  const confirmGroupReview = useCaseDetailStore(
    (state) => state.confirmGroupReview,
  );
  const uploadToGroup = useCaseDetailStore((state) => state.uploadToGroup);
  const clearGroupChangesFlag = useCaseDetailStore(
    (state) => state.clearGroupChangesFlag,
  );
  const moveFileToGroup = useCaseDetailStore((state) => state.moveFileToGroup);
  const moveFileBetweenContainers = useCaseDetailStore(
    (state) => state.moveFileBetweenContainers,
  );
  const removeFileFromContainer = useCaseDetailStore(
    (state) => state.removeFileFromContainer,
  );
  const addDocumentGroup = useCaseDetailStore((state) => state.addDocumentGroup);
  const duplicateFileToGroup = useCaseDetailStore((state) => state.duplicateFileToGroup);
  const markFileForDeletion = useCaseDetailStore(
    (state) => state.markFileForDeletion,
  );
  const deleteDocumentGroup = useCaseDetailStore(
    (state) => state.deleteDocumentGroup,
  );
  const markSectionsForReanalysis = useCaseDetailStore(
    (state) => state.markSectionsForReanalysis,
  );
  const checklistBindings = useGroupChecklistBindings(group.id);

  // Clear hasChanges flag when modal opens
  useEffect(() => {
    if (group.hasChanges) {
      clearGroupChangesFlag(group.id);
    }
  }, [group.id, group.hasChanges, clearGroupChangesFlag]);

  const activeFiles = group.files.filter((f) => !f.isRemoved);
  const isPending = group.status === "pending" && activeFiles.length > 0;
  const currentPage = activeFiles[currentPageIndex];
  const hasSelection = selectedPageIds.size > 0;

  useEffect(() => {
    setCurrentPageIndex((prev) => Math.min(prev, Math.max(activeFiles.length - 1, 0)));
  }, [activeFiles.length]);
  const activeIndexById = useMemo(() => {
    const indexById = new Map<string, number>();
    activeFiles.forEach((file, index) => indexById.set(file.id, index));
    return indexById;
  }, [activeFiles]);
  const selectedFileIdsInOrder = useMemo(
    () => activeFiles.filter((file) => selectedPageIds.has(file.id)).map((file) => file.id),
    [activeFiles, selectedPageIds],
  );

  const registerThumbnail = useCallback((pageId: string, node: HTMLDivElement | null) => {
    thumbnailRefs.current[pageId] = node;
  }, []);

  // Other groups for move-to (excluding current and unclassified for "Move to")
  const otherGroups = allGroups.filter(
    (g) => g.id !== group.id && g.id !== "unclassified",
  );

  const handleDownload = () => {
    console.log("Download", group.id);
  };

  const handleAddFiles = () => {
    const pageCount = Math.floor(Math.random() * 3) + 1;
    uploadToGroup(group.id, pageCount);
  };

  const handleConfirm = () => {
    if (checklistBindings.length > 0) {
      setShowRefWarningForConfirm(true);
      return;
    }
    confirmGroupReview(group.id);
    onClose();
  };

  const handleRefWarningConfirm = () => {
    confirmGroupReview(group.id);
    markSectionsForReanalysis(bindingsToSectionIds(checklistBindings));
    setShowRefWarningForConfirm(false);
    onClose();
  };

  const handlePrevPage = () => {
    setCurrentPageIndex((prev) => Math.max(0, prev - 1));
  };

  const handleNextPage = () => {
    setCurrentPageIndex((prev) => Math.min(activeFiles.length - 1, prev + 1));
  };

  // Selection handlers
  const handleSelectPage = useCallback((
    pageId: string,
    pageIndex: number,
    modifiers: SelectionModifiers,
  ) => {
    setSelectedPageIds((prev) => {
      const isRangeSelect = modifiers.shiftKey && lastSelectedIndex !== null;
      const isToggleSelect = modifiers.metaKey || modifiers.ctrlKey;
      const newSet = new Set(isToggleSelect || isRangeSelect ? prev : []);

      if (isRangeSelect) {
        const start = Math.min(lastSelectedIndex, pageIndex);
        const end = Math.max(lastSelectedIndex, pageIndex);
        for (let i = start; i <= end; i++) {
          const file = activeFiles[i];
          if (file) newSet.add(file.id);
        }
      } else if (isToggleSelect) {
        if (newSet.has(pageId)) {
          newSet.delete(pageId);
        } else {
          newSet.add(pageId);
        }
      } else {
        newSet.add(pageId);
      }

      return newSet;
    });

    setLastSelectedIndex(pageIndex);
  }, [activeFiles, lastSelectedIndex]);

  const handleSelectAll = () => {
    if (selectedPageIds.size === activeFiles.length) {
      setSelectedPageIds(new Set());
    } else {
      setSelectedPageIds(new Set(activeFiles.map((f) => f.id)));
    }
  };

  const handleClearSelection = () => {
    setSelectedPageIds(new Set());
    setLastSelectedIndex(null);
  };

  const updateMarqueeSelection = useCallback((
    surface: "preview" | "grid",
    nextMarquee: MarqueeState,
  ) => {
    const container = surface === "preview" ? previewMarqueeRef.current : gridMarqueeRef.current;
    if (!container) return;

    const containerRect = container.getBoundingClientRect();
    const startClientX = containerRect.left + nextMarquee.startX - container.scrollLeft;
    const startClientY = containerRect.top + nextMarquee.startY - container.scrollTop;
    const currentClientX = containerRect.left + nextMarquee.currentX - container.scrollLeft;
    const currentClientY = containerRect.top + nextMarquee.currentY - container.scrollTop;
    const selectionRect = {
      left: Math.min(startClientX, currentClientX),
      right: Math.max(startClientX, currentClientX),
      top: Math.min(startClientY, currentClientY),
      bottom: Math.max(startClientY, currentClientY),
    };

    const lassoedIds = activeFiles
      .filter((file) => {
        const node = thumbnailRefs.current[file.id];
        if (!node) return false;
        const rect = node.getBoundingClientRect();
        return (
          rect.left < selectionRect.right &&
          rect.right > selectionRect.left &&
          rect.top < selectionRect.bottom &&
          rect.bottom > selectionRect.top
        );
      })
      .map((file) => file.id);

    setSelectedPageIds(() => {
      const nextSelection =
        nextMarquee.mode === "add"
          ? new Set(marqueeBaseSelectionRef.current)
          : new Set<string>();
      lassoedIds.forEach((id) => nextSelection.add(id));
      return nextSelection;
    });
  }, [activeFiles]);

  const handleMarqueePointerDown = useCallback((
    surface: "preview" | "grid",
    e: React.PointerEvent<HTMLDivElement>,
  ) => {
    if (e.button !== 0) return;
    const target = e.target as HTMLElement;
    if (
      target.closest("[data-selectable-thumbnail]") ||
      target.closest("button") ||
      target.closest("[role='menuitem']")
    ) {
      return;
    }

    const container = e.currentTarget;
    const rect = container.getBoundingClientRect();
    const nextMarquee: MarqueeState = {
      surface,
      startX: e.clientX - rect.left + container.scrollLeft,
      startY: e.clientY - rect.top + container.scrollTop,
      currentX: e.clientX - rect.left + container.scrollLeft,
      currentY: e.clientY - rect.top + container.scrollTop,
      mode: e.metaKey || e.ctrlKey || e.shiftKey ? "add" : "replace",
    };

    marqueeBaseSelectionRef.current = new Set(selectedPageIds);
    setMarquee(nextMarquee);
    container.setPointerCapture(e.pointerId);
  }, [selectedPageIds]);

  const handleMarqueePointerMove = useCallback((
    surface: "preview" | "grid",
    e: React.PointerEvent<HTMLDivElement>,
  ) => {
    if (!marquee || marquee.surface !== surface) return;
    const container = e.currentTarget;
    const rect = container.getBoundingClientRect();
    const nextMarquee = {
      ...marquee,
      currentX: e.clientX - rect.left + container.scrollLeft,
      currentY: e.clientY - rect.top + container.scrollTop,
    };
    setMarquee(nextMarquee);
    updateMarqueeSelection(surface, nextMarquee);
  }, [marquee, updateMarqueeSelection]);

  const handleMarqueePointerUp = useCallback((e: React.PointerEvent<HTMLDivElement>) => {
    if (marquee) {
      e.currentTarget.releasePointerCapture(e.pointerId);
    }
    setMarquee(null);
  }, [marquee]);

  const getNewLogicalDocumentTitle = useCallback(() => {
    const baseTitle = "New logical document";
    const existingTitles = new Set(
      allGroups.map((candidate) => candidate.title.trim().toLowerCase()),
    );
    if (!existingTitles.has(baseTitle.toLowerCase())) return baseTitle;

    let suffix = 2;
    while (existingTitles.has(`${baseTitle} ${suffix}`.toLowerCase())) {
      suffix += 1;
    }
    return `${baseTitle} ${suffix}`;
  }, [allGroups]);

  const moveFilesFromCurrentGroup = useCallback((
    fileIds: string[],
    targetGroupId: string,
  ) => {
    fileIds.forEach((fileId) => {
      if (targetGroupId === "unclassified") {
        if (group.id !== "unclassified") {
          removeFileFromContainer(fileId, group.id);
        }
      } else if (group.id === "unclassified") {
        moveFileToGroup(fileId, targetGroupId);
      } else {
        moveFileBetweenContainers(fileId, group.id, targetGroupId);
      }
    });
  }, [group.id, moveFileBetweenContainers, moveFileToGroup, removeFileFromContainer]);

  // Batch operations
  const handleMoveSelected = (targetGroupId: string) => {
    moveFilesFromCurrentGroup(selectedFileIdsInOrder, targetGroupId);
    handleClearSelection();
  };

  const handleDuplicateSelected = (targetGroupId: string) => {
    selectedFileIdsInOrder.forEach((fileId) => {
      duplicateFileToGroup(fileId, targetGroupId);
    });
    handleClearSelection();
  };

  const handleUnclassifySelected = () => {
    moveFilesFromCurrentGroup(selectedFileIdsInOrder, "unclassified");
    handleClearSelection();
  };

  const handleDeleteSelected = () => {
    setShowDeleteConfirm(true);
  };

  const confirmDelete = () => {
    selectedFileIdsInOrder.forEach((fileId) => {
      markFileForDeletion(fileId, group.id);
    });
    handleClearSelection();
    setShowDeleteConfirm(false);
  };

  // Drop handler for the right-hand document rail
  const handleDocumentRailDrop = (
    targetGroupId: string,
    targetGroupTitle: string,
    draggedFileId: string,
    selectedIds: string[] | undefined,
  ) => {
    const fileIds =
      selectedIds && selectedIds.length > 0 ? selectedIds : [draggedFileId];

    if (targetGroupId === NEW_DOCUMENT_TARGET_ID) {
      const newGroupTitle = getNewLogicalDocumentTitle();
      const newGroupId = addDocumentGroup(newGroupTitle);
      moveFilesFromCurrentGroup(fileIds, newGroupId);
      toast.success("Logical document created", {
        description: `${fileIds.length} page${fileIds.length > 1 ? "s" : ""} moved to "${newGroupTitle}".`,
      });
    } else {
      moveFilesFromCurrentGroup(fileIds, targetGroupId);
      toast.success("Pages moved", {
        description: `${fileIds.length} page${fileIds.length > 1 ? "s" : ""} moved to "${targetGroupTitle}".`,
      });
    }

    handleClearSelection();
  };

  // Close on escape
  React.useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") onClose();
      if (viewMode === "preview") {
        if (e.key === "ArrowLeft") {
          setCurrentPageIndex((prev) => Math.max(0, prev - 1));
        }
        if (e.key === "ArrowRight") {
          setCurrentPageIndex((prev) => Math.min(activeFiles.length - 1, prev + 1));
        }
      }
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [activeFiles.length, onClose, viewMode]);

  const isEmailGroup = group.tag === "email";

  const displayType = isEmailGroup
    ? "EMAIL"
    : group.tag
        .split("-")
        .map((word) => word.toUpperCase())
        .join(" ");

  // Derive preview variant for a page based on group tag and file type
  const getPageVariant = (page: DocumentFile): "default" | "email" =>
    isEmailGroup && page.type === "email" ? "email" : "default";

  return (
      <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60">
        <motion.div
          initial={{ opacity: 0, scale: 0.95 }}
          animate={{ opacity: 1, scale: 1 }}
          exit={{ opacity: 0, scale: 0.95 }}
          transition={{ duration: 0.15 }}
          className="w-[90vw] max-w-6xl h-[90vh] bg-white rounded-2xl shadow-2xl overflow-hidden flex flex-col"
        >
        {/* Modal Header - Compact */}
        <div className="shrink-0 px-4 py-2 bg-white border-b border-stone-200 flex items-center justify-between">
          <div className="flex items-center gap-3">
            <h2 className="text-base font-semibold text-stone-800">
              {group.title}
            </h2>
            <span className="text-[10px] text-stone-400 uppercase tracking-wide font-medium">
              {displayType}
            </span>
            <span className="text-xs text-stone-400 tabular-nums">
              {activeFiles.length} pages
            </span>
            {isPending && (
              <span className="px-1.5 py-0.5 text-[10px] font-semibold text-amber-700 bg-amber-50 rounded">
                Pending
              </span>
            )}
          </div>

          <button
            onClick={onClose}
            className="p-1.5 text-stone-400 hover:text-stone-600 hover:bg-stone-100 rounded-lg transition-colors"
            aria-label="Close modal"
          >
            <X size={16} />
          </button>
        </div>

        {/* Toolbar */}
        <div className="shrink-0 px-4 py-1.5 bg-stone-50 border-b border-stone-100 flex items-center justify-between">
          <div className="flex items-center gap-1">
            {/* View toggle */}
            <div className="flex items-center p-0.5 bg-white rounded border border-stone-200">
              <button
                onClick={() => setViewMode("preview")}
                className={cn(
                  "p-1 rounded transition-colors",
                  viewMode === "preview"
                    ? "bg-stone-100 text-stone-800"
                    : "text-stone-400 hover:text-stone-600",
                )}
                aria-label="Preview mode"
              >
                <Eye size={14} />
              </button>
              <button
                onClick={() => setViewMode("grid")}
                className={cn(
                  "p-1 rounded transition-colors",
                  viewMode === "grid"
                    ? "bg-stone-100 text-stone-800"
                    : "text-stone-400 hover:text-stone-600",
                )}
                aria-label="Grid mode"
              >
                <Grid3X3 size={14} />
              </button>
            </div>
          </div>

          <div className="flex items-center gap-1">
            <button
              onClick={handleDownload}
              disabled={activeFiles.length === 0 || isPending}
              className={cn(
                "flex items-center gap-1 px-2 py-1 text-xs font-medium rounded transition-colors",
                activeFiles.length === 0 || isPending
                  ? "text-stone-300 cursor-not-allowed"
                  : "text-stone-600 hover:bg-stone-200 hover:text-stone-900",
              )}
              title={
                isPending ? "Confirm review before downloading" : undefined
              }
              aria-label={
                isPending ? "Download (confirm review first)" : "Download"
              }
            >
              <Download size={12} />
              Download
            </button>

            <button
              onClick={handleAddFiles}
              className="flex items-center gap-1 px-2 py-1 text-xs font-medium text-stone-600 hover:bg-stone-200 hover:text-stone-900 rounded transition-colors"
              aria-label="Add files"
            >
              <FilePlus size={12} />
              Add
            </button>

            {!group.isSpecial && group.id !== "passport" && (
              <DropdownMenu>
                <DropdownMenuTrigger asChild>
                  <button
                    className="p-1 rounded text-stone-400 hover:text-stone-600 hover:bg-stone-200 transition-colors"
                    aria-label="More options"
                  >
                    <MoreVertical size={14} />
                  </button>
                </DropdownMenuTrigger>
                <DropdownMenuContent align="end" className="min-w-[140px]">
                  <DropdownMenuItem
                    onClick={() => setShowDeleteCategoryConfirm(true)}
                    className="text-xs text-rose-600 focus:text-rose-600 cursor-pointer"
                  >
                    <Trash2 size={14} className="mr-2" />
                    Delete Category
                  </DropdownMenuItem>
                </DropdownMenuContent>
              </DropdownMenu>
            )}
          </div>
        </div>

        {/* Modal Content */}
        {viewMode === "preview" ? (
          <div className="flex-1 flex overflow-hidden">
            {/* Left Sidebar - Thumbnails - shows all pages including removed ones */}
            <div
              ref={previewMarqueeRef}
              onPointerDown={(e) => handleMarqueePointerDown("preview", e)}
              onPointerMove={(e) => handleMarqueePointerMove("preview", e)}
              onPointerUp={handleMarqueePointerUp}
              onPointerCancel={handleMarqueePointerUp}
              className="relative w-32 shrink-0 border-r border-stone-200 bg-stone-50 overflow-y-auto"
            >
              <MarqueeOverlay marquee={marquee?.surface === "preview" ? marquee : null} />
              <div className="p-2 space-y-2">
                {group.files.map((page, idx) => (
                  <SidebarThumbnail
                    key={page.id}
                    page={page}
                    pageIndex={idx}
                    selectionIndex={activeIndexById.get(page.id) ?? idx}
                    groupId={group.id}
                    isActive={!page.isRemoved && activeIndexById.get(page.id) === currentPageIndex}
                    isSelected={selectedPageIds.has(page.id)}
                    onClick={() => {
                      const activeIndex = activeIndexById.get(page.id);
                      if (!page.isRemoved && activeIndex !== undefined) {
                        setCurrentPageIndex(activeIndex);
                      }
                    }}
                    onSelect={handleSelectPage}
                    selectedPageIds={selectedPageIds}
                    selectedFileIdsInOrder={selectedFileIdsInOrder}
                    registerThumbnail={registerThumbnail}
                    previewVariant={getPageVariant(page)}
                  />
                ))}
              </div>
            </div>

            {/* Right - Preview */}
            <div className="flex-1 flex flex-col bg-stone-100">
              {activeFiles.length > 0 && currentPage ? (
                <>
                  {/* Preview Area - fits one full page */}
                  <div className="flex-1 flex items-center justify-center p-4 relative overflow-hidden">
                    <div className="h-full aspect-[1/1.414] rounded-lg border border-stone-300 shadow-lg p-8 bg-white">
                      <DocumentPreviewContent size="lg" variant={currentPage ? getPageVariant(currentPage) : "default"} />
                    </div>

                    {/* Navigation Arrows */}
                    {currentPageIndex > 0 && (
                      <button
                        onClick={handlePrevPage}
                        className="absolute left-4 top-1/2 -translate-y-1/2 p-2 bg-white/90 hover:bg-white rounded-full shadow-lg text-stone-600 hover:text-stone-900 transition-colors"
                        aria-label="Previous page"
                      >
                        <ChevronLeft size={20} />
                      </button>
                    )}

                    {currentPageIndex < activeFiles.length - 1 && (
                      <button
                        onClick={handleNextPage}
                        className="absolute right-4 top-1/2 -translate-y-1/2 p-2 bg-white/90 hover:bg-white rounded-full shadow-lg text-stone-600 hover:text-stone-900 transition-colors"
                        aria-label="Next page"
                      >
                        <ChevronRight size={20} />
                      </button>
                    )}
                  </div>

                  {/* Preview Footer - same height as Grid footer */}
                  <div className="shrink-0 px-4 py-2 bg-white border-t border-stone-200">
                    <div className="flex items-center justify-between">
                      <div className="flex items-center gap-2">
                        <span className="text-sm text-stone-500 tabular-nums">
                          Page {currentPageIndex + 1} of {activeFiles.length}
                        </span>
                        {/* Move to dropdown for current page */}
                        {currentPage && otherGroups.length > 0 && (
                          <DropdownMenu>
                            <DropdownMenuTrigger asChild>
                              <button className="flex items-center gap-1 px-2 py-1 text-xs font-medium text-stone-600 hover:bg-stone-100 rounded transition-colors">
                                <FolderInput size={12} />
                                Move to
                                <ChevronDown size={10} />
                              </button>
                            </DropdownMenuTrigger>
                            <DropdownMenuContent align="start" className="w-48">
                              {otherGroups.map((g) => (
                                <DropdownMenuItem
                                  key={g.id}
                                  onClick={() => {
                                    moveFilesFromCurrentGroup([currentPage.id], g.id);
                                    handleClearSelection();
                                    toast.success("Page moved", {
                                      description: `Moved to "${g.title}".`,
                                    });
                                    // Adjust page index if needed
                                    if (currentPageIndex >= activeFiles.length - 1 && currentPageIndex > 0) {
                                      setCurrentPageIndex(currentPageIndex - 1);
                                    }
                                  }}
                                >
                                  {g.title}
                                </DropdownMenuItem>
                              ))}
                            </DropdownMenuContent>
                          </DropdownMenu>
                        )}
                      </div>
                      {isPending && (
                        <button
                          onClick={handleConfirm}
                          className="flex items-center gap-2 px-5 py-2 bg-emerald-600 hover:bg-emerald-700 text-white text-sm font-semibold rounded-lg shadow-md shadow-emerald-600/25 hover:shadow-lg hover:shadow-emerald-600/30 border border-emerald-500 transition-all"
                        >
                          <Check size={16} strokeWidth={2.5} />
                          Confirm Review
                        </button>
                      )}
                    </div>
                  </div>
                </>
              ) : (
                <div className="flex-1 flex items-center justify-center">
                  <div className="text-center">
                    <FileStack
                      size={48}
                      className="mx-auto mb-4 text-stone-300"
                    />
                    <p className="text-sm text-stone-500 mb-4">No pages in this category</p>
                    {!group.isSpecial && group.id !== "passport" && (
                      <button
                        onClick={() => setShowDeleteCategoryConfirm(true)}
                        className="inline-flex items-center gap-2 px-4 py-2 text-sm font-medium text-rose-600 hover:text-rose-700 hover:bg-rose-50 rounded-lg transition-colors"
                      >
                        <Trash2 className="size-4" />
                        Remove Category
                      </button>
                    )}
                  </div>
                </div>
              )}
            </div>
            <LogicalDocumentDropRail
              groups={otherGroups}
              onDrop={handleDocumentRailDrop}
            />
          </div>
        ) : (
          /* Grid Mode */
          <div className="flex-1 flex flex-col overflow-hidden">
            {/* Grid header with select all */}
            <div className="shrink-0 px-6 py-2 bg-white border-b border-stone-100 flex items-center justify-between">
              <button
                onClick={handleSelectAll}
                className="flex items-center gap-2 text-sm text-stone-600 hover:text-stone-900 transition-colors"
              >
                <div
                  className={cn(
                    "size-4 rounded border-2 flex items-center justify-center transition-all",
                    selectedPageIds.size === activeFiles.length &&
                      activeFiles.length > 0
                      ? "bg-[#0E4268] border-[#0E4268] text-white"
                      : selectedPageIds.size > 0
                        ? "bg-[#0E4268]/50 border-[#0E4268] text-white"
                        : "border-stone-300",
                  )}
                >
                  {selectedPageIds.size > 0 && (
                    <Check size={10} strokeWidth={3} />
                  )}
                </div>
                <span>
                  {selectedPageIds.size === activeFiles.length &&
                  activeFiles.length > 0
                    ? "Deselect all"
                    : "Select all"}
                </span>
              </button>

              {hasSelection && (
                <span className="text-sm text-stone-500">
                  {selectedPageIds.size} selected
                </span>
              )}
            </div>

            {/* Grid content + sidebar */}
            <div className="flex-1 flex overflow-hidden">
              {/* Grid content - shows all pages including removed ones with visual marker */}
              <div
                ref={gridMarqueeRef}
                onPointerDown={(e) => handleMarqueePointerDown("grid", e)}
                onPointerMove={(e) => handleMarqueePointerMove("grid", e)}
                onPointerUp={handleMarqueePointerUp}
                onPointerCancel={handleMarqueePointerUp}
                className="relative flex-1 overflow-auto p-6 bg-stone-50"
              >
                <MarqueeOverlay marquee={marquee?.surface === "grid" ? marquee : null} />
                <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 gap-4">
                  {group.files.map((page, idx) => (
                    <GridThumbnail
                      key={page.id}
                      page={page}
                      pageIndex={idx}
                      selectionIndex={activeIndexById.get(page.id) ?? idx}
                      groupId={group.id}
                      isSelected={selectedPageIds.has(page.id)}
                      onSelect={handleSelectPage}
                      selectedPageIds={selectedPageIds}
                      selectedFileIdsInOrder={selectedFileIdsInOrder}
                      registerThumbnail={registerThumbnail}
                      previewVariant={getPageVariant(page)}
                    />
                  ))}
                </div>
              </div>

              <LogicalDocumentDropRail
                groups={otherGroups}
                onDrop={handleDocumentRailDrop}
                compact
              />
            </div>

            {/* Grid Footer - shows selection actions OR confirm button */}
            <div className="shrink-0 px-4 py-2 bg-white border-t border-stone-200 flex items-center justify-between">
              {hasSelection ? (
                <>
                  {/* Selection info */}
                  <div className="flex items-center gap-2">
                    <span className="text-sm font-medium text-stone-700">
                      {selectedPageIds.size} page
                      {selectedPageIds.size > 1 ? "s" : ""} selected
                    </span>
                    <button
                      onClick={handleClearSelection}
                      className="text-xs text-stone-500 hover:text-stone-700 underline transition-colors"
                    >
                      Clear
                    </button>
                  </div>

                  {/* Selection actions */}
                  <div className="flex items-center gap-1">
                    {/* Move to dropdown */}
                    <DropdownMenu>
                      <DropdownMenuTrigger asChild>
                        <button className="flex items-center gap-1 px-2 py-1 text-xs font-medium text-stone-600 hover:bg-stone-100 rounded transition-colors">
                          <FolderInput size={12} />
                          Move to
                          <ChevronDown size={10} />
                        </button>
                      </DropdownMenuTrigger>
                      <DropdownMenuContent align="end" className="w-48">
                        {otherGroups.map((g) => (
                          <DropdownMenuItem
                            key={g.id}
                            onClick={() => handleMoveSelected(g.id)}
                          >
                            {g.title}
                          </DropdownMenuItem>
                        ))}
                        {otherGroups.length === 0 && (
                          <DropdownMenuItem disabled>
                            No other categories
                          </DropdownMenuItem>
                        )}
                      </DropdownMenuContent>
                    </DropdownMenu>

                    {/* Duplicate to dropdown */}
                    <DropdownMenu>
                      <DropdownMenuTrigger asChild>
                        <button className="flex items-center gap-1 px-2 py-1 text-xs font-medium text-stone-600 hover:bg-stone-100 rounded transition-colors">
                          <Copy size={12} />
                          Duplicate to
                          <ChevronDown size={10} />
                        </button>
                      </DropdownMenuTrigger>
                      <DropdownMenuContent align="end" className="w-48">
                        {allGroups
                          .filter((g) => g.id !== "unclassified")
                          .map((g) => (
                            <DropdownMenuItem
                              key={g.id}
                              onClick={() => handleDuplicateSelected(g.id)}
                            >
                              {g.title}
                              {g.id === group.id && (
                                <span className="ml-auto text-[10px] text-stone-400">current</span>
                              )}
                            </DropdownMenuItem>
                          ))}
                      </DropdownMenuContent>
                    </DropdownMenu>

                    {/* Unclassify button */}
                    <button
                      onClick={handleUnclassifySelected}
                      className="flex items-center gap-1 px-2 py-1 text-xs font-medium text-stone-600 hover:bg-stone-100 rounded transition-colors"
                    >
                      <RotateCcw size={12} />
                      Unclassify
                    </button>

                    {/* Delete button */}
                    <button
                      onClick={handleDeleteSelected}
                      className="flex items-center gap-1 px-2 py-1 text-xs font-medium text-rose-600 hover:bg-rose-50 rounded transition-colors"
                    >
                      <Trash2 size={12} />
                      Delete
                    </button>
                  </div>
                </>
              ) : (
                <>
                  {/* Page count */}
                  <span className="text-sm text-stone-500 tabular-nums">
                    {activeFiles.length} pages total
                  </span>

                  {/* Confirm button - only when pending and no selection */}
                  {isPending && (
                    <button
                      onClick={handleConfirm}
                      className="flex items-center gap-2 px-5 py-2 bg-emerald-600 hover:bg-emerald-700 text-white text-sm font-semibold rounded-lg shadow-md shadow-emerald-600/25 hover:shadow-lg hover:shadow-emerald-600/30 border border-emerald-500 transition-all"
                    >
                      <Check size={16} strokeWidth={2.5} />
                      Confirm Review
                    </button>
                  )}
                </>
              )}
            </div>
          </div>
        )}

        {/* Delete Confirmation Dialog */}
        <AnimatePresence>
          {showDeleteConfirm && (
            <motion.div
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              transition={{ duration: 0.15 }}
              className="absolute inset-0 z-10 flex items-center justify-center bg-black/40"
              onClick={() => setShowDeleteConfirm(false)}
            >
              <motion.div
                initial={{ scale: 0.95, opacity: 0 }}
                animate={{ scale: 1, opacity: 1 }}
                exit={{ scale: 0.95, opacity: 0 }}
                transition={{ duration: 0.15 }}
                className="bg-white rounded-xl shadow-xl p-6 max-w-sm w-full mx-4"
                onClick={(e) => e.stopPropagation()}
              >
                <h3 className="text-lg font-semibold text-stone-800 mb-2">
                  Delete {selectedPageIds.size} page
                  {selectedPageIds.size > 1 ? "s" : ""}?
                </h3>
                <p className="text-sm text-stone-500 mb-6">
                  This action cannot be undone. The selected pages will be
                  permanently removed from this category.
                </p>
                <div className="flex items-center justify-end gap-2">
                  <button
                    onClick={() => setShowDeleteConfirm(false)}
                    className="px-4 py-2 text-sm font-medium text-stone-600 hover:bg-stone-100 rounded-lg transition-colors"
                  >
                    Cancel
                  </button>
                  <button
                    onClick={confirmDelete}
                    className="px-4 py-2 text-sm font-medium text-white bg-rose-600 hover:bg-rose-700 rounded-lg transition-colors"
                  >
                    Delete
                  </button>
                </div>
              </motion.div>
            </motion.div>
          )}
        </AnimatePresence>

        {/* Referenced Doc Warning Dialog (confirm review) */}
        <ReferencedDocWarningDialog
          open={showRefWarningForConfirm}
          action="confirm-review"
          groupTitle={group.title}
          checklistBindings={checklistBindings}
          onConfirm={handleRefWarningConfirm}
          onCancel={() => setShowRefWarningForConfirm(false)}
        />

        {/* Delete Category Confirmation Dialog */}
        <DeleteDocumentConfirmDialog
          open={showDeleteCategoryConfirm}
          groupTitle={group.title}
          fileCount={activeFiles.length}
          checklistBindings={checklistBindings}
          onConfirm={() => {
            onClose();
            // Delay deletion to next frame so modal closes first
            setTimeout(() => {
              deleteDocumentGroup(group.id);
              if (checklistBindings.length > 0) {
                markSectionsForReanalysis(bindingsToSectionIds(checklistBindings));
              }
            }, 0);
          }}
          onCancel={() => setShowDeleteCategoryConfirm(false)}
        />
        </motion.div>
      </div>
  );
}
