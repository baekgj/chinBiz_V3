"use client";

import { useRouter } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { apiGet, apiPost, apiPut, apiUpload, mediaUrl } from "@/lib/api";
import RichTextEditor from "@/components/RichTextEditor";
import DatePicker from "@/components/DatePicker";

export type ProductData = Record<string, unknown> & { id?: number };

type Cat = { id: number; level: string; name: string; parentId: number | null; status: string };
type Partner = { id: number; companyName: string };

const ROLE_FIELDS: { key: string; label: string }[] = [
  { key: "buzzReward", label: "1차 버즈회원" },
  { key: "chinkuReward", label: "상위 추천회원(친쿠)" },
  { key: "managerReward", label: "2차 관리매니저" },
  { key: "salesCenterReward", label: "소속센터" },
  { key: "mgmtCenterReward", label: "관리센터" },
  { key: "divisionReward", label: "총괄본부" },
  { key: "hqReward", label: "친비즈 본사" },
];

const LEVEL_LABEL: Record<string, string> = { LARGE: "대", MEDIUM: "중", SMALL: "소" };
const inputCls = "w-full rounded-lg border border-line bg-navy-950 px-3 py-2 text-sm text-white outline-none focus:border-brand-500 placeholder:text-slate-600";

// 택배비 설정 유형 (docs/34) — BE order/ShippingFee 와 동일 키
const SHIPPING_TYPES = [
  { key: "FREE", label: "택배비없음(무료)" },
  { key: "PER_QTY", label: "개별부과" },
  { key: "PER_ADDRESS", label: "배송지별부과" },
  { key: "PER_ADDRESS_QTY", label: "배송지별개별부과" },
];

export default function ProductForm({ mode, initial }: { mode: "new" | "edit"; initial?: ProductData }) {
  const router = useRouter();
  const [cats, setCats] = useState<Cat[]>([]);
  const [partners, setPartners] = useState<Partner[]>([]);
  const [notice, setNotice] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  const g = (k: string, d: unknown = "") => (initial?.[k] ?? d) as string | number;
  const [f, setF] = useState<Record<string, string>>({
    name: String(g("name")),
    rewardType: String(g("rewardType", "RATE")),
    salePrice: String(g("salePrice", 0)),
    totalAllowance: String(g("totalAllowance", 0)),
    categoryId: initial?.categoryId != null ? String(initial.categoryId) : "",
    partnerId: initial?.partnerId != null ? String(initial.partnerId) : "",
    image1: String(g("image1")), image2: String(g("image2")), image3: String(g("image3")),
    image4: String(g("image4")), image5: String(g("image5")),
    buzzReward: String(g("buzzReward", 0)), chinkuReward: String(g("chinkuReward", 0)),
    managerReward: String(g("managerReward", 0)), salesCenterReward: String(g("salesCenterReward", 0)),
    mgmtCenterReward: String(g("mgmtCenterReward", 0)), divisionReward: String(g("divisionReward", 0)),
    hqReward: String(g("hqReward", 0)),
    description: String(g("description")), installPolicy: String(g("installPolicy")), returnPolicy: String(g("returnPolicy")),
    descBuzz: String(g("descBuzz")), descManager: String(g("descManager")),
    descPartner: String(g("descPartner")), descAdmin: String(g("descAdmin")),
    // docs/25 확장
    videoUrl: String(g("videoUrl")),
    specEffect: String(g("specEffect")), salesTarget: String(g("salesTarget")),
    productFeature: String(g("productFeature")), processFlow: String(g("processFlow")),
    contractEndDate: initial?.contractEndDate ? String(initial.contractEndDate) : "",
    // docs/32 상품정보 · 검색노출(SEO)
    ...Object.fromEntries(SEO_FIELDS.map((s) => [s.key, initial?.[s.key] != null ? String(initial[s.key]) : ""])),
  });
  const [onSale, setOnSale] = useState<boolean>(initial?.onSale != null ? Boolean(initial.onSale) : true);
  const [installProduct, setInstallProduct] = useState<boolean>(Boolean(initial?.installProduct));
  const [simpleDelivery, setSimpleDelivery] = useState<boolean>(Boolean(initial?.simpleDelivery));
  const [cancelFeeFlag, setCancelFeeFlag] = useState<boolean>(Boolean(initial?.cancelFeeFlag));
  const [cancelAmount, setCancelAmount] = useState<string>(initial?.cancelAmount != null ? String(initial.cancelAmount) : "");
  // 택배비 설정 (docs/34)
  const [shippingType, setShippingType] = useState<string>(initial?.shippingType ? String(initial.shippingType) : "FREE");
  const [shippingUnitQty, setShippingUnitQty] = useState<string>(initial?.shippingUnitQty != null ? String(initial.shippingUnitQty) : "1");
  const [shippingFee, setShippingFee] = useState<string>(initial?.shippingFee ? String(initial.shippingFee) : "");
  const [popular, setPopular] = useState<boolean>(Boolean(initial?.popular));
  const [recommended, setRecommended] = useState<boolean>(Boolean(initial?.recommended));
  const [monthlyCare, setMonthlyCare] = useState<boolean>(Boolean(initial?.monthlyCare)); // 월관리상품 (docs/25)
  const [asSupport, setAsSupport] = useState<boolean>(Boolean(initial?.asSupport));       // AS지원상품 (docs/25)
  const [joinUrl, setJoinUrl] = useState<string>(initial?.joinUrl ? String(initial.joinUrl) : ""); // 월관리상품 회원가입 URL (docs/39)
  const [images, setImages] = useState<string[]>(() =>
    [initial?.image1, initial?.image2, initial?.image3, initial?.image4, initial?.image5]
      .map((v) => (v ? String(v) : "")).filter((v) => v !== ""),
  );
  const [uploading, setUploading] = useState(false);
  const [dragOver, setDragOver] = useState(false);
  const fileRef = useRef<HTMLInputElement>(null);

  // 카테고리 3단 cascade (대 → 중 → 소)
  const [catLarge, setCatLarge] = useState<number | "">("");
  const [catMedium, setCatMedium] = useState<number | "">("");
  const [catSmall, setCatSmall] = useState<number | "">("");
  const catDerived = useRef(false);

  const set = (k: string) => (v: string) => setF((p) => ({ ...p, [k]: v }));

  // 역할별 수당 실시간 합계
  const roleSumLive = ["buzzReward", "chinkuReward", "managerReward", "salesCenterReward", "mgmtCenterReward", "divisionReward", "hqReward"]
    .reduce((a, k) => a + (f[k] === "" ? 0 : Number(f[k])), 0);

  useEffect(() => {
    apiGet<Cat[]>("/api/categories").then((r) => { if (r.data) setCats(r.data); });
    apiGet<{ content: Partner[] }>("/api/partners?page=0&size=1000").then((r) => { if (r.data?.content) setPartners(r.data.content); });
  }, []);

  // 수정 모드: 저장된 categoryId 로 대/중/소 cascade 복원
  useEffect(() => {
    if (catDerived.current || cats.length === 0 || initial?.categoryId == null) return;
    catDerived.current = true;
    const cat = cats.find((c) => c.id === Number(initial.categoryId));
    if (!cat) return;
    if (cat.level === "LARGE") setCatLarge(cat.id);
    else if (cat.level === "MEDIUM") { setCatMedium(cat.id); setCatLarge(cat.parentId ?? ""); }
    else if (cat.level === "SMALL") {
      setCatSmall(cat.id);
      const med = cats.find((c) => c.id === cat.parentId);
      setCatMedium(med?.id ?? "");
      setCatLarge(med?.parentId ?? "");
    }
  }, [cats, initial]);

  const larges = cats.filter((c) => c.level === "LARGE");
  const mediums = cats.filter((c) => c.level === "MEDIUM" && c.parentId === catLarge);
  const smalls = cats.filter((c) => c.level === "SMALL" && c.parentId === catMedium);
  const categoryId = catSmall || catMedium || catLarge || "";

  const isRate = f.rewardType === "RATE";
  const unit = isRate ? "%" : "원";

  async function handleFiles(list: FileList | null) {
    if (!list) return;
    const files = Array.from(list).filter((f) => f.type.startsWith("image/"));
    if (files.length === 0) return;
    setNotice(null);
    const remaining = 5 - images.length;
    if (remaining <= 0) { setNotice("이미지는 최대 5개까지 등록할 수 있습니다."); return; }
    const toUpload = files.slice(0, remaining);
    if (files.length > remaining) setNotice(`이미지는 최대 5개까지 등록할 수 있어 ${remaining}개만 추가합니다.`);
    setUploading(true);
    for (const file of toUpload) {
      const res = await apiUpload<{ url: string }>("/api/uploads", file);
      if (res.ok && res.data?.url) setImages((p) => (p.length >= 5 ? p : [...p, res.data!.url]));
      else setNotice(res.message ?? "이미지 업로드에 실패했습니다.");
    }
    setUploading(false);
  }

  async function onSubmit(ev: React.FormEvent) {
    ev.preventDefault();
    setNotice(null);
    if (!f.name.trim()) { setNotice("상품명을 입력해 주세요."); return; }
    if (f.contractEndDate && f.contractEndDate < new Date().toLocaleDateString("sv-SE")) { setNotice("계약(영업) 종료일은 오늘 이후로 선택해 주세요."); return; }
    if (monthlyCare && joinUrl.trim() && !/^https?:\/\/\S+$/i.test(joinUrl.trim())) { setNotice("회원가입 페이지 URL은 http:// 또는 https:// 로 시작해야 합니다."); return; }
    const num = (s: string) => (s === "" ? 0 : Number(s));
    // 역할별 수당 합계 검증
    const roleSum = ["buzzReward", "chinkuReward", "managerReward", "salesCenterReward", "mgmtCenterReward", "divisionReward", "hqReward"]
      .reduce((a, k) => a + num(f[k]), 0);
    if (f.rewardType === "RATE") {
      if (roleSum !== 100) { setNotice(`비율 유형: 역할별 수당 합계가 100%가 아닙니다. (현재 ${roleSum}%)`); return; }
    } else {
      const total = num(f.totalAllowance);
      if (roleSum !== total) {
        setNotice(`고정 유형: 역할별 수당 합계(₩${roleSum.toLocaleString("ko-KR")})가 총수당(₩${total.toLocaleString("ko-KR")})과 일치하지 않습니다.`);
        return;
      }
    }
    setSaving(true);
    const payload: Record<string, unknown> = {
      name: f.name, rewardType: f.rewardType, salePrice: num(f.salePrice), totalAllowance: num(f.totalAllowance),
      categoryId: categoryId ? Number(categoryId) : null, partnerId: f.partnerId ? Number(f.partnerId) : null,
      image1: images[0] ?? "", image2: images[1] ?? "", image3: images[2] ?? "", image4: images[3] ?? "", image5: images[4] ?? "",
      buzzReward: num(f.buzzReward), chinkuReward: num(f.chinkuReward), managerReward: num(f.managerReward),
      salesCenterReward: num(f.salesCenterReward), mgmtCenterReward: num(f.mgmtCenterReward),
      divisionReward: num(f.divisionReward), hqReward: num(f.hqReward),
      description: f.description, installPolicy: f.installPolicy, returnPolicy: f.returnPolicy, onSale,
      descBuzz: f.descBuzz, descManager: f.descManager, descPartner: f.descPartner, descAdmin: f.descAdmin,
      contractEndDate: f.contractEndDate || null, installProduct, simpleDelivery,
      cancelFeeFlag, cancelAmount: cancelFeeFlag ? Number(cancelAmount || 0) : 0,
      popular, recommended,
      // docs/34 택배비 설정
      shippingType,
      shippingUnitQty: Math.max(1, Number(shippingUnitQty || 1)),
      shippingFee: shippingType === "FREE" ? 0 : Number(shippingFee || 0),
      // docs/25 확장
      monthlyCare, asSupport, videoUrl: f.videoUrl,
      joinUrl: monthlyCare ? joinUrl.trim() : "", // 월관리상품 → 홈 [등록하기] 이동 URL (docs/39)
      specEffect: f.specEffect, salesTarget: f.salesTarget, productFeature: f.productFeature, processFlow: f.processFlow,
      // docs/32 상품정보 · SEO
      ...Object.fromEntries(SEO_FIELDS.map((s) => [s.key, f[s.key] ?? ""])),
    };
    const res = mode === "new" ? await apiPost("/api/products", payload) : await apiPut(`/api/products/${initial?.id}`, payload);
    setSaving(false);
    if (res.ok) router.push("/master/products");
    else setNotice(res.message ?? "저장에 실패했습니다.");
  }

  return (
    <form onSubmit={onSubmit} className="space-y-5">
      {/* 기본 정보 */}
      <section className="card p-5">
        <h3 className="mb-3 text-sm font-black text-white">기본 정보</h3>
        <div className="grid gap-4 sm:grid-cols-2">
          <label className="sm:col-span-2 block">
            <span className="text-xs font-semibold text-slate-400">상품명 *</span>
            <input className={`mt-1 ${inputCls}`} value={f.name} onChange={(e) => set("name")(e.target.value)} placeholder="상품명" />
          </label>
          <label className="block">
            <span className="text-xs font-semibold text-slate-400">수당 유형</span>
            <div className="mt-1 flex gap-2">
              {(["RATE", "FIXED"] as const).map((t) => (
                <button type="button" key={t} onClick={() => set("rewardType")(t)}
                  className={`flex-1 rounded-lg border px-3 py-2 text-sm font-semibold ${f.rewardType === t ? "border-brand-500 bg-brand-600/20 text-white" : "border-line text-slate-400 hover:bg-navy-800"}`}>
                  {t === "RATE" ? "비율 (RATE)" : "고정 (FIXED)"}
                </button>
              ))}
            </div>
          </label>
          <label className="block">
            <span className="text-xs font-semibold text-slate-400">판매여부</span>
            <div className="mt-1 flex gap-2">
              <button type="button" onClick={() => setOnSale(true)}
                className={`flex-1 rounded-lg border px-3 py-2 text-sm font-semibold ${onSale ? "border-pos/50 bg-pos/15 text-pos" : "border-line text-slate-400 hover:bg-navy-800"}`}>판매중</button>
              <button type="button" onClick={() => setOnSale(false)}
                className={`flex-1 rounded-lg border px-3 py-2 text-sm font-semibold ${!onSale ? "border-danger/50 bg-danger/15 text-danger" : "border-line text-slate-400 hover:bg-navy-800"}`}>판매중지</button>
            </div>
          </label>
          <label className="block">
            <span className="text-xs font-semibold text-slate-400">{monthlyCare ? "월회비" : "판매가"} (원)</span>
            <input type="number" className={`mt-1 ${inputCls}`} value={f.salePrice} onChange={(e) => set("salePrice")(e.target.value)} />
          </label>
          <label className="block">
            <span className="text-xs font-semibold text-slate-400">총수당 (원)</span>
            <input type="number" className={`mt-1 ${inputCls}`} value={f.totalAllowance} onChange={(e) => set("totalAllowance")(e.target.value)} />
          </label>
          <label className="block">
            <span className="text-xs font-semibold text-slate-400">계약(영업) 종료일</span>
            <div className="mt-1"><DatePicker variant="dark" value={f.contractEndDate} min={new Date().toLocaleDateString("sv-SE")} onChange={set("contractEndDate")} placeholder="종료일 선택 (상시 판매 시 비움)" /></div>
            <span className="mt-1 block text-[11px] text-slate-500">미지정 시 상시 판매 (마켓에 D-day 미표시)</span>
          </label>
          <label className="block">
            <span className="text-xs font-semibold text-slate-400">설치상품 여부</span>
            <button type="button" onClick={() => setInstallProduct((v) => !v)}
              className={`mt-1 flex w-full items-center gap-2 rounded-lg border px-3 py-2 text-sm font-semibold ${installProduct ? "border-brand-500 bg-brand-600/20 text-white" : "border-line text-slate-400 hover:bg-navy-800"}`}>
              <span className={`grid h-5 w-5 place-items-center rounded border ${installProduct ? "border-brand-400 bg-brand-500 text-white" : "border-line text-transparent"}`}>✓</span>
              {installProduct ? "설치상품 (방문 설치형)" : "일반상품"}
            </button>
          </label>
          <label className="block">
            <span className="text-xs font-semibold text-slate-400">단순배송상품 여부</span>
            <button type="button" onClick={() => setSimpleDelivery((v) => !v)}
              className={`mt-1 flex w-full items-center gap-2 rounded-lg border px-3 py-2 text-sm font-semibold ${simpleDelivery ? "border-brand-500 bg-brand-600/20 text-white" : "border-line text-slate-400 hover:bg-navy-800"}`}>
              <span className={`grid h-5 w-5 place-items-center rounded border ${simpleDelivery ? "border-brand-400 bg-brand-500 text-white" : "border-line text-transparent"}`}>✓</span>
              {simpleDelivery ? "단순배송상품 (관리마켓·교육 제외)" : "단순배송 아님"}
            </button>
          </label>
          <label className="block">
            <span className="text-xs font-semibold text-slate-400">취소 시 매니저 보전비</span>
            <button type="button" onClick={() => setCancelFeeFlag((v) => !v)}
              className={`mt-1 flex w-full items-center gap-2 rounded-lg border px-3 py-2 text-sm font-semibold ${cancelFeeFlag ? "border-amber-400 bg-amber-500/20 text-amber-300" : "border-line text-slate-400 hover:bg-navy-800"}`}>
              <span className={`grid h-5 w-5 place-items-center rounded border ${cancelFeeFlag ? "border-amber-400 bg-amber-500 text-white" : "border-line text-transparent"}`}>✓</span>
              {cancelFeeFlag ? "취소 시 매니저 보전비 있음" : "보전비 없음"}
            </button>
          </label>
          {cancelFeeFlag && (
            <label className="block">
              <span className="text-xs font-semibold text-slate-400">취소비용 (매니저 보전비, 원)</span>
              <input type="number" min={0} value={cancelAmount} onChange={(e) => setCancelAmount(e.target.value)}
                placeholder="예: 50000"
                className="mt-1 w-full rounded-lg border border-line bg-navy-900 px-3 py-2 text-sm text-white outline-none focus:border-brand-500" />
            </label>
          )}
          {/* 택배비 설정 (docs/34) — HOME 구매하기 결제금액에 합산 */}
          <div className="sm:col-span-2">
            <span className="text-xs font-semibold text-slate-400">택배비 설정</span>
            <div className="mt-1 grid grid-cols-2 gap-2 sm:grid-cols-4">
              {SHIPPING_TYPES.map((t) => (
                <button type="button" key={t.key} onClick={() => setShippingType(t.key)}
                  className={`rounded-lg border px-3 py-2 text-sm font-semibold ${shippingType === t.key ? "border-brand-500 bg-brand-600/20 text-white" : "border-line text-slate-400 hover:bg-navy-800"}`}>
                  {t.label}
                </button>
              ))}
            </div>
            <div className="mt-2 flex flex-wrap items-center gap-1.5 rounded-lg border border-line bg-navy-900/60 px-3 py-2.5 text-sm text-slate-300">
              {shippingType === "FREE" && <span>택배비 <b className="text-white">0원</b> (무료배송)</span>}
              {shippingType === "PER_ADDRESS" && <span>한 배송지당</span>}
              {(shippingType === "PER_QTY" || shippingType === "PER_ADDRESS_QTY") && (
                <>
                  {shippingType === "PER_ADDRESS_QTY" && <span>한 배송지당</span>}
                  <input type="number" min={1} value={shippingUnitQty} onChange={(e) => setShippingUnitQty(e.target.value)} className={`w-16 rounded-lg border border-line bg-navy-900 px-2 py-1.5 text-center text-sm text-white outline-none focus:border-brand-500`} />
                  <span>개 상품당</span>
                </>
              )}
              {shippingType !== "FREE" && (
                <>
                  <span>택배비</span>
                  <input type="number" min={0} value={shippingFee} onChange={(e) => setShippingFee(e.target.value)} placeholder="예: 3000" className={`w-28 rounded-lg border border-line bg-navy-900 px-2 py-1.5 text-center text-sm text-white outline-none focus:border-brand-500`} />
                  <span>원 부과</span>
                </>
              )}
            </div>
          </div>
          <div className="sm:col-span-2">
            <span className="text-xs font-semibold text-slate-400">상품 특성 <span className="font-normal text-slate-500">(중복 선택 가능)</span></span>
            <div className="mt-1 flex gap-2">
              <button type="button" onClick={() => setMonthlyCare((v) => !v)}
                className={`rounded-lg border px-4 py-2 text-sm font-semibold ${monthlyCare ? "border-brand-400 bg-brand-600/25 text-brand-200" : "border-line text-slate-400 hover:bg-navy-800"}`}>
                {monthlyCare ? "✓ 월관리상품" : "월관리상품"}
              </button>
              <button type="button" onClick={() => setAsSupport((v) => !v)}
                className={`rounded-lg border px-4 py-2 text-sm font-semibold ${asSupport ? "border-brand-400 bg-brand-600/25 text-brand-200" : "border-line text-slate-400 hover:bg-navy-800"}`}>
                {asSupport ? "✓ AS지원상품" : "AS지원상품"}
              </button>
            </div>
            {monthlyCare && (
              <label className="mt-3 block">
                <span className="text-xs font-semibold text-slate-400">회원가입 페이지 URL <span className="font-normal text-slate-500">(월관리상품 · 홈 상품상세 [등록하기] 클릭 시 이동)</span></span>
                <input type="url" value={joinUrl} onChange={(e) => setJoinUrl(e.target.value)} placeholder="https://www.example.com/join"
                  className="mt-1 w-full rounded-lg border border-line bg-navy-900 px-3 py-2 text-sm text-white outline-none focus:border-brand-500" />
              </label>
            )}
          </div>
          <div className="sm:col-span-2">
            <span className="text-xs font-semibold text-slate-400">키워드 태그 <span className="font-normal text-slate-500">(마켓 배지 · 중복 선택 가능)</span></span>
            <div className="mt-1 flex gap-2">
              <button type="button" onClick={() => setPopular((v) => !v)}
                className={`rounded-lg border px-4 py-2 text-sm font-semibold ${popular ? "border-amber-400 bg-amber-500/20 text-amber-300" : "border-line text-slate-400 hover:bg-navy-800"}`}>
                {popular ? "★ 인기" : "인기"}
              </button>
              <button type="button" onClick={() => setRecommended((v) => !v)}
                className={`rounded-lg border px-4 py-2 text-sm font-semibold ${recommended ? "border-brand-400 bg-brand-600/25 text-brand-200" : "border-line text-slate-400 hover:bg-navy-800"}`}>
                {recommended ? "✓ 추천" : "추천"}
              </button>
            </div>
          </div>
          <div className="sm:col-span-2">
            <span className="text-xs font-semibold text-slate-400">카테고리 (대 → 중 → 소)</span>
            <div className="mt-1 grid grid-cols-1 gap-2 sm:grid-cols-3">
              <select className={inputCls} value={catLarge} onChange={(e) => { const v = e.target.value ? Number(e.target.value) : ""; setCatLarge(v); setCatMedium(""); setCatSmall(""); }}>
                <option value="">대분류 선택</option>
                {larges.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
              </select>
              <select className={inputCls} value={catMedium} disabled={catLarge === ""} onChange={(e) => { const v = e.target.value ? Number(e.target.value) : ""; setCatMedium(v); setCatSmall(""); }}>
                <option value="">{catLarge === "" ? "대분류 먼저" : mediums.length ? "중분류 선택" : "중분류 없음"}</option>
                {mediums.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
              </select>
              <select className={inputCls} value={catSmall} disabled={catMedium === ""} onChange={(e) => setCatSmall(e.target.value ? Number(e.target.value) : "")}>
                <option value="">{catMedium === "" ? "중분류 먼저" : smalls.length ? "소분류 선택" : "소분류 없음"}</option>
                {smalls.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
              </select>
            </div>
          </div>
          <label className="block">
            <span className="text-xs font-semibold text-slate-400">파트너사</span>
            <select className={`mt-1 ${inputCls}`} value={f.partnerId} onChange={(e) => set("partnerId")(e.target.value)}>
              <option value="">선택</option>
              {partners.map((p) => <option key={p.id} value={p.id}>{p.companyName}</option>)}
            </select>
          </label>
        </div>
      </section>

      {/* 역할별 수당 */}
      <section className="card p-5">
        <h3 className="mb-1 text-sm font-black text-white">역할별 수당 <span className="text-xs font-medium text-slate-500">(단위: {unit})</span></h3>
        <p className="mb-3 text-xs text-slate-500">7주체 배분 — {isRate ? "총수당 대비 비율(%)" : "고정 금액(원)"}</p>
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          {ROLE_FIELDS.map((r) => (
            <label key={r.key} className="block">
              <span className="text-xs font-semibold text-slate-400">{r.label}</span>
              <div className="mt-1 flex items-center gap-1">
                <input type="number" className={inputCls} value={f[r.key]} onChange={(e) => set(r.key)(e.target.value)} />
                <span className="text-xs text-slate-500">{unit}</span>
              </div>
            </label>
          ))}
        </div>
        {/* 실시간 합계 검증 안내 */}
        {(() => {
          const target = isRate ? 100 : (f.totalAllowance === "" ? 0 : Number(f.totalAllowance));
          const okSum = roleSumLive === target;
          const fmt = (n: number) => isRate ? `${n}%` : `₩${n.toLocaleString("ko-KR")}`;
          return (
            <p className={`mt-3 rounded-lg px-3 py-2 text-xs font-bold ${okSum ? "bg-pos/10 text-pos ring-1 ring-pos/30" : "bg-danger/10 text-danger ring-1 ring-danger/30"}`}>
              {okSum ? "✓ 합계 일치" : "⚠ 합계 불일치"} — 역할별 수당 합계 {fmt(roleSumLive)} / {isRate ? "필요 100%" : `총수당 ${fmt(target)}`}
            </p>
          );
        })()}
      </section>

      {/* 이미지 (파일 업로드 / 드래그 앤 드롭, 최대 5개) */}
      <section className="card p-5">
        <h3 className="text-sm font-black text-white">상품 이미지 <span className="text-xs font-medium text-slate-500">({images.length}/5)</span></h3>
        <p className="mb-3 text-xs text-slate-500">이미지 파일을 드래그 & 드롭하거나 [파일 선택]으로 업로드합니다 (최대 5개)</p>

        <div
          onDragOver={(e) => { e.preventDefault(); setDragOver(true); }}
          onDragLeave={() => setDragOver(false)}
          onDrop={(e) => { e.preventDefault(); setDragOver(false); handleFiles(e.dataTransfer.files); }}
          className={`rounded-xl border-2 border-dashed p-6 text-center transition-colors ${dragOver ? "border-brand-500 bg-brand-600/10" : "border-line"} ${images.length >= 5 ? "opacity-50" : ""}`}
        >
          <p className="text-sm text-slate-300">이미지를 여기에 드래그 & 드롭</p>
          <p className="mt-0.5 text-xs text-slate-500">또는</p>
          <button type="button" disabled={images.length >= 5 || uploading} onClick={() => fileRef.current?.click()}
            className="mt-2 rounded-lg border border-brand-500 px-4 py-1.5 text-xs font-bold text-brand-400 hover:bg-brand-600/15 disabled:opacity-40">
            {uploading ? "업로드 중…" : images.length >= 5 ? "최대 5개" : "파일 선택"}
          </button>
          <input ref={fileRef} type="file" accept="image/*" multiple hidden
            onChange={(e) => { handleFiles(e.target.files); e.currentTarget.value = ""; }} />
        </div>

        {images.length > 0 && (
          <div className="mt-3 grid grid-cols-3 gap-3 sm:grid-cols-5">
            {images.map((url, i) => (
              <div key={i} className="relative overflow-hidden rounded-lg border border-line bg-navy-950">
                {/* eslint-disable-next-line @next/next/no-img-element */}
                <img src={mediaUrl(url)} alt={`상품 이미지 ${i + 1}`} className="h-24 w-full object-cover" />
                <button type="button" onClick={() => setImages((p) => p.filter((_, idx) => idx !== i))}
                  className="absolute right-1 top-1 grid h-6 w-6 place-items-center rounded-md bg-black/60 text-sm text-white hover:bg-danger">×</button>
              </div>
            ))}
          </div>
        )}
      </section>

      {/* 설명/규정 */}
      <section className="card p-5">
        <h3 className="mb-3 text-sm font-black text-white">상품 설명 및 규정</h3>
        <div className="space-y-4">
          {/* 상품영상 URL — 상품설명 위 (docs/25) */}
          <label className="block">
            <span className="text-xs font-semibold text-slate-400">상품영상 URL <span className="font-normal text-slate-500">(YouTube 등 · 상세화면 자동재생)</span></span>
            <input className={`mt-1 ${inputCls}`} value={f.videoUrl} onChange={(e) => set("videoUrl")(e.target.value)} placeholder="https://youtu.be/..." />
          </label>
          <div className="block">
            <span className="text-xs font-semibold text-slate-400">상품 설명 (대상별 분리 등록)</span>
            <DescTabs f={f} set={set} />
          </div>
          {/* 확장 상세 4종 — 상품설명 아래, 에디터 (docs/25) */}
          {([
            ["specEffect", "핵심스펙/효과"],
            ["salesTarget", "영업대상"],
            ["productFeature", "상품특성"],
            ["processFlow", "처리프로세스"],
          ] as const).map(([key, label]) => (
            <div key={key} className="block">
              <span className="text-xs font-semibold text-slate-400">{label}</span>
              <div className="mt-1">
                <RichTextEditor key={key} theme="dark" value={f[key] ?? ""} onChange={set(key)} placeholder={label} />
              </div>
            </div>
          ))}
          <div className="grid gap-4 sm:grid-cols-2">
            <label className="block">
              <span className="text-xs font-semibold text-slate-400">설치 규정</span>
              <textarea rows={3} className={`mt-1 ${inputCls}`} value={f.installPolicy} onChange={(e) => set("installPolicy")(e.target.value)} placeholder="예: 배정 후 24h 내 상담, 5일 내 설치" />
            </label>
            <label className="block">
              <span className="text-xs font-semibold text-slate-400">반품/취소 규정</span>
              <textarea rows={3} className={`mt-1 ${inputCls}`} value={f.returnPolicy} onChange={(e) => set("returnPolicy")(e.target.value)} placeholder="예: 설치 단계 취소 시 실비 보전" />
            </label>
          </div>
        </div>
      </section>

      {/* 상품정보 · 검색노출(SEO) — HOME 상품상세 [상품 정보] 표 + 메타태그/구조화 데이터 (docs/32) */}
      <section className="card p-5">
        <h3 className="text-sm font-black text-white">상품정보 · 검색노출(SEO)</h3>
        <p className="mb-3 mt-1 text-xs text-slate-500">입력한 정보는 HOME 상품상세 화면의 [상품 정보]와 네이버·구글 검색 노출(메타태그·구조화 데이터)에 사용됩니다. 미입력 항목은 노출되지 않습니다.</p>
        <div className="grid gap-4 sm:grid-cols-2">
          {SEO_FIELDS.map((s) => (
            <label key={s.key} className={`block ${s.wide ? "sm:col-span-2" : ""}`}>
              <span className="text-xs font-semibold text-slate-400">{s.label}{s.note && <span className="font-normal text-slate-500"> ({s.note})</span>}</span>
              {s.wide ? (
                <textarea rows={2} maxLength={s.max} className={`mt-1 ${inputCls}`} value={f[s.key] ?? ""} onChange={(e) => set(s.key)(e.target.value)} placeholder={s.placeholder} />
              ) : (
                <input maxLength={s.max} className={`mt-1 ${inputCls}`} value={f[s.key] ?? ""} onChange={(e) => set(s.key)(e.target.value)} placeholder={s.placeholder} />
              )}
            </label>
          ))}
        </div>
      </section>

      {notice && <div className="rounded-lg border border-danger/40 bg-danger/10 px-4 py-3 text-sm text-danger">{notice}</div>}

      <div className="flex justify-end gap-2">
        <button type="button" onClick={() => router.push("/master/products")} className="rounded-xl border border-line px-5 py-2.5 text-sm font-semibold text-slate-300 hover:bg-navy-800">취소</button>
        <button type="submit" disabled={saving} className="rounded-xl bg-brand-600 px-6 py-2.5 text-sm font-bold text-white hover:bg-brand-500 disabled:opacity-60">
          {saving ? "저장 중…" : mode === "new" ? "상품 등록" : "변경 저장"}
        </button>
      </div>
    </form>
  );
}

// 상품정보 고시 + SEO 입력 항목 (docs/32) — BE product 컬럼과 1:1
const SEO_FIELDS: { key: string; label: string; placeholder: string; max: number; note?: string; wide?: boolean }[] = [
  { key: "brand", label: "브랜드", placeholder: "예: KYC", max: 100 },
  { key: "modelName", label: "모델명", placeholder: "예: KYC-450", max: 100 },
  { key: "manufacturer", label: "제조사", placeholder: "예: (주)케이와이씨테크", max: 100 },
  { key: "origin", label: "원산지", placeholder: "예: 대한민국", max: 100 },
  { key: "specSize", label: "규격 / 크기 · 용량", placeholder: "예: 600×700×1,450mm / 220V", max: 255, wide: true },
  { key: "seoTitle", label: "검색 노출 제목", note: "미입력 시 상품명", placeholder: "예: 즉석 자동제면기 KYC-450 | 친비즈", max: 150, wide: true },
  { key: "seoDescription", label: "검색 노출 설명", note: "80~160자 권장 · 미입력 시 상품설명 요약", placeholder: "검색 결과에 표시될 상품 소개 문구", max: 500, wide: true },
  { key: "seoKeywords", label: "검색 키워드", note: "콤마(,) 구분", placeholder: "예: 제면기, 자동제면기, 업소용 제면기", max: 500, wide: true },
];

const DESC_TABS: { key: string; label: string; note: string }[] = [
  { key: "description", label: "비로그인 전용", note: "홈(비로그인) 상품 상세·목록 요약에 노출" },
  { key: "descBuzz", label: "버즈회원 전용", note: "버즈admin [상품마켓] [상세보기]에 노출" },
  { key: "descManager", label: "매니저회원 전용", note: "매니저admin [관리마켓] [상세보기]에 노출" },
  { key: "descPartner", label: "파트너 전용", note: "파트너admin [상품관리] [상품수정]에 노출" },
  { key: "descAdmin", label: "관리자 전용", note: "본사 관리자 열람용" },
];

function DescTabs({ f, set }: { f: Record<string, string>; set: (k: string) => (v: string) => void }) {
  const [tab, setTab] = useState("descBuzz");
  const cur = DESC_TABS.find((t) => t.key === tab)!;
  return (
    <div className="mt-1">
      <div className="flex flex-wrap gap-1 rounded-lg bg-navy-950 p-1 ring-1 ring-line">
        {DESC_TABS.map((t) => (
          <button key={t.key} type="button" onClick={() => setTab(t.key)}
            className={`rounded-md px-3 py-1.5 text-xs font-bold transition-colors ${tab === t.key ? "bg-brand-600 text-white" : "text-slate-400 hover:bg-navy-800 hover:text-slate-200"}`}>
            {t.label}
          </button>
        ))}
      </div>
      <p className="mt-2 text-[11px] text-slate-500">{cur.note}</p>
      <div className="mt-1">
        <RichTextEditor key={tab} theme="dark" value={f[tab] ?? ""} onChange={set(tab)} placeholder={`${cur.label} 상품 설명`} />
      </div>
    </div>
  );
}
