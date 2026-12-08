"use client";

import { Sparkles } from "lucide-react";
import { usePlan } from "@/lib/billing";
import { FREE_LIMIT, levelName, limitOf } from "@/lib/billingShared";
import { Modal } from "./Modal";
import { SubscriptionPanel } from "./SubscriptionPanel";

interface UpgradeModalProps {
  open: boolean;
  onClose: () => void;
  onToast: (message: string) => void;
}

/** Opens when an account is out of room: the full plan block, with the reason on top. */
export function UpgradeModal({ open, onClose, onToast }: UpgradeModalProps) {
  const sub = usePlan()?.sub;
  const level = sub?.plan ?? "free";
  const limit = limitOf(level);
  return (
    <Modal
      open={open}
      onClose={onClose}
      title={limit === null ? "You're on Pro" : level === "free" ? "Your free records are full" : `Your ${levelName(level)} plan is full`}
      description={
        limit === null
          ? "Unlimited cloud records."
          : level === "free"
            ? `Free keeps ${FREE_LIMIT} records in the cloud. Basic keeps 100 and Pro has no limit. Or delete a record you no longer need. Manage your plan any time in Settings › Billing.`
            : `Basic keeps ${limit} records. Pro has no limit. Or delete a record you no longer need.`
      }
      icon={Sparkles}
      size="md"
    >
      <SubscriptionPanel onToast={onToast} onDone={onClose} />
    </Modal>
  );
}
