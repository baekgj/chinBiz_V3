import FeeSettingsManager from "@/components/master/FeeSettingsManager";
import TossKeySettings from "@/components/master/TossKeySettings";

export default function FeeSettingsPage() {
  return (
    <>
      <FeeSettingsManager />
      {/* 토스페이먼츠 결제키 (docs/39) — 회비/입점비 결제에 사용 */}
      <TossKeySettings />
    </>
  );
}
