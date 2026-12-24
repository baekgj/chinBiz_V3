"use client";

import { Fragment, useCallback, useEffect, useRef, useState } from "react";
import { Badge, Card, SectionTitle } from "@/components/ui";
import { apiDelete, apiGet, apiPost, apiPut } from "@/lib/api";

/**
 * 본사 [시스템설정]-[알림톡·문자설정] — 친비즈 알림톡·문자 발송 통합 운영 기획안 / ALIGO 알림톡 규정 반영
 *  ① 발송 현황(최근 30일)  ② 알리고 연동 계정(+080 수신거부·지급예정일)
 *  ③ 템플릿 관리 — 6개 그룹(A~F) · 24개 템플릿, 발송수단(알림톡/문자/광고문자/사내알림) 고정
 *  ④ 테스트 발송  ⑤ 발송 이력(수단·템플릿·결과 필터)  ⑥ 광고 수신거부 관리
 *  BE: /api/org/alimtalk/*
 */

type Config = {
  apikeyMasked: string; apikeySet: boolean; userid: string; senderkey: string; sender: string; testMode: string;
  optout080: string; paySchedule: string; ready: boolean; smsReady: boolean;
};
type Btn = { name: string; linkType: string; linkMo: string; linkPc: string };
type Var = { key: string; desc: string };
type Tpl = {
  eventCode: string; eventName: string; group: string; channel: string; target: string; trigger: string; wired: boolean;
  buttonHint: string | null; enabled: string; tplCode: string; subject: string; message: string; buttonJson: string | null;
  failover: string; fsubject: string; fmessage: string; updatedAt: string | null; defaultMessage: string;
  vars: Var[]; sample: Record<string, string>;
};
type Group = { code: string; name: string };
type AligoTpl = { tplCode: string; name: string; content: string; title: string; inspStatus: string; status: string; buttons: Btn[] };
type Log = {
  id: number; eventCode: string; eventName: string; channel: string; refId: number | null; receiver: string; recvName: string;
  tplCode: string; message: string; result: string; resultCode: string | null; resultMessage: string | null; testMode: string; createdAt: string;
};
type Stats = { total: number; success: number; fail: number; skip: number; byChannel: Record<string, Record<string, number>> };
type Optout = { id: number; phone: string; source: string; memo: string | null; createdBy: string | null; createdAt: string };

const inputCls = "w-full rounded-lg border border-line bg-navy-950 px-3 py-2 text-sm text-white outline-none focus:border-brand-500 disabled:opacity-50";
const labelCls = "mb-1 block text-xs font-semibold text-slate-400";
const btnCls = "rounded-xl bg-brand-600 px-5 py-2 text-sm font-bold text-white hover:bg-brand-500 disabled:opacity-60";
const subBtnCls = "rounded-lg border border-line px-3 py-1.5 text-xs font-semibold text-slate-300 hover:border-brand-500 hover:text-white disabled:opacity-60";

/** 발송수단 표시 */
const CHANNEL: Record<string, { label: string; tone: "brand" | "pos" | "warn" | "slate" | "danger"; desc: string }> = {
  ALIMTALK: { label: "알림톡", tone: "brand", desc: "고객 행위에 따른 정보성 메시지. 카카오 검수 승인 템플릿과 본문·버튼이 동일해야 발송됩니다." },
  SMS: { label: "문자", tone: "pos", desc: "일반 문자. 90byte 초과 시 LMS로 자동 발송됩니다." },
  LMS: { label: "LMS", tone: "pos", desc: "" },
  AD_SMS: { label: "광고문자", tone: "warn", desc: "광고성 문자. 맨 앞 (광고) 표기·080 무료수신거부 문구가 자동 보정되며, 수신거부 번호와 야간(21시~08시)에는 발송되지 않습니다." },
  PUSH: { label: "사내알림", tone: "slate", desc: "내부 업무알림은 친비즈 사내 알림으로 발송합니다. 문구는 [시스템설정]-[알람설정]에서 관리합니다." },
};

const LINK_TYPES = [
  { v: "WL", l: "웹링크" },
  { v: "DS", l: "배송조회" },
];

function Toggle({ on, onChange, label, disabled }: { on: boolean; onChange: (v: boolean) => void; label?: string; disabled?: boolean }) {
  return (
    <button type="button" disabled={disabled} onClick={() => onChange(!on)} className="inline-flex items-center gap-2 text-sm text-slate-300 disabled:opacity-50">
      <span className={`relative h-5 w-9 rounded-full transition ${on ? "bg-brand-500" : "bg-slate-600"}`}>
        <span className={`absolute top-0.5 h-4 w-4 rounded-full bg-white transition ${on ? "left-[18px]" : "left-0.5"}`} />
      </span>
      {label}
    </button>
  );
}

const render = (text: string, sample: Record<string, string>) =>
  Object.entries(sample).reduce((acc, [k, v]) => acc.split(k).join(v), text || "");

/** 광고문자 미리보기 보정 (BE AlimtalkService.adFormat 과 동일 규칙) */
const adFormat = (body: string, optout: string) => {
  let b = body.trim();
  if (b.startsWith("[광고]")) b = "(광고)" + b.slice(4);
  if (!b.startsWith("(광고)")) b = "(광고) " + b;
  const d = optout.replace(/\D/g, "");
  if (d && !b.replace(/\D/g, "").includes(d)) b += `\n무료수신거부 ${optout}`;
  return b;
};

const fmtPhone = (v: string) => {
  const d = (v || "").replace(/\D/g, "");
  if (d.length === 11) return `${d.slice(0, 3)}-${d.slice(3, 7)}-${d.slice(7)}`;
  if (d.length === 10) return d.startsWith("02") ? `${d.slice(0, 2)}-${d.slice(2, 6)}-${d.slice(6)}` : `${d.slice(0, 3)}-${d.slice(3, 6)}-${d.slice(6)}`;
  return d;
};

/** EUC-KR 기준 byte (한글 2byte) */
const byteLen = (s: string) => Array.from(s || "").reduce((n, c) => n + (c.charCodeAt(0) > 127 ? 2 : 1), 0);

const parseBtns = (json: string | null): Btn[] => {
  try {
    const a = JSON.parse(json || "[]");
    return Array.isArray(a) ? a.map((b) => ({ name: b.name || "", linkType: b.linkType || "WL", linkMo: b.linkMo || "", linkPc: b.linkPc || "" })) : [];
  } catch { return []; }
};

const chBadge = (ch: string) => {
  const c = CHANNEL[ch] ?? { label: ch, tone: "slate" as const };
  return <Badge tone={c.tone}>{c.label}</Badge>;
};

export default function AlimtalkSettings() {
  // ① 현황 / ② 계정
  const [stats, setStats] = useState<Stats | null>(null);
  const [cfg, setCfg] = useState<Config | null>(null);
  const [apikey, setApikey] = useState("");
  const [cfgMsg, setCfgMsg] = useState<string | null>(null);
  const [remain, setRemain] = useState<string | null>(null);

  // ③ 템플릿
  const [groups, setGroups] = useState<Group[]>([]);
  const [tpls, setTpls] = useState<Tpl[]>([]);
  const [btnsBy, setBtnsBy] = useState<Record<string, Btn[]>>({});
  const [group, setGroup] = useState("A");
  const [active, setActive] = useState("");
  const tpl = tpls.find((t) => t.eventCode === active) ?? null;
  const btns = btnsBy[active] ?? [];
  const setBtns = (fn: (p: Btn[]) => Btn[]) => setBtnsBy((m) => ({ ...m, [active]: fn(m[active] ?? []) }));
  const [tplMsg, setTplMsg] = useState<{ ok: boolean; text: string } | null>(null);
  const [saving, setSaving] = useState(false);
  const msgRef = useRef<HTMLTextAreaElement>(null);
  const [aligoList, setAligoList] = useState<AligoTpl[] | null>(null);
  const [aligoErr, setAligoErr] = useState<string | null>(null);

  // ④ 테스트 / ⑤ 이력
  const [testTo, setTestTo] = useState("");
  const [testMsg, setTestMsg] = useState<string | null>(null);
  const [testing, setTesting] = useState(false);
  const [logs, setLogs] = useState<Log[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [openLog, setOpenLog] = useState<number | null>(null);
  const [fCh, setFCh] = useState("");
  const [fCode, setFCode] = useState("");
  const [fRes, setFRes] = useState("");

  // ⑥ 수신거부
  const [optouts, setOptouts] = useState<Optout[]>([]);
  const [optPage, setOptPage] = useState(0);
  const [optPages, setOptPages] = useState(0);
  const [optQ, setOptQ] = useState("");
  const [optPhone, setOptPhone] = useState("");
  const [optSource, setOptSource] = useState("080");
  const [optMemo, setOptMemo] = useState("");
  const [optMsg, setOptMsg] = useState<{ ok: boolean; text: string } | null>(null);

  const loadStats = useCallback(async () => {
    const r = await apiGet<Stats>("/api/org/alimtalk/stats?days=30");
    if (r.ok && r.data) setStats(r.data);
  }, []);

  const loadLogs = useCallback(async (p: number, ch = fCh, code = fCode, res = fRes) => {
    const q = new URLSearchParams({ page: String(p), size: "10" });
    if (ch) q.set("channel", ch);
    if (code) q.set("code", code);
    if (res) q.set("result", res);
    const r = await apiGet<{ content: Log[]; totalPages: number }>(`/api/org/alimtalk/logs?${q}`);
    if (r.ok && r.data) { setLogs(r.data.content); setTotalPages(r.data.totalPages); setPage(p); }
  }, [fCh, fCode, fRes]);

  const loadOptouts = useCallback(async (p: number, q = optQ) => {
    const r = await apiGet<{ content: Optout[]; totalPages: number }>(`/api/org/alimtalk/optouts?page=${p}&q=${encodeURIComponent(q)}`);
    if (r.ok && r.data) { setOptouts(r.data.content); setOptPages(r.data.totalPages); setOptPage(p); }
  }, [optQ]);

  useEffect(() => {
    apiGet<Config>("/api/org/alimtalk/config").then((r) => { if (r.ok && r.data) setCfg(r.data); });
    apiGet<{ templates: Tpl[]; groups: Group[] }>("/api/org/alimtalk/templates").then((r) => {
      if (r.ok && r.data) {
        const list = r.data.templates;
        setTpls(list);
        setGroups(r.data.groups);
        setBtnsBy(Object.fromEntries(list.map((t) => [t.eventCode, parseBtns(t.buttonJson)])));
        setActive(list.find((t) => t.group === "A")?.eventCode ?? list[0]?.eventCode ?? "");
      }
    });
    loadStats();
    loadLogs(0, "", "", "");
    loadOptouts(0, "");
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // ── ② 계정 ──
  async function saveConfig() {
    if (!cfg) return;
    setCfgMsg(null);
    const r = await apiPut<{ message: string }>("/api/org/alimtalk/config", {
      apikey, userid: cfg.userid, senderkey: cfg.senderkey, sender: cfg.sender, testMode: cfg.testMode,
      optout080: cfg.optout080, paySchedule: cfg.paySchedule,
    });
    setCfgMsg(r.ok ? "저장되었습니다." : r.message || "저장 실패");
    if (r.ok) {
      setApikey("");
      const c = await apiGet<Config>("/api/org/alimtalk/config");
      if (c.ok && c.data) setCfg(c.data);
    }
  }

  async function loadRemain() {
    setRemain("조회 중…");
    const r = await apiGet<{ list?: Record<string, unknown> }>("/api/org/alimtalk/remain");
    if (!r.ok) { setRemain(r.message || "조회 실패"); return; }
    const l = r.data?.list || {};
    setRemain(Object.entries(l).map(([k, v]) => (typeof v === "number" ? `${k} ${v.toLocaleString("ko-KR")}` : `${k}: ${v}`)).join(" · ") || "응답 없음");
  }

  // ── ③ 템플릿 ──
  const setT = <K extends keyof Tpl>(k: K, v: Tpl[K]) =>
    setTpls((list) => list.map((t) => (t.eventCode === active ? { ...t, [k]: v } : t)));

  function pick(code: string) { setActive(code); setTplMsg(null); setTestMsg(null); }
  function pickGroup(g: string) {
    setGroup(g);
    const first = tpls.find((t) => t.group === g);
    if (first) pick(first.eventCode);
  }

  function insertVar(key: string) {
    if (!tpl) return;
    const el = msgRef.current;
    const s = el?.selectionStart ?? tpl.message.length;
    const e = el?.selectionEnd ?? s;
    const next = (tpl.message || "").slice(0, s) + key + (tpl.message || "").slice(e);
    setT("message", next);
    requestAnimationFrame(() => { el?.focus(); el?.setSelectionRange(s + key.length, s + key.length); });
  }

  const setBtn = (i: number, k: keyof Btn, v: string) => setBtns((p) => p.map((b, idx) => (idx === i ? { ...b, [k]: v } : b)));

  async function saveTpl() {
    if (!tpl) return;
    setSaving(true); setTplMsg(null);
    const r = await apiPut<{ message: string; template: Tpl }>(`/api/org/alimtalk/templates/${tpl.eventCode}`, {
      enabled: tpl.enabled, tplCode: tpl.tplCode, subject: tpl.subject, message: tpl.message,
      buttonJson: btns.length ? JSON.stringify(btns.filter((b) => b.name.trim())) : "",
      failover: tpl.failover, fsubject: tpl.fsubject, fmessage: tpl.fmessage,
    });
    setSaving(false);
    setTplMsg({ ok: r.ok, text: r.ok ? "저장되었습니다." : r.message || "저장 실패" });
    if (r.ok && r.data?.template) setTpls((list) => list.map((t) => (t.eventCode === active ? r.data!.template : t)));
  }

  async function openAligo() {
    setAligoErr(null); setAligoList([]);
    const r = await apiGet<{ list: AligoTpl[] }>("/api/org/alimtalk/aligo-templates");
    if (r.ok && r.data) setAligoList(r.data.list);
    else { setAligoList(null); setAligoErr(r.message || "불러오기 실패"); }
  }

  function applyAligo(a: AligoTpl) {
    setTpls((list) => list.map((t) => (t.eventCode === active ? { ...t, tplCode: a.tplCode, message: a.content, subject: t.subject || a.name } : t)));
    setBtns(() => a.buttons.filter((b) => b.linkType !== "AC").map((b) => ({ ...b })));
    setAligoList(null);
    setTplMsg({ ok: true, text: "템플릿을 불러왔습니다. [저장]을 눌러 반영하세요." });
  }

  // ── ④ 테스트 ──
  async function sendTest() {
    if (!tpl) return;
    setTesting(true); setTestMsg(null);
    const r = await apiPost<Log>("/api/org/alimtalk/test", { eventCode: tpl.eventCode, receiver: testTo });
    setTesting(false);
    if (!r.ok || !r.data) { setTestMsg(r.message || "발송 실패"); return; }
    const d = r.data;
    setTestMsg(d.result === "SUCCESS" ? `발송 성공${d.testMode === "Y" ? " (테스트모드 — 실제 수신 없음)" : ""}`
      : d.result === "SKIP" ? `미발송: ${d.resultMessage}` : `발송 실패: ${d.resultMessage} (code ${d.resultCode})`);
    loadLogs(0); loadStats();
  }

  // ── ⑥ 수신거부 ──
  async function addOptout() {
    setOptMsg(null);
    const r = await apiPost<{ message: string }>("/api/org/alimtalk/optouts", { phone: optPhone, source: optSource, memo: optMemo });
    setOptMsg({ ok: r.ok, text: r.data?.message ?? r.message ?? (r.ok ? "등록했습니다." : "등록 실패") });
    if (r.ok) { setOptPhone(""); setOptMemo(""); loadOptouts(0); }
  }
  async function removeOptout(o: Optout) {
    if (!confirm(`${o.phone} 번호의 수신거부를 해제할까요?\n광고 수신 재동의를 확인한 경우에만 해제하세요.`)) return;
    const r = await apiDelete<{ message: string }>(`/api/org/alimtalk/optouts/${o.id}`);
    setOptMsg({ ok: r.ok, text: r.data?.message ?? r.message ?? "" });
    if (r.ok) loadOptouts(optPage);
  }

  const resultBadge = (r: string) =>
    r === "SUCCESS" ? <Badge tone="pos">성공</Badge> : r === "SKIP" ? <Badge tone="warn">미발송</Badge> : <Badge tone="danger">실패</Badge>;

  const groupTpls = tpls.filter((t) => t.group === group);
  const isAlim = tpl?.channel === "ALIMTALK";
  const isPush = tpl?.channel === "PUSH";
  const isAd = tpl?.channel === "AD_SMS";
  const optout = fmtPhone(cfg?.optout080 || "");
  const sample = { ...(tpl?.sample ?? {}), ...(optout ? { "#{080수신거부번호}": optout } : {}) };
  const preview = tpl ? (isAd ? adFormat(render(tpl.message, sample), optout) : render(tpl.message, sample)) : "";
  const previewBytes = byteLen(preview);

  return (
    <div className="animate-float-up space-y-5">
      {/* 발송 원칙 + ① 발송 현황 */}
      <Card>
        <SectionTitle
          title="메시지 발송 현황 (최근 30일)"
          sub="알리고 규정: 알림톡은 고객의 행동(요청)에 따른 정보성 메시지만 보낼 수 있습니다. 가입권유·홍보·일방 공지는 문자/광고문자로 발송합니다."
          right={<button onClick={() => { loadStats(); loadLogs(0); }} className={subBtnCls}>새로고침</button>}
        />
        <div className="grid gap-3 sm:grid-cols-4">
          {[
            { l: "총 발송", v: stats?.total, c: "text-white" },
            { l: "발송 성공", v: stats?.success, c: "text-emerald-300" },
            { l: "발송 실패", v: stats?.fail, c: "text-red-300" },
            { l: "미발송(조건·설정)", v: stats?.skip, c: "text-amber-300" },
          ].map((k) => (
            <div key={k.l} className="rounded-xl bg-navy-800 px-4 py-3">
              <p className="text-xs text-slate-500">{k.l}</p>
              <p className={`mt-1 text-2xl font-extrabold ${k.c}`}>{(k.v ?? 0).toLocaleString("ko-KR")}<span className="ml-1 text-xs font-semibold text-slate-500">건</span></p>
            </div>
          ))}
        </div>
        {stats && Object.keys(stats.byChannel).length > 0 && (
          <div className="mt-3 flex flex-wrap gap-2 text-xs text-slate-400">
            {Object.entries(stats.byChannel).map(([ch, m]) => (
              <span key={ch} className="rounded-lg bg-navy-900 px-3 py-1.5">
                {CHANNEL[ch]?.label ?? ch} · 성공 {m.SUCCESS ?? 0} / 실패 {m.FAIL ?? 0} / 미발송 {m.SKIP ?? 0}
              </span>
            ))}
          </div>
        )}
        <p className="mt-3 text-xs text-slate-500">
          ※ 알림톡 실패 시 문자 대체발송(템플릿별 설정)은 알리고가 실패를 확인한 뒤에만 진행하므로 중복 수신되지 않습니다. 광고문자는 대체발송 대상에서 제외됩니다.
        </p>
      </Card>

      {/* ② 알리고 연동 계정 */}
      <Card>
        <SectionTitle
          title="알리고 연동 계정"
          sub="알림톡·문자 발송 대행사(알리고) API 정보입니다. 알리고 관리페이지에서 API Key 발급 · 발송 서버 IP 등록 · 발신번호 사전등록이 필요합니다."
          right={cfg && (
            <div className="flex gap-2">
              {cfg.ready ? <Badge tone="pos">알림톡 준비됨</Badge> : <Badge tone="warn">알림톡 설정 필요</Badge>}
              {cfg.smsReady ? <Badge tone="pos">문자 준비됨</Badge> : <Badge tone="warn">문자 설정 필요</Badge>}
              {cfg.optout080 ? <Badge tone="pos">광고문자 가능</Badge> : <Badge tone="warn">080 미설정</Badge>}
            </div>
          )}
        />
        {cfg && (
          <>
            <div className="grid gap-4 md:grid-cols-2">
              <div>
                <label className={labelCls}>API Key {cfg.apikeySet && <span className="text-slate-500">(저장됨: {cfg.apikeyMasked} · 변경 시에만 입력)</span>}</label>
                <input type="password" autoComplete="new-password" value={apikey} onChange={(e) => setApikey(e.target.value)}
                  placeholder={cfg.apikeySet ? "변경하지 않으려면 비워두세요" : "알리고 API Key"} className={inputCls} />
              </div>
              <div>
                <label className={labelCls}>알리고 사용자 ID</label>
                <input value={cfg.userid} onChange={(e) => setCfg({ ...cfg, userid: e.target.value })} className={inputCls} />
              </div>
              <div>
                <label className={labelCls}>발신프로필키 (senderkey · 알림톡 전용, 카카오 채널 연동 후 발급)</label>
                <input value={cfg.senderkey} onChange={(e) => setCfg({ ...cfg, senderkey: e.target.value })} className={inputCls} />
              </div>
              <div>
                <label className={labelCls}>발신번호 (알리고에 사전 등록·인증된 번호 · 알림톡/문자 공용)</label>
                <input value={cfg.sender} onChange={(e) => setCfg({ ...cfg, sender: e.target.value })} placeholder="0264120505" className={inputCls} />
              </div>
              <div>
                <label className={labelCls}>080 무료수신거부 번호 (광고문자 필수 · 알리고 080 서비스)</label>
                <input value={cfg.optout080} onChange={(e) => setCfg({ ...cfg, optout080: e.target.value })} placeholder="080-000-0000" className={inputCls} />
              </div>
              <div>
                <label className={labelCls}>지급예정일 안내 문구 (E03·E04 #{"{지급예정일}"})</label>
                <input value={cfg.paySchedule} onChange={(e) => setCfg({ ...cfg, paySchedule: e.target.value })} placeholder="예) 익월 10일" className={inputCls} />
              </div>
            </div>
            <div className="mt-4 flex flex-wrap items-center gap-4">
              <Toggle on={cfg.testMode === "Y"} onChange={(v) => setCfg({ ...cfg, testMode: v ? "Y" : "N" })}
                label="테스트모드 (알리고 testMode · 실제 발송/과금 없음)" />
              <button onClick={loadRemain} className={subBtnCls}>잔여 건수 조회</button>
              {remain && <span className="text-xs text-slate-400">{remain}</span>}
              <div className="ml-auto flex items-center gap-3">
                {cfgMsg && <span className="text-sm font-semibold text-brand-300">{cfgMsg}</span>}
                <button onClick={saveConfig} className={btnCls}>계정 저장</button>
              </div>
            </div>
          </>
        )}
      </Card>

      {/* ③ 템플릿 관리 */}
      <Card>
        <SectionTitle
          title="발송 템플릿 관리"
          sub="업무 흐름 기준 6개 그룹 · 24개 템플릿. 발송수단은 알리고 규정에 따라 고정되며, '미연동' 템플릿은 해당 업무 기능이 도입되면 자동발송이 연결됩니다."
        />
        <div className="mb-4 flex flex-wrap gap-2 border-b border-line pb-3">
          {groups.map((g) => {
            const on = tpls.filter((t) => t.group === g.code && t.enabled === "Y").length;
            return (
              <button key={g.code} type="button" onClick={() => pickGroup(g.code)}
                className={`rounded-lg px-4 py-2 text-sm font-bold transition ${g.code === group ? "bg-brand-600 text-white" : "bg-navy-800 text-slate-400 hover:text-white"}`}>
                {g.code}. {g.name}
                <span className={`ml-2 text-[10px] ${on ? "text-emerald-300" : "text-slate-500"}`}>사용 {on}</span>
              </button>
            );
          })}
        </div>

        <div className="grid gap-5 xl:grid-cols-[300px_1fr]">
          {/* 템플릿 목록 */}
          <div className="space-y-2">
            {groupTpls.map((t) => (
              <button key={t.eventCode} type="button" onClick={() => pick(t.eventCode)}
                className={`block w-full rounded-xl p-3 text-left transition ${t.eventCode === active ? "bg-brand-600/20 ring-1 ring-brand-500" : "bg-navy-800 hover:bg-navy-800/70"}`}>
                <div className="flex items-center gap-2">
                  <span className="font-mono text-xs font-bold text-brand-300">{t.eventCode}</span>
                  <span className="text-sm font-bold text-white">{t.eventName}</span>
                </div>
                <div className="mt-1.5 flex flex-wrap items-center gap-1.5">
                  {chBadge(t.channel)}
                  <span className="text-xs text-slate-400">→ {t.target}</span>
                  {t.channel !== "PUSH" && (t.wired ? <Badge tone="pos">자동연동</Badge> : <Badge tone="slate">미연동</Badge>)}
                  {t.channel !== "PUSH" && <span className={`text-[11px] font-semibold ${t.enabled === "Y" ? "text-emerald-300" : "text-slate-500"}`}>{t.enabled === "Y" ? "● 사용" : "○ 중지"}</span>}
                </div>
              </button>
            ))}
          </div>

          {/* 편집 */}
          {tpl && (
            <div>
              <div className="mb-4 rounded-xl border border-brand-500/30 bg-navy-900/60 px-4 py-3 text-sm">
                <div className="flex flex-wrap items-center gap-2">
                  <span className="font-mono font-bold text-brand-300">{tpl.eventCode}</span>
                  <span className="font-bold text-white">{tpl.eventName}</span>
                  {chBadge(tpl.channel)}
                  {!isPush && (tpl.wired ? <Badge tone="pos">자동연동</Badge> : <Badge tone="slate">미연동</Badge>)}
                  {!isPush && (
                    <div className="ml-auto">
                      <Toggle on={tpl.enabled === "Y"} onChange={(v) => setT("enabled", v ? "Y" : "N")} label={tpl.enabled === "Y" ? "발송 사용" : "발송 중지"} />
                    </div>
                  )}
                </div>
                <p className="mt-2 text-slate-300"><span className="font-semibold text-slate-400">발송 시점 · 대상</span> {tpl.trigger}</p>
                <p className="mt-1 text-xs text-slate-500">{CHANNEL[tpl.channel]?.desc}</p>
              </div>

              {isPush ? (
                <div className="rounded-xl bg-navy-800 p-5 text-sm text-slate-300">
                  관리매니저·센터·본부 대상 <b className="text-white">내부 업무알림</b>은 알림톡 승인 여부와 관계없이 친비즈 사내 알림으로 발송합니다.
                  고객정보는 알림 본문에 최소한으로만 포함하고, 관리자 페이지 로그인 후 확인하도록 운영합니다.
                  <a href="/master/settings/alarms" className="ml-2 font-bold text-brand-300 hover:underline">[알람설정] 바로가기 →</a>
                </div>
              ) : (
                <div className="grid gap-5 lg:grid-cols-[1fr_300px]">
                  <div className="space-y-4">
                    <div className="grid gap-4 md:grid-cols-2">
                      {isAlim && (
                        <div>
                          <label className={labelCls}>알리고 템플릿 코드 (tpl_code)</label>
                          <div className="flex gap-2">
                            <input value={tpl.tplCode || ""} onChange={(e) => setT("tplCode", e.target.value)} placeholder="예) TA_1234" className={inputCls} />
                            <button onClick={openAligo} className={`${subBtnCls} shrink-0`}>불러오기</button>
                          </div>
                        </div>
                      )}
                      <div className={isAlim ? "" : "md:col-span-2"}>
                        <label className={labelCls}>{isAlim ? "알림톡 제목 (관리용)" : "문자 제목 (LMS 제목 · 최대 44자)"}</label>
                        <input value={tpl.subject || ""} maxLength={isAlim ? 100 : 44} onChange={(e) => setT("subject", e.target.value)} className={inputCls} />
                      </div>
                    </div>

                    <div>
                      <div className="mb-1 flex items-center justify-between">
                        <label className={labelCls}>
                          본문 ({(tpl.message || "").length.toLocaleString()}자{isAlim ? " / 최대 1,000자" : ` · 발송 시 ${previewBytes.toLocaleString()}byte → ${isAd || previewBytes > 90 ? "LMS" : "SMS"}`})
                        </label>
                        {tpl.message !== tpl.defaultMessage && (
                          <button type="button" onClick={() => setT("message", tpl.defaultMessage)} className="text-xs font-semibold text-slate-400 hover:text-white">기획안 기본 문구로 되돌리기</button>
                        )}
                      </div>
                      <textarea ref={msgRef} rows={13} value={tpl.message || ""} maxLength={isAlim ? 1000 : 2000}
                        onChange={(e) => setT("message", e.target.value)} className={`${inputCls} font-mono leading-relaxed`} />
                      <div className="mt-2 flex flex-wrap gap-1.5">
                        {tpl.vars.map((v) => (
                          <button key={v.key} type="button" onClick={() => insertVar(v.key)} title={v.desc}
                            className="rounded-md bg-brand-500/10 px-2 py-1 text-xs font-semibold text-brand-300 ring-1 ring-brand-500/30 hover:bg-brand-500/20">
                            {v.key}
                          </button>
                        ))}
                        <span className="self-center text-xs text-slate-500">클릭하면 커서 위치에 삽입</span>
                      </div>
                      {isAlim && <p className="mt-2 text-xs text-amber-300/80">⚠ 알림톡 본문은 알리고에서 승인받은 템플릿과 글자 하나까지 동일해야 합니다. 변수만으로 구성된 문구, 채널 추가·앱 다운로드 유도, 혜택·광고 문구는 검수에서 반려됩니다.</p>}
                      {isAd && <p className="mt-2 text-xs text-amber-300/80">⚠ 발송 시 맨 앞 &quot;(광고)&quot; 표기와 080 무료수신거부 문구가 없으면 자동으로 보정됩니다. 수신자가 수신거부한 번호, 21시~08시에는 발송되지 않습니다.</p>}
                    </div>

                    {isAlim && (
                      <>
                        <div>
                          <div className="mb-2 flex items-center justify-between">
                            <label className={labelCls}>버튼 (최대 5개 · 메시지와 관련된 링크만 · 링크에 #{"{변수}"} 사용 가능)</label>
                            <button type="button" disabled={btns.length >= 5}
                              onClick={() => setBtns((p) => [...p, { name: "", linkType: "WL", linkMo: "", linkPc: "" }])} className={subBtnCls}>+ 버튼 추가</button>
                          </div>
                          {tpl.buttonHint && <p className="mb-2 text-xs text-slate-500">기획안 권장 버튼: <span className="text-slate-300">{tpl.buttonHint}</span></p>}
                          {btns.length === 0 && <p className="text-xs text-slate-500">버튼 없음</p>}
                          <div className="space-y-2">
                            {btns.map((b, i) => (
                              <div key={i} className="grid gap-2 rounded-lg bg-navy-800 p-3 md:grid-cols-[100px_1fr_1fr_1fr_auto]">
                                <select value={b.linkType} onChange={(e) => setBtn(i, "linkType", e.target.value)} className={inputCls}>
                                  {LINK_TYPES.map((t) => <option key={t.v} value={t.v}>{t.l}</option>)}
                                </select>
                                <input value={b.name} onChange={(e) => setBtn(i, "name", e.target.value)} placeholder="버튼명" className={inputCls} />
                                <input value={b.linkMo} disabled={b.linkType !== "WL"} onChange={(e) => setBtn(i, "linkMo", e.target.value)} placeholder="모바일 링크" className={inputCls} />
                                <input value={b.linkPc} disabled={b.linkType !== "WL"} onChange={(e) => setBtn(i, "linkPc", e.target.value)} placeholder="PC 링크(선택)" className={inputCls} />
                                <button type="button" onClick={() => setBtns((p) => p.filter((_, idx) => idx !== i))} className="px-2 text-xs font-semibold text-danger">삭제</button>
                              </div>
                            ))}
                          </div>
                        </div>

                        <div className="rounded-xl bg-navy-800 p-4">
                          <Toggle on={tpl.failover === "Y"} onChange={(v) => setT("failover", v ? "Y" : "N")}
                            label="알림톡 실패 시 문자(SMS/LMS)로 대체 발송 (동일한 정보성 내용)" />
                          {tpl.failover === "Y" && (
                            <div className="mt-3 grid gap-3">
                              <input value={tpl.fsubject || ""} onChange={(e) => setT("fsubject", e.target.value)} placeholder="대체문자 제목(LMS)" className={inputCls} />
                              <textarea rows={3} value={tpl.fmessage || ""} onChange={(e) => setT("fmessage", e.target.value)}
                                placeholder="비워두면 알림톡 본문으로 대체 발송" className={inputCls} />
                            </div>
                          )}
                        </div>
                      </>
                    )}

                    <div className="flex flex-wrap items-center justify-end gap-3">
                      {tplMsg && <span className={`text-sm font-semibold ${tplMsg.ok ? "text-brand-300" : "text-danger"}`}>{tplMsg.text}</span>}
                      <button onClick={saveTpl} disabled={saving} className={btnCls}>{saving ? "저장 중…" : "템플릿 저장"}</button>
                    </div>

                    {/* ④ 테스트 발송 */}
                    <div className="rounded-xl border border-line p-4">
                      <p className="mb-2 text-sm font-bold text-white">테스트 발송 · {tpl.eventCode}</p>
                      <p className="mb-3 text-xs text-slate-500">저장된 문구를 샘플 값으로 치환해 입력한 번호로 발송합니다. (발송 사용 상태 + 계정 설정 완료 시 · 광고문자는 수신거부·야간 제한 동일 적용)</p>
                      <div className="flex flex-wrap items-center gap-3">
                        <input value={testTo} onChange={(e) => setTestTo(e.target.value)} placeholder="수신 핸드폰번호 (010-0000-0000)" className={`${inputCls} max-w-xs`} />
                        <button onClick={sendTest} disabled={testing} className={subBtnCls}>{testing ? "발송 중…" : "테스트 발송"}</button>
                        {testMsg && <span className="text-sm font-semibold text-brand-300">{testMsg}</span>}
                      </div>
                    </div>
                  </div>

                  {/* 미리보기 */}
                  <div>
                    <p className={labelCls}>미리보기 (샘플 값 치환)</p>
                    {isAlim ? (
                      <div className="rounded-2xl bg-[#abc1d1] p-4">
                        <div className="mb-1 text-xs font-bold text-slate-700">친비즈</div>
                        <div className="overflow-hidden rounded-xl bg-white text-slate-900 shadow">
                          <div className="bg-[#fee500] px-3 py-2 text-xs font-bold">알림톡 도착</div>
                          <div className="whitespace-pre-wrap break-all px-3 py-3 text-[13px] leading-relaxed">
                            {preview || <span className="text-slate-400">본문을 입력하세요</span>}
                          </div>
                          {btns.filter((b) => b.name.trim()).map((b, i) => (
                            <div key={i} className="mx-3 mb-2 rounded-md bg-slate-100 py-2 text-center text-[13px] font-semibold">{b.name}</div>
                          ))}
                          <div className="h-1" />
                        </div>
                      </div>
                    ) : (
                      <div className="rounded-2xl bg-slate-200 p-4">
                        <div className="mb-1 text-xs font-bold text-slate-600">{fmtPhone(cfg?.sender || "") || "발신번호"} · {isAd || previewBytes > 90 ? "LMS" : "SMS"}</div>
                        <div className="rounded-2xl rounded-tl-sm bg-white px-3 py-3 text-slate-900 shadow">
                          {tpl.subject && (isAd || previewBytes > 90) && <p className="mb-1 text-[13px] font-bold">{tpl.subject}</p>}
                          <p className="whitespace-pre-wrap break-all text-[13px] leading-relaxed">{preview || <span className="text-slate-400">본문을 입력하세요</span>}</p>
                        </div>
                        {isAd && !optout && <p className="mt-2 text-xs font-semibold text-red-600">080 수신거부 번호가 설정되지 않아 발송할 수 없습니다.</p>}
                      </div>
                    )}
                    <ul className="mt-3 space-y-1 text-xs text-slate-500">
                      {tpl.vars.map((v) => <li key={v.key}><span className="text-brand-300">{v.key}</span> {v.desc}</li>)}
                    </ul>
                  </div>
                </div>
              )}
            </div>
          )}
        </div>
      </Card>

      {/* ⑤ 발송 이력 */}
      <Card>
        <SectionTitle title="발송 이력" sub="성공 · 실패 · 미발송(조건·설정 미비) 모두 기록됩니다. 수신번호는 마스킹 표시. 행을 누르면 실제 발송 본문을 확인할 수 있습니다." />
        <div className="mb-3 flex flex-wrap gap-2">
          <select value={fCh} onChange={(e) => { setFCh(e.target.value); loadLogs(0, e.target.value, fCode, fRes); }} className={`${inputCls} w-36`}>
            <option value="">전체 수단</option>
            <option value="ALIMTALK">알림톡</option>
            <option value="SMS">문자(SMS)</option>
            <option value="LMS">문자(LMS)</option>
            <option value="AD_SMS">광고문자</option>
          </select>
          <select value={fCode} onChange={(e) => { setFCode(e.target.value); loadLogs(0, fCh, e.target.value, fRes); }} className={`${inputCls} w-64`}>
            <option value="">전체 템플릿</option>
            {tpls.filter((t) => t.channel !== "PUSH").map((t) => <option key={t.eventCode} value={t.eventCode}>{t.eventCode} {t.eventName}</option>)}
          </select>
          <select value={fRes} onChange={(e) => { setFRes(e.target.value); loadLogs(0, fCh, fCode, e.target.value); }} className={`${inputCls} w-32`}>
            <option value="">전체 결과</option>
            <option value="SUCCESS">성공</option>
            <option value="FAIL">실패</option>
            <option value="SKIP">미발송</option>
          </select>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full min-w-[820px] text-sm">
            <thead>
              <tr className="border-b border-line text-left text-xs text-slate-500">
                <th className="py-2">일시</th><th>템플릿</th><th>수단</th><th>참조ID</th><th>수신</th><th>결과</th><th>내용</th>
              </tr>
            </thead>
            <tbody>
              {logs.length === 0 && <tr><td colSpan={7} className="py-6 text-center text-slate-500">발송 이력이 없습니다.</td></tr>}
              {logs.map((l) => (
                <Fragment key={l.id}>
                  <tr onClick={() => setOpenLog(openLog === l.id ? null : l.id)} className="cursor-pointer border-b border-line/50 text-slate-300 hover:bg-navy-800/60">
                    <td className="whitespace-nowrap py-2">{(l.createdAt || "").replace("T", " ").slice(0, 16)}</td>
                    <td className="whitespace-nowrap">
                      <span className="font-mono text-xs text-brand-300">{l.eventCode.length <= 3 ? l.eventCode : ""}</span> {l.eventName}
                      {l.refId == null && <span className="ml-1 text-xs text-slate-500">(테스트)</span>}
                      {l.testMode === "Y" && <span className="ml-1 text-xs text-warn">(T)</span>}
                    </td>
                    <td>{chBadge(l.channel)}</td>
                    <td>{l.refId ?? "-"}</td>
                    <td className="whitespace-nowrap">{l.recvName ? `${l.recvName} ` : ""}{l.receiver}</td>
                    <td>{resultBadge(l.result)}</td>
                    <td className="max-w-[240px] truncate text-xs text-slate-400">{l.resultMessage}</td>
                  </tr>
                  {openLog === l.id && (
                    <tr className="border-b border-line/50">
                      <td colSpan={7} className="whitespace-pre-wrap bg-navy-900/60 px-3 py-3 text-xs text-slate-300">{l.message || "(본문 없음)"}</td>
                    </tr>
                  )}
                </Fragment>
              ))}
            </tbody>
          </table>
        </div>
        {totalPages > 1 && (
          <div className="mt-3 flex flex-wrap justify-center gap-1">
            {Array.from({ length: totalPages }, (_, i) => (
              <button key={i} onClick={() => loadLogs(i)}
                className={`h-8 min-w-8 rounded-lg px-2 text-xs font-bold ${i === page ? "bg-brand-600 text-white" : "text-slate-400 hover:bg-navy-800"}`}>{i + 1}</button>
            ))}
          </div>
        )}
      </Card>

      {/* ⑥ 수신거부 관리 */}
      <Card>
        <SectionTitle title="광고 수신거부 관리" sub="등록된 번호는 광고문자(B01 추천 초대·F02 프로모션) 발송에서 즉시 제외됩니다. 080 무료수신거부로 접수된 번호를 등록하고, 재동의가 확인된 경우에만 해제하세요." />
        <div className="mb-4 grid gap-2 md:grid-cols-[200px_120px_1fr_auto]">
          <input value={optPhone} onChange={(e) => setOptPhone(e.target.value)} placeholder="핸드폰번호" className={inputCls} />
          <select value={optSource} onChange={(e) => setOptSource(e.target.value)} className={inputCls}>
            <option value="080">080 접수</option>
            <option value="ADMIN">직접 요청</option>
          </select>
          <input value={optMemo} onChange={(e) => setOptMemo(e.target.value)} placeholder="메모 (선택)" className={inputCls} />
          <button onClick={addOptout} className={btnCls}>수신거부 등록</button>
        </div>
        {optMsg && <p className={`mb-3 text-sm font-semibold ${optMsg.ok ? "text-brand-300" : "text-danger"}`}>{optMsg.text}</p>}
        <div className="mb-3 flex gap-2">
          <input value={optQ} onChange={(e) => setOptQ(e.target.value)} onKeyDown={(e) => { if (e.key === "Enter") loadOptouts(0); }} placeholder="번호 검색" className={`${inputCls} max-w-xs`} />
          <button onClick={() => loadOptouts(0)} className={subBtnCls}>검색</button>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full min-w-[600px] text-sm">
            <thead>
              <tr className="border-b border-line text-left text-xs text-slate-500">
                <th className="py-2">등록일시</th><th>번호</th><th>구분</th><th>메모</th><th>등록자</th><th />
              </tr>
            </thead>
            <tbody>
              {optouts.length === 0 && <tr><td colSpan={6} className="py-6 text-center text-slate-500">등록된 수신거부 번호가 없습니다.</td></tr>}
              {optouts.map((o) => (
                <tr key={o.id} className="border-b border-line/50 text-slate-300">
                  <td className="whitespace-nowrap py-2">{(o.createdAt || "").replace("T", " ").slice(0, 16)}</td>
                  <td>{o.phone}</td>
                  <td>{o.source === "080" ? <Badge tone="warn">080 접수</Badge> : <Badge tone="slate">직접 요청</Badge>}</td>
                  <td className="text-xs text-slate-400">{o.memo}</td>
                  <td className="text-xs text-slate-400">{o.createdBy}</td>
                  <td className="text-right"><button onClick={() => removeOptout(o)} className="text-xs font-semibold text-slate-400 hover:text-danger">해제</button></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        {optPages > 1 && (
          <div className="mt-3 flex justify-center gap-1">
            {Array.from({ length: optPages }, (_, i) => (
              <button key={i} onClick={() => loadOptouts(i)}
                className={`h-8 min-w-8 rounded-lg px-2 text-xs font-bold ${i === optPage ? "bg-brand-600 text-white" : "text-slate-400 hover:bg-navy-800"}`}>{i + 1}</button>
            ))}
          </div>
        )}
      </Card>

      {/* 알리고 템플릿 선택 모달 */}
      {(aligoList || aligoErr) && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4" onClick={() => { setAligoList(null); setAligoErr(null); }}>
          <div className="card max-h-[80vh] w-full max-w-2xl overflow-y-auto p-5" onClick={(e) => e.stopPropagation()}>
            <SectionTitle title="알리고 템플릿 불러오기" sub="승인(APR)된 템플릿을 선택하면 코드·본문·버튼이 채워집니다." />
            {aligoErr && <p className="text-sm text-danger">{aligoErr}</p>}
            {aligoList && aligoList.length === 0 && !aligoErr && <p className="text-sm text-slate-500">불러오는 중이거나 등록된 템플릿이 없습니다.</p>}
            <div className="space-y-2">
              {aligoList?.map((a) => (
                <button key={a.tplCode} onClick={() => applyAligo(a)} className="block w-full rounded-xl bg-navy-800 p-3 text-left hover:ring-1 hover:ring-brand-500">
                  <div className="mb-1 flex items-center gap-2 text-sm font-bold text-white">
                    {a.name} <span className="text-xs text-slate-500">{a.tplCode}</span>
                    {a.inspStatus === "APR" ? <Badge tone="pos">승인</Badge> : <Badge tone="warn">{a.inspStatus || "미승인"}</Badge>}
                  </div>
                  <p className="line-clamp-3 whitespace-pre-wrap text-xs text-slate-400">{a.content}</p>
                </button>
              ))}
            </div>
            <div className="mt-4 text-right">
              <button onClick={() => { setAligoList(null); setAligoErr(null); }} className={subBtnCls}>닫기</button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
