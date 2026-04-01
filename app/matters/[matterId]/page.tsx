"use client";

import { useParams } from "next/navigation";
import { notFound } from "next/navigation";
import { useMatterStore } from "@/store/matter-store";
import { MatterDetailPage } from "@/components/matters/MatterDetailPage";

export default function MatterDetailRoute() {
  const params = useParams();
  const matterId = params.matterId as string;
  const matter = useMatterStore((s) => s.matters.find((m) => m.id === matterId));

  if (!matter) {
    notFound();
  }

  return <MatterDetailPage matter={matter} />;
}
