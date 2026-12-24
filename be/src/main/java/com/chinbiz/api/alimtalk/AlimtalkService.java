package com.chinbiz.api.alimtalk;

import com.chinbiz.api.buzz.Sale;
import com.chinbiz.api.partner.PartnerRepository;
import com.chinbiz.api.product.Product;
import com.chinbiz.api.product.ProductRepository;
import com.chinbiz.api.setting.AppSettingRepository;
import com.chinbiz.api.user.Role;
import com.chinbiz.api.user.User;
import com.chinbiz.api.user.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 알림톡·문자 통합 발송 서비스 (알리고 연동, docs/35 → 통합 운영 기획안·ALIGO 규정 반영).
 *  - 계정 설정 : app_setting aligo_apikey / aligo_userid / aligo_senderkey / aligo_sender / aligo_test_mode
 *               aligo_optout_080(080 무료수신거부 번호) / msg_pay_schedule(지급예정일 안내)
 *  - 템플릿    : alimtalk_template (event_code = MessageCatalog 코드 A01~F02, channel 고정)
 *  - 발송 이력 : alimtalk_log (Insert-Only, channel 포함)
 *  - 수신거부  : message_optout (광고성 문자 발송 제외)
 *  발송수단(channel)
 *   ALIMTALK : 정보성 알림톡. 템플릿 failover=Y 면 실패 시 알리고가 문자로 대체 발송(동일 정보성 내용).
 *   SMS      : 일반 문자(SMS/LMS 자동).
 *   AD_SMS   : 광고성 문자 — "(광고)" 표기·080 수신거부 자동 보정, 수신거부 번호 제외, 21~08시 발송 금지.
 *   PUSH     : 사내 알림(AlarmService)으로 처리 — 여기서는 발송하지 않음.
 *  이벤트 훅(on*)은 비동기로 발송해 업무 응답을 지연시키지 않는다.
 */
@Service
public class AlimtalkService {

    private static final Logger log = LoggerFactory.getLogger(AlimtalkService.class);

    /** 구 이벤트 코드 (이력 표시용, 2026-12 운영기획안 전환으로 C02/B01 로 대체) */
    public static final String EV_SALE1_CUSTOMER_OLD = "SALE1_CUSTOMER";
    public static final String EV_REFERRAL_LINK_OLD = "REFERRAL_LINK";

    // app_setting 키
    public static final String K_APIKEY = "aligo_apikey";
    public static final String K_USERID = "aligo_userid";
    public static final String K_SENDERKEY = "aligo_senderkey";
    public static final String K_SENDER = "aligo_sender";
    public static final String K_TESTMODE = "aligo_test_mode";
    public static final String K_OPTOUT080 = "aligo_optout_080";
    public static final String K_PAY_SCHEDULE = "msg_pay_schedule";

    static final String CS_PHONE = "02-6412-0505";
    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter D = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final AlimtalkTemplateRepository tplRepo;
    private final AlimtalkLogRepository logRepo;
    private final MessageOptoutRepository optoutRepo;
    private final AppSettingRepository settingRepo;
    private final ProductRepository productRepo;
    private final PartnerRepository partnerRepo;
    private final UserRepository userRepo;
    private final AligoClient client;
    private final ObjectMapper om = new ObjectMapper();
    private final ExecutorService executor = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "message-sender"); t.setDaemon(true); return t;
    });

    public AlimtalkService(AlimtalkTemplateRepository tplRepo, AlimtalkLogRepository logRepo,
                           MessageOptoutRepository optoutRepo, AppSettingRepository settingRepo,
                           ProductRepository productRepo, PartnerRepository partnerRepo,
                           UserRepository userRepo, AligoClient client) {
        this.tplRepo = tplRepo; this.logRepo = logRepo; this.optoutRepo = optoutRepo; this.settingRepo = settingRepo;
        this.productRepo = productRepo; this.partnerRepo = partnerRepo; this.userRepo = userRepo; this.client = client;
    }

    public AligoClient.Account account() {
        return new AligoClient.Account(
                settingRepo.getStr(K_APIKEY, ""), settingRepo.getStr(K_USERID, ""),
                settingRepo.getStr(K_SENDERKEY, ""), settingRepo.getStr(K_SENDER, ""),
                "Y".equals(settingRepo.getStr(K_TESTMODE, "N")));
    }

    public String optout080() { return settingRepo.getStr(K_OPTOUT080, ""); }
    public String paySchedule() { return settingRepo.getStr(K_PAY_SCHEDULE, "정산 확정 후 순차 지급"); }

    // ═════════════════════════ 이벤트 훅 (비동기) ═════════════════════════

    /** A03 가입완료(본인) + B02 추천회원 가입완료(추천인) */
    public void onMemberJoined(User u) {
        if (u == null) return;
        String at = (u.getCreatedAt() != null ? u.getCreatedAt() : LocalDateTime.now()).format(DT);
        Map<String, String> a = new LinkedHashMap<>();
        a.put("#{회원명}", nz(u.getName()));
        a.put("#{회원구분}", roleLabel(u.getRole()));
        a.put("#{회원아이디}", nz(u.getUserId()));
        a.put("#{가입일시}", at);
        fire("A03", u.getId(), u.getPhone(), u.getName(), a);

        String ref = u.getReferralCode();
        if (ref == null || ref.isBlank()) return;
        User referrer = userRepo.findByUserId(ref.trim()).orElse(null);
        if (referrer == null) return;
        Map<String, String> b = new LinkedHashMap<>();
        b.put("#{추천인명}", nz(referrer.getName()));
        b.put("#{신규회원명}", nz(u.getName()));
        b.put("#{회원구분}", roleLabel(u.getRole()));
        b.put("#{가입일시}", at);
        fire("B02", u.getId(), referrer.getPhone(), referrer.getName(), b);
    }

    /** B04 회원정보 변경완료 — changed: 변경 항목 라벨(비어 있으면 미발송). receiver: 연락처 변경 시 변경 전 번호 */
    public void onMemberUpdated(User u, String receiver, List<String> changed) {
        if (u == null || changed == null || changed.isEmpty()) return;
        Map<String, String> v = new LinkedHashMap<>();
        v.put("#{회원명}", nz(u.getName()));
        v.put("#{변경항목}", String.join(", ", changed));
        v.put("#{변경일시}", LocalDateTime.now().format(DT));
        fire("B04", u.getId(), receiver != null ? receiver : u.getPhone(), u.getName(), v);
    }

    /** C01 가망고객 등록완료 → 버즈회원 */
    public void onSaleRegistered(Sale s) {
        if (s == null) return;
        User buzz = s.getBuzzId() == null ? null : userRepo.findById(s.getBuzzId()).orElse(null);
        if (buzz == null) return;
        Map<String, String> v = saleVars(s);
        v.put("#{등록일시}", (s.getCreatedAt() != null ? s.getCreatedAt() : LocalDateTime.now()).format(DT));
        fire("C01", s.getId(), buzz.getPhone(), buzz.getName(), v);
    }

    /** C02 상품소개 안내(일반 문자) → 가망고객 대표자 (1차영업 접수·미동의 자동 재발송) */
    public void sendSale1Customer(Sale s, String productLink) {
        if (s == null) return;
        Map<String, String> v = saleVars(s);
        v.put("#{상품링크}", nz(productLink));
        fire("C02", s.getId(), s.getCeoPhone(), s.getCeoName(), v);
    }

    /** C03 개인정보 동의완료 → 가망고객 */
    public void onCustomerConsented(Sale s) {
        if (s == null) return;
        Map<String, String> v = saleVars(s);
        v.put("#{신청일시}", (s.getAgreeDate() != null ? s.getAgreeDate() : LocalDateTime.now()).format(DT));
        fire("C03", s.getId(), s.getCeoPhone(), s.getCeoName(), v);
    }

    /** C04 관리매니저 배정 → 가망고객 */
    public void onManagerAssigned(Sale s) {
        if (s == null || s.getManagerId() == null) return;
        User m = userRepo.findById(s.getManagerId()).orElse(null);
        Map<String, String> v = saleVars(s);
        v.put("#{관리매니저명}", m == null ? "" : nz(m.getName()));
        v.put("#{관리매니저연락처}", m == null ? "" : fmtPhone(m.getPhone()));
        fire("C04", s.getId(), s.getCeoPhone(), s.getCeoName(), v);
    }

    /** 영업진행상태 변경 — [계약체결] 진입 시 D04(고객) + E01(버즈) */
    public void onSaleStatusChanged(Sale s, String before) {
        if (s == null || !"계약체결".equals(s.getStatus()) || "계약체결".equals(before)) return;
        Map<String, String> v = saleVars(s);
        String today = java.time.LocalDate.now().format(D);
        v.put("#{계약번호}", nz(s.getOrderNo()));
        v.put("#{계약일자}", today);
        v.put("#{계약상태}", "계약체결");
        fire("D04", s.getId(), s.getCeoPhone(), s.getCeoName(), v);

        User buzz = s.getBuzzId() == null ? null : userRepo.findById(s.getBuzzId()).orElse(null);
        if (buzz == null) return;
        Map<String, String> e = new LinkedHashMap<>();
        e.put("#{회원명}", nz(buzz.getName()));
        e.put("#{실적번호}", nz(s.getOrderNo()));
        e.put("#{상품명}", v.get("#{상품명}"));
        e.put("#{고객명}", nz(s.getCompanyName() != null && !s.getCompanyName().isBlank() ? s.getCompanyName() : s.getCeoName()));
        e.put("#{등록일}", today);
        fire("E01", s.getId(), buzz.getPhone(), buzz.getName(), e);
    }

    /** E02 영업실적 확정 → 버즈회원 (구매확정). buzzAmount = 버즈 확정수당(MP) */
    public void onPurchaseConfirmed(Sale s, long buzzAmount) {
        if (s == null || s.getBuzzId() == null) return;
        User buzz = userRepo.findById(s.getBuzzId()).orElse(null);
        if (buzz == null) return;
        Map<String, String> v = new LinkedHashMap<>();
        v.put("#{회원명}", nz(buzz.getName()));
        v.put("#{실적번호}", nz(s.getOrderNo()));
        v.put("#{상품명}", productName(s.getProductId()));
        v.put("#{확정일}", java.time.LocalDate.now().format(D));
        v.put("#{확정금액}", String.format("%,d", buzzAmount));
        fire("E02", s.getId(), buzz.getPhone(), buzz.getName(), v);
    }

    /** 정산 회원별 합계 */
    public record SettleRow(String memberId, long amount, int count, Long refId) {}

    /**
     * E03(마감완료) / E04(정산완료) / E05(지급완료) — 회원별 1건.
     *  본사(MASTER_ADMIN)·비회원 계정은 제외. month = YYYYMM
     */
    public void onSettlement(String code, String month, Collection<SettleRow> rows) {
        if (rows == null) return;
        String period = month != null && month.length() == 6 ? month.substring(0, 4) + "년 " + month.substring(4) + "월" : nz(month);
        for (SettleRow r : rows) {
            User u = r.memberId() == null ? null : userRepo.findByUserId(r.memberId()).orElse(null);
            if (u == null || u.getRole() == Role.MASTER_ADMIN) continue;
            Map<String, String> v = new LinkedHashMap<>();
            String amt = String.format("%,d", r.amount());
            v.put("#{회원명}", nz(u.getName()));
            v.put("#{정산월}", period);
            v.put("#{정산건수}", String.valueOf(r.count()));
            v.put("#{지급예정일}", paySchedule());
            v.put("#{수수료금액}", amt);
            v.put("#{총수수료}", amt);
            v.put("#{공제금액}", "0");
            v.put("#{최종지급액}", amt);
            v.put("#{지급금액}", amt);
            v.put("#{지급일시}", LocalDateTime.now().format(DT));
            v.put("#{지급구분}", "영업대행수수료");
            v.put("#{정산번호}", r.refId() == null ? "" : "P" + String.format("%06d", r.refId()));
            fire(code, r.refId() != null ? r.refId() : u.getId(), u.getPhone(), u.getName(), v);
        }
    }

    /** B01 버즈회원 추천 초대(광고성 문자) — 동기(결과를 화면에 안내). ref_id = 발송 버즈 user.id */
    public AlimtalkLog sendReferralInvite(User buzz, String receiver, String link) {
        Map<String, String> v = new LinkedHashMap<>();
        v.put("#{추천인명}", nz(buzz.getName()));
        v.put("#{추천코드}", nz(buzz.getUserId()));
        v.put("#{추천링크}", nz(link));
        return send("B01", buzz.getId(), receiver, "", v);
    }

    // ═════════════════════════ 발송 엔진 ═════════════════════════

    /** 비동기 발송 */
    public void fire(String code, Long refId, String receiver, String name, Map<String, String> vars) {
        executor.submit(() -> {
            try { send(code, refId, receiver, name, vars); }
            catch (Exception e) { log.warn("[MSG] code={} ref={} 발송 오류: {}", code, refId, e.getMessage()); }
        });
    }

    /** 템플릿 코드의 테스트 샘플 값 */
    public Map<String, String> sampleVars(String code) {
        MessageCatalog.Def d = MessageCatalog.get(code);
        Map<String, String> v = new LinkedHashMap<>(d == null ? Map.of() : d.sample());
        v.put(MessageCatalog.CS, CS_PHONE);
        if (v.containsKey(MessageCatalog.OPTOUT) && !optout080().isBlank()) v.put(MessageCatalog.OPTOUT, optout080());
        if (v.containsKey("#{지급예정일}")) v.put("#{지급예정일}", paySchedule());
        return v;
    }

    /** 발송(동기) — 채널별 처리 후 결과 로그 Insert·반환 */
    public AlimtalkLog send(String code, Long refId, String receiver, String recvName, Map<String, String> vars0) {
        AlimtalkTemplate t = tplRepo.findById(code).orElse(null);
        MessageCatalog.Def def = MessageCatalog.get(code);
        String channel = def != null ? def.channel() : (t != null && t.getChannel() != null ? t.getChannel() : MessageCatalog.ALIMTALK);
        AligoClient.Account acc = account();

        Map<String, String> vars = new LinkedHashMap<>(vars0 == null ? Map.of() : vars0);
        vars.putIfAbsent(MessageCatalog.CS, CS_PHONE);
        vars.put(MessageCatalog.OPTOUT, fmtPhone(optout080()));

        AlimtalkLog l = new AlimtalkLog();
        l.setEventCode(code);
        l.setChannel(channel);
        l.setRefId(refId);
        l.setReceiver(AligoClient.digits(receiver));
        l.setRecvName(cut(recvName, 50));
        l.setTestMode(acc.testMode() ? "Y" : "N");

        String body = t == null ? null : render(t.getMessage(), vars);
        if (MessageCatalog.AD_SMS.equals(channel) && body != null) body = adFormat(body, optout080());
        if (t != null) { l.setTplCode(t.getTplCode()); l.setMessage(body); }

        String skip = null;
        if (t == null) skip = "발송 문구 미설정";
        else if (MessageCatalog.PUSH.equals(channel)) skip = "사내 알림으로 처리되는 템플릿";
        else if (!"Y".equals(t.getEnabled())) skip = "발송 사용 안함";
        else if (!AligoClient.notBlank(t.getMessage())) skip = "본문 미설정";
        else if (MessageCatalog.ALIMTALK.equals(channel) && !AligoClient.notBlank(t.getTplCode())) skip = "알림톡 템플릿 코드 미설정";
        else if (MessageCatalog.ALIMTALK.equals(channel) ? !acc.ready() : !acc.smsReady()) skip = "알리고 계정 설정 미비";
        else if (l.getReceiver().length() < 10) skip = "수신번호 없음/오류";
        else if (MessageCatalog.AD_SMS.equals(channel)) {
            if (optout080().isBlank()) skip = "080 수신거부번호 미설정(광고문자 발송 불가)";
            else if (optoutRepo.existsByPhone(l.getReceiver())) skip = "수신거부 등록 번호";
            else if (isNight(LocalTime.now())) skip = "야간(21시~08시) 광고문자 발송 제한";
        }

        if (skip != null) {
            l.setResult("SKIP");
            l.setResultMessage(skip);
            log.info("[MSG-SKIP] code={} ch={} ref={} to={} reason={}", code, channel, refId, l.getReceiver(), skip);
            return logRepo.save(l);
        }

        AligoClient.Result r;
        if (MessageCatalog.ALIMTALK.equals(channel)) {
            r = client.send(acc, new AligoClient.Message(
                    t.getTplCode(), l.getReceiver(), recvName, render(t.getSubject(), vars), body,
                    buttonParam(t.getButtonJson(), vars), "Y".equals(t.getFailover()),
                    render(t.getFsubject(), vars), render(t.getFmessage(), vars)));
        } else {
            String type = MessageCatalog.AD_SMS.equals(channel) ? "LMS" : AligoClient.smsType(body);
            r = client.sendSms(acc, l.getReceiver(), render(t.getSubject(), vars), body, type);
            if (!MessageCatalog.AD_SMS.equals(channel)) l.setChannel(type); // SMS / LMS 구분 기록
        }
        l.setResult(r.ok() ? "SUCCESS" : "FAIL");
        l.setResultCode(cut(r.code(), 20));
        l.setResultMessage(cut(r.message(), 500));
        l.setMid(cut(r.mid(), 40));
        log.info("[MSG] code={} ch={} ref={} to={} result={} code={} msg={}", code, l.getChannel(), refId, l.getReceiver(), l.getResult(), r.code(), r.message());
        return logRepo.save(l);
    }

    /** 광고성 문자 형식 보정 — 맨 앞 "(광고)" 표기, 080 무료수신거부 문구 */
    static String adFormat(String body, String optout) {
        String b = body.strip();
        if (b.startsWith("[광고]")) b = "(광고)" + b.substring(4);
        if (!b.startsWith("(광고)")) b = "(광고) " + b;
        String digits = AligoClient.digits(optout);
        if (!digits.isEmpty() && !AligoClient.digits(b).contains(digits)) b = b + "\n무료수신거부 " + fmtPhone(optout);
        return b;
    }

    static boolean isNight(LocalTime t) { return t.isBefore(LocalTime.of(8, 0)) || !t.isBefore(LocalTime.of(21, 0)); }

    /** #{변수} 치환 */
    public static String render(String text, Map<String, String> vars) {
        if (text == null) return null;
        String out = text;
        for (var e : vars.entrySet()) out = out.replace(e.getKey(), e.getValue() == null ? "" : e.getValue());
        return out;
    }

    /** 영업 공통 변수 */
    Map<String, String> saleVars(Sale s) {
        Map<String, String> v = new LinkedHashMap<>();
        Product p = s.getProductId() == null ? null : productRepo.findById(s.getProductId()).orElse(null);
        v.put("#{고객명}", nz(s.getCeoName()));
        v.put("#{상호명}", nz(s.getCompanyName()));
        v.put("#{상품명}", p == null ? "" : nz(p.getName()));
        v.put("#{파트너사명}", p == null || p.getPartnerId() == null ? "" :
                partnerRepo.findById(p.getPartnerId()).map(x -> nz(x.getCompanyName())).orElse(""));
        v.put("#{접수번호}", nz(s.getOrderNo()));
        v.put("#{버즈회원명}", s.getBuzzId() == null ? "" :
                userRepo.findById(s.getBuzzId()).map(u -> nz(u.getName())).orElse(""));
        return v;
    }

    private String productName(Long productId) {
        return productId == null ? "" : productRepo.findById(productId).map(p -> nz(p.getName())).orElse("");
    }

    /** 저장된 버튼 배열 JSON → 알리고 button_1 형식 {"button":[...]} (변수 치환, 빈 배열이면 null) */
    String buttonParam(String buttonJson, Map<String, String> vars) {
        if (!AligoClient.notBlank(buttonJson)) return null;
        try {
            JsonNode arr = om.readTree(render(buttonJson, vars));
            if (!arr.isArray() || arr.isEmpty()) return null;
            ArrayNode out = om.createArrayNode();
            for (JsonNode b : arr) {
                if (!AligoClient.notBlank(b.path("name").asText(""))) continue;
                ObjectNode n = om.createObjectNode();
                String type = b.path("linkType").asText("WL");
                n.put("name", b.path("name").asText());
                n.put("linkType", type);
                n.put("linkTypeName", linkTypeName(type));
                for (String k : List.of("linkMo", "linkPc", "linkIos", "linkAnd")) {
                    String v = b.path(k).asText("");
                    if (!v.isBlank()) n.put(k, v);
                }
                out.add(n);
            }
            if (out.isEmpty()) return null;
            ObjectNode wrap = om.createObjectNode();
            wrap.set("button", out);
            return om.writeValueAsString(wrap);
        } catch (Exception e) {
            log.warn("[ALIMTALK] 버튼 JSON 파싱 실패: {}", e.getMessage());
            return null;
        }
    }

    static String linkTypeName(String t) {
        return switch (t) {
            case "DS" -> "배송조회";
            case "AL" -> "앱링크";
            case "BK" -> "봇키워드";
            case "MD" -> "메시지전달";
            default -> "웹링크";
        };
    }

    static String roleLabel(Role r) {
        if (r == null) return "회원";
        return switch (r) {
            case BUZZ -> "버즈회원";
            case MANAGER -> "관리매니저";
            case CENTER_ADMIN -> "센터";
            case DIVISION_ADMIN -> "본부";
            case PARTNER -> "파트너사";
            case MASTER_ADMIN -> "본사";
        };
    }

    static String fmtPhone(String v) {
        String d = AligoClient.digits(v);
        if (d.length() == 11) return d.substring(0, 3) + "-" + d.substring(3, 7) + "-" + d.substring(7);
        if (d.length() == 10) {
            if (d.startsWith("02")) return d.substring(0, 2) + "-" + d.substring(2, 6) + "-" + d.substring(6);
            return d.substring(0, 3) + "-" + d.substring(3, 6) + "-" + d.substring(6);
        }
        return d;
    }

    private static String nz(String v) { return v == null ? "" : v; }
    private static String cut(String v, int n) { return v == null || v.length() <= n ? v : v.substring(0, n); }

    /**
     * 템플릿 시더 — 카탈로그(A01~F02)에 없는 코드는 생성(사용안함 상태), 그룹·발송수단·명칭은 매 기동 시 카탈로그와 동기화.
     * 구 이벤트(SALE1_CUSTOMER / REFERRAL_LINK)는 알리고 규정 부적합으로 발송 중지(enabled=N) 처리하고 화면에서 숨긴다.
     */
    @Component
    @Order(23)
    static class Seeder implements CommandLineRunner {
        private final AlimtalkTemplateRepository repo;
        Seeder(AlimtalkTemplateRepository repo) { this.repo = repo; }
        @Override public void run(String... args) {
            for (MessageCatalog.Def d : MessageCatalog.all()) {
                AlimtalkTemplate t = repo.findById(d.code()).orElse(null);
                if (t == null) {
                    t = new AlimtalkTemplate(d.code(), d.name());
                    t.setEnabled("N");
                    t.setSubject(d.subject());
                    t.setMessage(d.message());
                    t.setFailover(MessageCatalog.ALIMTALK.equals(d.channel()) ? "Y" : "N");
                }
                t.setEventName(d.name());
                t.setGroupCode(d.group());
                t.setChannel(d.channel());
                if (MessageCatalog.PUSH.equals(d.channel())) t.setEnabled("N");
                repo.save(t);
            }
            for (String old : List.of(EV_SALE1_CUSTOMER_OLD, EV_REFERRAL_LINK_OLD)) {
                repo.findById(old).ifPresent(t -> {
                    if (!"N".equals(t.getEnabled()) || t.getGroupCode() == null) {
                        t.setEnabled("N");
                        t.setGroupCode("X"); // 폐기(숨김)
                        repo.save(t);
                    }
                });
            }
        }
    }
}
