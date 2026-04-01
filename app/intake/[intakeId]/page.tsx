"use client";

import { useEffect } from "react";
import { useParams, useRouter } from "next/navigation";
import { useIntakeStore } from "@/store/intake-store";
import { ROUTES } from "@/data/constants";

export default function IntakeDetailPage() {
  const params = useParams();
  const router = useRouter();
  const intakeId = params.intakeId as string;
  const setActiveIntakeId = useIntakeStore((s) => s.setActiveIntakeId);

  useEffect(() => {
    setActiveIntakeId(intakeId);
    router.replace(ROUTES.INTAKE);
  }, [intakeId, setActiveIntakeId, router]);

  return null;
}
