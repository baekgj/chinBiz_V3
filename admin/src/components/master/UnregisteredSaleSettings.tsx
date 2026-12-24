"use client";

import { useEffect, useState } from "react";
import { Card, SectionTitle } from "@/components/ui";
import { apiGet, apiPost, apiPut } from "@/lib/api";

/**
 * 본사 [시스템설정]-[환경설정] — 미등록 영업관리 (docs/39).
 * 1차영업 등록 후 고객이 개인정보(3자제공)에 동의하지 않으면 N일 경과 시 상품안내 문자 재발송, M일 경과 시 신청 자동취소.
 */
type Status = { resendDays: number; cancelDays: number; since: string; waiting: number };
type RunResult = { resent: number; canceled: number; resentOrders: string[]; canceledOrders: string[] };

const inputCls = "w-20 rounded-lg border border-line bg-navy-950 px-3 py-2 text-center text-sm font-bold text-white outline-none focus:border-brand-500";

export default function UnregisteredSaleSettings() {
  const [st, setSt] = useState<Status | null>(null);
  const [resend, setResend] = useState("7");
  const [cancel, setCancel] = useState("10");
  const [saving, setSaving] = useState(false);
  const [running, setRunning] = useState(false);
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null);

  async function load() {
    const r = await apiGet<Status>("/api/org/unreg-sales");
    if (r.ok && r.data) { setSt(r.data); setResend(String(r.data.resendDays)); setCancel(String(r.data.cancelDays)); }
  }
  useEffect(() => { load(); }, []);

  async function save() {
    const r0 = parseInt(resend || "0", 10) || 0, c0 = parseInt(cancel || "0", 10) || 0;
    if (r0 > 0 && c0 > 0 && r0 >= c0) { setMsg({ ok: false, text: "상품안내 문자 재발송 일수는 신청 취소 일수보다 작아야 합니다." }); return; }
    setSaving(true); setMsg(null);
    const r = await apiPut<{ message: string }>("/api/org/unreg-sales", { resendDays: r0, cancelDays: c0 });
    setSaving(false);
    setMsg({ ok: r.ok, text: r.ok ? "저장되었습니다." : (r.message || "저장 실패") });
    if (r.ok) load();
  }

  async function runNow() {
    if (!confirm("지금 미등록 영업을 처리하시겠습니까?\n조건에 해당하는 건은 상품안내 문자 재발송 또는 신청 취소(수당 상계)됩니다.")) return;
    setRunning(true); setMsg(null);
    const r = await apiPost<RunResult>("/api/org/unreg-sales/run", {});
    setRunning(false);
    setMsg({ ok: r.ok, text: r.ok && r.data ? `처리 완료 — 상품안내 문자 재발송 ${r.data.resent}건, 신청취소 ${r.data.canceled}건` : (r.message || "실행 실패") });
    if (r.ok) load();
  }

  const num = (v: string) => v.replace(/[^\d]/g, "").slice(0, 3);

  return (
    <Card className="lg:col-span-2">
      <SectionTitle title="미등록 영업관리" sub="버즈회원 1차영업 등록 후 고객이 개인정보 제공에 동의하지 않을 때의 자동 처리" />
      <div className="rounded-xl bg-navy-800 p-4">
        <p className="mb-3 text-sm font-semibold text-slate-200">버즈회원이 1차영업을 등록 후,</p>
        <div className="space-y-3">
          <label className="flex flex-wrap items-center gap-2 text-sm text-slate-300">
            해당 고객이 ( <input inputMode="numeric" value={resend} onChange={(e) => setResend(num(e.target.value))} className={inputCls} /> )일 동안 개인정보 동의하지 않을 경우
            <span className="font-bold text-brand-300">상품안내 문자 재발송</span>
          </label>
          <label className="flex flex-wrap items-center gap-2 text-sm text-slate-300">
            해당 고객이 ( <input inputMode="numeric" value={cancel} onChange={(e) => setCancel(num(e.target.value))} className={inputCls} /> )일 동안 개인정보 동의하지 않을 경우
            <span className="font-bold text-rose-300">신청 취소</span>
          </label>
        </div>
        <div className="mt-4 flex flex-wrap items-center justify-end gap-3">
          {msg && <span className={`text-sm font-semibold ${msg.ok ? "text-brand-300" : "text-rose-400"}`}>{msg.text}</span>}
          <button onClick={runNow} disabled={running}
            className="rounded-xl border border-line px-5 py-2.5 text-sm font-bold text-slate-300 hover:bg-navy-700 disabled:opacity-60">
            {running ? "처리 중…" : "지금 실행"}
          </button>
          <button onClick={save} disabled={saving}
            className="rounded-xl bg-brand-600 px-6 py-2.5 text-sm font-bold text-white hover:bg-brand-500 disabled:opacity-60">
            {saving ? "저장 중…" : "저장"}
          </button>
        </div>
        <p className="mt-3 text-xs text-slate-500">
          * 시스템이 매시 10분에 자동 확인합니다. 대상: 상태 <b className="text-slate-300">[접수]</b>·개인정보 3자제공 미동의·매니저 미배정 건 (단순배송상품·월관리상품 제외).
          재발송은 1회, 신청 취소 시 영업상태는 [취소/반품]으로 바뀌고 수당은 상계(−) 전표로 처리됩니다. 일수를 0으로 두면 해당 기능을 사용하지 않습니다.
        </p>
        {st && (
          <p className="mt-1 text-xs text-slate-500">
            * 적용 시작: <b className="text-slate-300">{st.since}</b> 이후 등록 건 · 현재 미동의 대기 <b className="text-slate-300">{st.waiting.toLocaleString("ko-KR")}</b>건
          </p>
        )}
      </div>
    </Card>
  );
}
