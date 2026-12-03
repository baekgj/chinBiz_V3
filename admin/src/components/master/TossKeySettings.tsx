"use client";

import { useEffect, useState } from "react";
import { Card, SectionTitle } from "@/components/ui";
import { apiDelete, apiGet, apiPut } from "@/lib/api";

/**
 * 본사 [시스템설정]-[관리비설정] — 토스페이먼츠 결제키 등록 (docs/39).
 * 등록 키로 매니저/센터 회비 · 파트너 입점비 결제가 진행된다. 시크릿키는 마스킹 노출, 비워 두면 기존 값 유지.
 */
type TossConfig = {
  clientKey: string; clientKeySource: "DB" | "ENV" | "NONE";
  secretKeyMasked: string; secretKeySource: "DB" | "ENV" | "NONE";
  enabled: boolean; live: boolean;
};

const inputCls = "w-full rounded-lg border border-line bg-navy-950 px-3 py-2 font-mono text-sm text-white outline-none focus:border-brand-500";
const SRC: Record<string, string> = { DB: "관리자 등록", ENV: "서버 환경변수", NONE: "미설정" };

export default function TossKeySettings() {
  const [cfg, setCfg] = useState<TossConfig | null>(null);
  const [clientKey, setClientKey] = useState("");
  const [secretKey, setSecretKey] = useState("");
  const [saving, setSaving] = useState(false);
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null);

  async function load() {
    const r = await apiGet<TossConfig>("/api/org/toss-config");
    if (r.ok && r.data) { setCfg(r.data); setClientKey(r.data.clientKeySource === "DB" ? r.data.clientKey : ""); }
  }
  useEffect(() => { load(); }, []);

  async function save() {
    setSaving(true); setMsg(null);
    const r = await apiPut<{ message: string }>("/api/org/toss-config", { clientKey: clientKey.trim(), secretKey: secretKey.trim() });
    setSaving(false);
    setMsg({ ok: r.ok, text: r.ok ? "저장되었습니다." : (r.message || "저장 실패") });
    if (r.ok) { setSecretKey(""); load(); }
  }

  async function reset() {
    if (!confirm("등록된 토스 결제키를 삭제하시겠습니까?\n삭제 후에는 서버 환경변수 키(미설정 시 테스트 mock)로 결제됩니다.")) return;
    const r = await apiDelete<{ message: string }>("/api/org/toss-config");
    setMsg({ ok: r.ok, text: r.ok ? "등록 키를 삭제했습니다." : (r.message || "삭제 실패") });
    if (r.ok) { setSecretKey(""); load(); }
  }

  const mode = !cfg ? "" : !cfg.enabled ? "MOCK (승인 없이 완료 · 개발용)" : cfg.live ? "LIVE (실결제)" : "TEST (테스트 결제)";
  const modeCls = !cfg ? "" : !cfg.enabled ? "bg-slate-600/40 text-slate-300" : cfg.live ? "bg-rose-500/20 text-rose-300" : "bg-emerald-500/20 text-emerald-300";

  return (
    <Card className="mt-5">
      <SectionTitle title="토스페이먼츠 결제키" sub="매니저·센터 회비, 파트너사 입점비 결제에 사용할 토스페이먼츠 API 키를 등록합니다." />
      {cfg && (
        <div className="mb-4 flex flex-wrap items-center gap-3 text-xs">
          <span className={`rounded-md px-2.5 py-1 font-bold ${modeCls}`}>결제모드 · {mode}</span>
          <span className="text-slate-400">클라이언트 키: <b className="text-slate-200">{SRC[cfg.clientKeySource]}</b>{cfg.clientKey && <span className="ml-1 font-mono text-slate-500">{cfg.clientKey.slice(0, 12)}…</span>}</span>
          <span className="text-slate-400">시크릿 키: <b className="text-slate-200">{SRC[cfg.secretKeySource]}</b>{cfg.secretKeyMasked && <span className="ml-1 font-mono text-slate-500">{cfg.secretKeyMasked}</span>}</span>
        </div>
      )}
      <div className="grid gap-4 rounded-xl bg-navy-800 p-4 md:grid-cols-2">
        <label className="block">
          <span className="text-xs font-semibold text-slate-400">클라이언트 키 <span className="font-normal text-slate-500">(결제창 공개키 test_ck_… / live_ck_…)</span></span>
          <input value={clientKey} onChange={(e) => setClientKey(e.target.value)} placeholder="test_ck_xxxxxxxxxxxxxxxx" className={`mt-1 ${inputCls}`} autoComplete="off" spellCheck={false} />
        </label>
        <label className="block">
          <span className="text-xs font-semibold text-slate-400">시크릿 키 <span className="font-normal text-slate-500">(승인용 test_sk_… / live_sk_… · 비워 두면 기존 값 유지)</span></span>
          <input type="password" value={secretKey} onChange={(e) => setSecretKey(e.target.value)} placeholder={cfg?.secretKeySource === "DB" ? "등록됨 — 변경 시에만 입력" : "test_sk_xxxxxxxxxxxxxxxx"} className={`mt-1 ${inputCls}`} autoComplete="new-password" spellCheck={false} />
        </label>
      </div>
      <div className="mt-4 flex items-center justify-end gap-3">
        {msg && <span className={`text-sm font-semibold ${msg.ok ? "text-brand-300" : "text-rose-400"}`}>{msg.text}</span>}
        {cfg && (cfg.clientKeySource === "DB" || cfg.secretKeySource === "DB") && (
          <button onClick={reset} className="rounded-xl border border-line px-5 py-2.5 text-sm font-bold text-slate-300 hover:bg-navy-800">등록키 삭제</button>
        )}
        <button onClick={save} disabled={saving} className="rounded-xl bg-brand-600 px-6 py-2.5 text-sm font-bold text-white hover:bg-brand-500 disabled:opacity-60">
          {saving ? "저장 중…" : "저장"}
        </button>
      </div>
      <p className="mt-3 text-xs text-slate-500">
        * 토스페이먼츠 개발자센터의 <b className="text-slate-300">API 개별 연동 키</b>를 사용하세요(결제위젯 키 test_gck_/test_gsk_ 는 사용 불가). 클라이언트 키와 시크릿 키의 test/live 모드는 같아야 합니다.
        키를 등록하지 않으면 서버 환경변수(TOSS_CLIENT_KEY/TOSS_SECRET_KEY) 값을 사용하며, 시크릿 키가 없으면 승인 없이 완료되는 mock 모드로 동작합니다.
      </p>
    </Card>
  );
}
