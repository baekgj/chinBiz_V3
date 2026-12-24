package com.chinbiz.api.alimtalk;

import com.chinbiz.api.setting.AppSettingRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.*;

/**
 * 본사 [시스템설정]-[알림톡·문자설정] API (MASTER_ADMIN, /api/org/** 보안 규칙, 통합 운영 기획안 7절).
 *  - GET  /config · PUT /config               : 알리고 계정(+080 수신거부번호·지급예정일 안내)
 *  - GET  /templates                           : 그룹(A~F)별 24개 템플릿 + 발송수단·연동상태·치환변수·샘플
 *  - PUT  /templates/{code}                    : 템플릿 저장 (발송수단별 필수값 검증)
 *  - GET  /aligo-templates                     : 알리고 승인 알림톡 템플릿 목록
 *  - GET  /remain                              : 알리고 잔여 (알림톡 + 문자)
 *  - GET  /stats?days=                         : 발송 현황 (발송수단·결과별)
 *  - POST /test                                : {eventCode, receiver} 샘플값 테스트 발송
 *  - GET  /logs?page=&size=&channel=&code=&result= : 발송 이력
 *  - GET/POST/DELETE /optouts                  : 광고 수신거부 번호 관리
 */
@RestController
@RequestMapping("/api/org/alimtalk")
public class AlimtalkController {

    private final AlimtalkService service;
    private final AlimtalkTemplateRepository tplRepo;
    private final AlimtalkLogRepository logRepo;
    private final MessageOptoutRepository optoutRepo;
    private final AppSettingRepository settingRepo;
    private final AligoClient client;
    private final ObjectMapper om = new ObjectMapper();

    public AlimtalkController(AlimtalkService service, AlimtalkTemplateRepository tplRepo, AlimtalkLogRepository logRepo,
                              MessageOptoutRepository optoutRepo, AppSettingRepository settingRepo, AligoClient client) {
        this.service = service; this.tplRepo = tplRepo; this.logRepo = logRepo; this.optoutRepo = optoutRepo;
        this.settingRepo = settingRepo; this.client = client;
    }

    // ── 계정 설정 ─────────────────────────────────────────
    @GetMapping("/config")
    public Map<String, Object> config() {
        var acc = service.account();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("apikeyMasked", mask(acc.apikey()));
        m.put("apikeySet", AligoClient.notBlank(acc.apikey()));
        m.put("userid", acc.userid());
        m.put("senderkey", acc.senderkey());
        m.put("sender", acc.sender());
        m.put("testMode", acc.testMode() ? "Y" : "N");
        m.put("optout080", service.optout080());
        m.put("paySchedule", service.paySchedule());
        m.put("ready", acc.ready());
        m.put("smsReady", acc.smsReady());
        return m;
    }

    public record ConfigRequest(String apikey, String userid, String senderkey, String sender, String testMode,
                                String optout080, String paySchedule) {}

    @PutMapping("/config")
    public ResponseEntity<?> saveConfig(@RequestBody ConfigRequest req) {
        if (req.apikey() != null && !req.apikey().isBlank()) settingRepo.put(AlimtalkService.K_APIKEY, req.apikey().trim());
        settingRepo.put(AlimtalkService.K_USERID, trim(req.userid()));
        settingRepo.put(AlimtalkService.K_SENDERKEY, trim(req.senderkey()));
        settingRepo.put(AlimtalkService.K_SENDER, AligoClient.digits(req.sender()));
        settingRepo.put(AlimtalkService.K_TESTMODE, "Y".equals(req.testMode()) ? "Y" : "N");
        if (req.optout080() != null) {
            String d = AligoClient.digits(req.optout080());
            if (!d.isEmpty() && !d.startsWith("080"))
                return ResponseEntity.badRequest().body(Map.of("message", "080으로 시작하는 무료수신거부 번호를 입력해 주세요."));
            settingRepo.put(AlimtalkService.K_OPTOUT080, d);
        }
        if (req.paySchedule() != null) settingRepo.put(AlimtalkService.K_PAY_SCHEDULE, trim(req.paySchedule()));
        return ResponseEntity.ok(Map.of("message", "저장되었습니다."));
    }

    // ── 템플릿 ─────────────────────────────────────────
    @GetMapping("/templates")
    public Map<String, Object> templates() {
        List<Map<String, Object>> list = new ArrayList<>();
        tplRepo.findAll().stream()
                .filter(t -> MessageCatalog.has(t.getEventCode()))
                .sorted(Comparator.comparingInt(t -> MessageCatalog.order(t.getEventCode())))
                .forEach(t -> list.add(toMap(t)));
        List<Map<String, String>> groups = new ArrayList<>();
        MessageCatalog.GROUPS.forEach((k, v) -> groups.add(Map.of("code", k, "name", v)));
        return Map.of("templates", list, "groups", groups);
    }

    public record TemplateRequest(String enabled, String tplCode, String subject, String message, String buttonJson,
                                  String failover, String fsubject, String fmessage) {}

    @PutMapping("/templates/{code}")
    public ResponseEntity<?> saveTemplate(@PathVariable String code, @RequestBody TemplateRequest req) {
        AlimtalkTemplate t = tplRepo.findById(code).orElse(null);
        MessageCatalog.Def d = MessageCatalog.get(code);
        if (t == null || d == null) return ResponseEntity.status(404).body(Map.of("message", "존재하지 않는 템플릿입니다."));
        if (MessageCatalog.PUSH.equals(d.channel()))
            return ResponseEntity.badRequest().body(Map.of("message", "사내 알림 템플릿은 [시스템설정]-[알람설정]에서 관리합니다."));
        boolean enable = "Y".equals(req.enabled());
        boolean alim = MessageCatalog.ALIMTALK.equals(d.channel());
        if (enable && isBlank(req.message()))
            return ResponseEntity.badRequest().body(Map.of("message", "발송 사용 시 본문은 필수입니다."));
        if (enable && alim && isBlank(req.tplCode()))
            return ResponseEntity.badRequest().body(Map.of("message", "알림톡 발송 사용 시 알리고 템플릿 코드는 필수입니다."));
        if (enable && MessageCatalog.AD_SMS.equals(d.channel()) && service.optout080().isBlank())
            return ResponseEntity.badRequest().body(Map.of("message", "광고문자는 080 무료수신거부 번호를 계정 설정에 먼저 저장해야 사용할 수 있습니다."));
        if (alim && !isBlank(req.buttonJson())) {
            try {
                JsonNode n = om.readTree(req.buttonJson());
                if (!n.isArray()) throw new IllegalArgumentException();
                if (n.size() > 5) return ResponseEntity.badRequest().body(Map.of("message", "버튼은 최대 5개까지 가능합니다."));
                for (JsonNode b : n)
                    if ("AC".equals(b.path("linkType").asText()))
                        return ResponseEntity.badRequest().body(Map.of("message", "알리고 규정상 알림톡에 '채널 추가' 버튼은 사용할 수 없습니다."));
            } catch (Exception e) {
                return ResponseEntity.badRequest().body(Map.of("message", "버튼 설정 형식이 올바르지 않습니다."));
            }
        }
        t.setEnabled(enable ? "Y" : "N");
        t.setTplCode(alim ? trim(req.tplCode()) : "");
        t.setSubject(trim(req.subject()));
        t.setMessage(req.message() == null ? null : req.message().replace("\r\n", "\n"));
        t.setButtonJson(!alim || isBlank(req.buttonJson()) ? null : req.buttonJson());
        t.setFailover(alim && "Y".equals(req.failover()) ? "Y" : "N");
        t.setFsubject(alim ? trim(req.fsubject()) : "");
        t.setFmessage(!alim || req.fmessage() == null ? null : req.fmessage().replace("\r\n", "\n"));
        tplRepo.save(t);
        return ResponseEntity.ok(Map.of("message", "저장되었습니다.", "template", toMap(t)));
    }

    // ── 알리고 조회 ───────────────────────────────────────
    @GetMapping("/aligo-templates")
    public ResponseEntity<?> aligoTemplates() {
        var acc = service.account();
        if (!acc.ready()) return ResponseEntity.badRequest().body(Map.of("message", "알리고 계정(발신프로필키 포함) 설정을 먼저 저장해 주세요."));
        var r = client.templates(acc);
        if (!r.ok()) return ResponseEntity.badRequest().body(Map.of("message", "알리고 응답: " + r.message() + " (code " + r.code() + ")"));
        List<Map<String, Object>> list = new ArrayList<>();
        for (JsonNode n : r.raw().path("list")) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("tplCode", n.path("templtCode").asText(""));
            m.put("name", n.path("templtName").asText(""));
            m.put("content", n.path("templtContent").asText(""));
            m.put("title", n.path("templtTitle").asText(""));
            m.put("inspStatus", n.path("inspStatus").asText(""));
            m.put("status", n.path("status").asText(""));
            List<Map<String, String>> buttons = new ArrayList<>();
            for (JsonNode b : n.path("buttons")) {
                Map<String, String> bm = new LinkedHashMap<>();
                bm.put("name", b.path("name").asText(""));
                bm.put("linkType", b.path("linkType").asText("WL"));
                bm.put("linkMo", b.path("linkMo").asText(""));
                bm.put("linkPc", b.path("linkPc").asText(""));
                buttons.add(bm);
            }
            m.put("buttons", buttons);
            list.add(m);
        }
        return ResponseEntity.ok(Map.of("list", list));
    }

    @GetMapping("/remain")
    public ResponseEntity<?> remain() {
        var acc = service.account();
        if (!acc.smsReady()) return ResponseEntity.badRequest().body(Map.of("message", "알리고 계정 설정을 먼저 저장해 주세요."));
        Map<String, Object> out = new LinkedHashMap<>();
        if (acc.ready()) {
            var r = client.heartinfo(acc);
            if (r.ok()) r.raw().path("list").fields().forEachRemaining(e -> out.put("알림톡 " + e.getKey(), e.getValue().asLong()));
            else out.put("알림톡 오류", r.message());
        }
        var s = client.smsRemain(acc);
        if (s.ok()) for (String k : List.of("SMS_CNT", "LMS_CNT", "MMS_CNT")) out.put(k.replace("_CNT", ""), s.raw().path(k).asLong());
        else out.put("문자 오류", s.message());
        return ResponseEntity.ok(Map.of("list", out));
    }

    // ── 발송 현황 ─────────────────────────────────────────
    @GetMapping("/stats")
    public Map<String, Object> stats(@RequestParam(defaultValue = "30") int days) {
        long total = 0, success = 0, fail = 0, skip = 0;
        Map<String, Map<String, Long>> byChannel = new LinkedHashMap<>();
        for (Object[] row : logRepo.stats(LocalDate.now().minusDays(Math.max(days, 1) - 1L).atStartOfDay())) {
            String ch = row[0] == null ? "ALIMTALK" : row[0].toString();
            String res = row[1] == null ? "" : row[1].toString();
            long c = ((Number) row[2]).longValue();
            total += c;
            switch (res) { case "SUCCESS" -> success += c; case "FAIL" -> fail += c; default -> skip += c; }
            byChannel.computeIfAbsent(ch, k -> new LinkedHashMap<>()).merge(res, c, Long::sum);
        }
        return Map.of("days", days, "total", total, "success", success, "fail", fail, "skip", skip, "byChannel", byChannel);
    }

    // ── 테스트 발송 / 이력 ────────────────────────────────
    public record TestRequest(String eventCode, String receiver) {}

    @PostMapping("/test")
    public ResponseEntity<?> test(@RequestBody TestRequest req) {
        String to = AligoClient.digits(req.receiver());
        if (to.length() < 10) return ResponseEntity.badRequest().body(Map.of("message", "수신 핸드폰번호를 정확히 입력해 주세요."));
        if (!MessageCatalog.has(req.eventCode())) return ResponseEntity.badRequest().body(Map.of("message", "템플릿을 선택해 주세요."));
        AlimtalkLog l = service.send(req.eventCode(), null, to, "테스트", service.sampleVars(req.eventCode()));
        return ResponseEntity.ok(logMap(l));
    }

    @GetMapping("/logs")
    public Map<String, Object> logs(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size,
                                    @RequestParam(required = false) String channel, @RequestParam(required = false) String code,
                                    @RequestParam(required = false) String result) {
        Page<AlimtalkLog> p = logRepo.search(blankNull(channel), blankNull(code), blankNull(result),
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
        return Map.of("content", p.getContent().stream().map(this::logMap).toList(),
                "totalPages", p.getTotalPages(), "totalElements", p.getTotalElements(), "page", p.getNumber());
    }

    // ── 수신거부 관리 ─────────────────────────────────────
    @GetMapping("/optouts")
    public Map<String, Object> optouts(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "") String q) {
        Page<MessageOptout> p = optoutRepo.findByPhoneContainingOrderByIdDesc(AligoClient.digits(q), PageRequest.of(Math.max(page, 0), 10));
        List<Map<String, Object>> list = new ArrayList<>();
        for (MessageOptout o : p.getContent()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.getId());
            m.put("phone", maskPhone(o.getPhone()));
            m.put("source", o.getSource());
            m.put("memo", o.getMemo());
            m.put("createdBy", o.getCreatedBy());
            m.put("createdAt", o.getCreatedAt());
            list.add(m);
        }
        return Map.of("content", list, "totalPages", p.getTotalPages(), "totalElements", p.getTotalElements(), "page", p.getNumber());
    }

    public record OptoutRequest(String phone, String source, String memo) {}

    @PostMapping("/optouts")
    public ResponseEntity<?> addOptout(Authentication auth, @RequestBody OptoutRequest req) {
        String d = AligoClient.digits(req.phone());
        if (d.length() < 10) return ResponseEntity.badRequest().body(Map.of("message", "핸드폰번호를 정확히 입력해 주세요."));
        if (optoutRepo.existsByPhone(d)) return ResponseEntity.status(409).body(Map.of("message", "이미 수신거부로 등록된 번호입니다."));
        MessageOptout o = new MessageOptout();
        o.setPhone(d);
        o.setSource("080".equals(req.source()) ? "080" : "ADMIN");
        o.setMemo(req.memo() == null ? null : req.memo().trim());
        o.setCreatedBy(auth == null ? null : auth.getName());
        optoutRepo.save(o);
        return ResponseEntity.ok(Map.of("message", "수신거부 번호로 등록했습니다."));
    }

    @DeleteMapping("/optouts/{id}")
    public ResponseEntity<?> deleteOptout(@PathVariable Long id) {
        if (!optoutRepo.existsById(id)) return ResponseEntity.status(404).body(Map.of("message", "존재하지 않는 항목입니다."));
        optoutRepo.deleteById(id);
        return ResponseEntity.ok(Map.of("message", "수신거부를 해제했습니다. (재동의 확인 후 해제하세요)"));
    }

    // ── 변환 ─────────────────────────────────────────────
    private Map<String, Object> logMap(AlimtalkLog l) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", l.getId());
        m.put("eventCode", l.getEventCode());
        MessageCatalog.Def d = MessageCatalog.get(l.getEventCode());
        m.put("eventName", d != null ? d.name()
                : AlimtalkService.EV_SALE1_CUSTOMER_OLD.equals(l.getEventCode()) ? "(구)1차영업 접수 알림톡"
                : AlimtalkService.EV_REFERRAL_LINK_OLD.equals(l.getEventCode()) ? "(구)추천링크 알림톡" : l.getEventCode());
        m.put("channel", l.getChannel() == null ? "ALIMTALK" : l.getChannel());
        m.put("refId", l.getRefId());
        m.put("receiver", maskPhone(l.getReceiver()));
        m.put("recvName", l.getRecvName());
        m.put("tplCode", l.getTplCode());
        m.put("message", l.getMessage());
        m.put("result", l.getResult());
        m.put("resultCode", l.getResultCode());
        m.put("resultMessage", l.getResultMessage());
        m.put("mid", l.getMid());
        m.put("testMode", l.getTestMode());
        m.put("createdAt", l.getCreatedAt());
        return m;
    }

    private Map<String, Object> toMap(AlimtalkTemplate t) {
        MessageCatalog.Def d = MessageCatalog.get(t.getEventCode());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("eventCode", t.getEventCode());
        m.put("eventName", t.getEventName());
        m.put("group", d.group());
        m.put("channel", d.channel());
        m.put("target", d.target());
        m.put("trigger", d.trigger());
        m.put("wired", d.wired());
        m.put("buttonHint", d.buttonHint());
        m.put("enabled", t.getEnabled());
        m.put("tplCode", t.getTplCode());
        m.put("subject", t.getSubject());
        m.put("message", t.getMessage());
        m.put("buttonJson", t.getButtonJson());
        m.put("failover", t.getFailover());
        m.put("fsubject", t.getFsubject());
        m.put("fmessage", t.getFmessage());
        m.put("updatedAt", t.getUpdatedAt());
        m.put("defaultMessage", d.message());
        List<Map<String, String>> vars = new ArrayList<>();
        d.vars().forEach((k, v) -> vars.add(Map.of("key", k, "desc", v)));
        m.put("vars", vars);
        m.put("sample", service.sampleVars(t.getEventCode()));
        return m;
    }

    private static String mask(String v) {
        if (v == null || v.isBlank()) return "";
        return v.length() <= 6 ? "******" : v.substring(0, 3) + "*".repeat(Math.min(v.length() - 6, 20)) + v.substring(v.length() - 3);
    }

    /** 개인정보 마스킹 (CLAUDE.md 8절) 010-****-1234 */
    private static String maskPhone(String v) {
        if (v == null || v.length() < 8) return v;
        return v.substring(0, 3) + "-****-" + v.substring(v.length() - 4);
    }

    private static String trim(String v) { return v == null ? "" : v.trim(); }
    private static boolean isBlank(String v) { return v == null || v.isBlank(); }
    private static String blankNull(String v) { return v == null || v.isBlank() ? null : v.trim(); }
}
