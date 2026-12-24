package com.chinbiz.api.agree;

import com.chinbiz.api.alarm.AlarmService;
import com.chinbiz.api.allowance.AllowanceService;
import com.chinbiz.api.buzz.Sale;
import com.chinbiz.api.buzz.SaleRepository;
import com.chinbiz.api.product.Product;
import com.chinbiz.api.product.ProductRepository;
import com.chinbiz.api.setting.AppSettingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 미등록 영업관리 (docs/39, 본사 [시스템설정]-[환경설정]).
 * 버즈회원이 1차영업을 등록한 뒤 고객(대표자)이 개인정보 3자제공에 동의하지 않으면
 *  - 등록 후 unreg_resend_days(기본 7)일 경과 : 상품링크 알림톡 재발송 (1회, sale.consent_resent_at 기록)
 *  - 등록 후 unreg_cancel_days(기본 10)일 경과 : 신청 자동취소 — 수당 상계전표(CANCEL, −) Insert + 상태 취소/반품 + 메모
 * 대상: 상태 '접수' · 미동의 · 매니저 미배정 · 주문번호 있음 · 동의 절차가 있는 상품(단순배송/월관리상품 제외) ·
 *       등록일시 ≥ unreg_since (기능 적용 시작 시각 — 배포 이전 기존 건 일괄취소 방지).
 * 일수 0 = 해당 기능 사용 안 함. 매시 10분 실행 + 본사 수동 실행 API.
 */
@Service
public class UnregisteredSaleService {

    private static final Logger log = LoggerFactory.getLogger(UnregisteredSaleService.class);

    public static final String K_RESEND_DAYS = "unreg_resend_days";
    public static final String K_CANCEL_DAYS = "unreg_cancel_days";
    public static final String K_SINCE = "unreg_since";
    public static final String DEF_RESEND = "7";
    public static final String DEF_CANCEL = "10";
    public static final DateTimeFormatter SINCE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SaleRepository saleRepo;
    private final ProductRepository productRepo;
    private final AppSettingRepository settingRepo;
    private final AllowanceService allowanceService;
    private final SaleConsentService consentService;
    private final AlarmService alarmService;
    private final TransactionTemplate tx;

    public UnregisteredSaleService(SaleRepository saleRepo, ProductRepository productRepo, AppSettingRepository settingRepo,
                                   AllowanceService allowanceService, SaleConsentService consentService,
                                   AlarmService alarmService, TransactionTemplate tx) {
        this.saleRepo = saleRepo; this.productRepo = productRepo; this.settingRepo = settingRepo;
        this.allowanceService = allowanceService; this.consentService = consentService;
        this.alarmService = alarmService; this.tx = tx;
    }

    public record RunResult(int resent, int canceled, List<String> resentOrders, List<String> canceledOrders) {}

    public long resendDays() { return Math.max(0, settingRepo.getLong(K_RESEND_DAYS, 7)); }
    public long cancelDays() { return Math.max(0, settingRepo.getLong(K_CANCEL_DAYS, 10)); }

    public LocalDateTime since() {
        String v = settingRepo.getStr(K_SINCE, null);
        if (v == null) return LocalDateTime.now();
        try { return LocalDateTime.parse(v, SINCE_FMT); } catch (Exception e) { return LocalDateTime.now(); }
    }

    @Scheduled(cron = "0 10 * * * *", zone = "Asia/Seoul")
    public void scheduled() {
        try {
            RunResult r = run();
            if (r.resent() + r.canceled() > 0) log.info("[UNREG-SALE] 재발송 {}건 {}, 자동취소 {}건 {}", r.resent(), r.resentOrders(), r.canceled(), r.canceledOrders());
        } catch (Exception e) { log.warn("[UNREG-SALE] 처리 오류: {}", e.getMessage()); }
    }

    /** 동의 절차가 있는 상품인지 (단순배송=주문결제, 월관리=외부 회원가입 → 동의 대상 아님) */
    private boolean consentProduct(Product p) { return p != null && !p.isSimpleDelivery() && !p.isMonthlyCare(); }

    public synchronized RunResult run() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime since = since();
        long cancelDays = cancelDays(), resendDays = resendDays();
        List<String> canceled = new ArrayList<>(), resent = new ArrayList<>();
        Map<Long, Product> products = new HashMap<>();

        // 1) 자동 신청취소 (cancelDays 경과)
        if (cancelDays > 0) {
            for (Sale s : saleRepo.findUnconsented(since, now.minusDays(cancelDays))) {
                Product p = products.computeIfAbsent(s.getProductId(), id -> id == null ? null : productRepo.findById(id).orElse(null));
                if (!consentProduct(p)) continue;
                try {
                    Boolean ok = tx.execute(st -> cancelOne(s.getId(), p, cancelDays));
                    if (Boolean.TRUE.equals(ok)) {
                        canceled.add(s.getOrderNo());
                        Sale fresh = saleRepo.findById(s.getId()).orElse(s);
                        try { alarmService.fireSaleEvent("ORDER_CANCEL", fresh); } catch (Exception ignore) {}
                    }
                } catch (Exception e) { log.warn("[UNREG-SALE] sale={} 자동취소 오류: {}", s.getId(), e.getMessage()); }
            }
        }

        // 2) 상품안내 문자(C02) 재발송 (resendDays 경과 · 아직 미재발송 · 취소일 이전 단계)
        if (resendDays > 0 && (cancelDays == 0 || resendDays < cancelDays)) {
            for (Sale s : saleRepo.findUnconsented(since, now.minusDays(resendDays))) {
                if (s.getConsentResentAt() != null) continue;
                Product p = products.computeIfAbsent(s.getProductId(), id -> id == null ? null : productRepo.findById(id).orElse(null));
                if (!consentProduct(p)) continue;
                try {
                    s.setConsentResentAt(now);
                    appendMemo(s, now.format(DateTimeFormatter.ofPattern("yyyy년 MM월 dd일 HH시 mm분"))
                            + " 개인정보 미동의 " + resendDays + "일 경과 — 상품안내 문자 재발송(자동)");
                    saleRepo.save(s);
                    consentService.sendProductLink(s); // 비동기 — 결과는 alimtalk_log
                    resent.add(s.getOrderNo());
                } catch (Exception e) { log.warn("[UNREG-SALE] sale={} 재발송 오류: {}", s.getId(), e.getMessage()); }
            }
        }
        return new RunResult(resent.size(), canceled.size(), resent, canceled);
    }

    /** 1건 자동취소 — 상태 재확인 후 상계전표 Insert + 상태/메모 변경 (트랜잭션) */
    private boolean cancelOne(Long saleId, Product p, long cancelDays) {
        Sale s = saleRepo.findById(saleId).orElse(null);
        if (s == null || !"접수".equals(s.getStatus()) || "Y".equals(s.getAgreeCheck()) || s.getManagerId() != null) return false;
        allowanceService.cancelOrder(s, p); // ORDER 전표 → CANCEL(−) 상계 (원장 Insert-only)
        s.setStatus("취소/반품");
        appendMemo(s, LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy년 MM월 dd일 HH시 mm분"))
                + " 개인정보 미동의 " + cancelDays + "일 경과 — 신청 자동취소");
        saleRepo.save(s);
        return true;
    }

    private static void appendMemo(Sale s, String note) {
        s.setMemo(s.getMemo() == null || s.getMemo().isBlank() ? note : s.getMemo() + "\n" + note);
    }

    /** 현재 처리 대기 건수 (화면 안내용) */
    public Map<String, Object> status() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime since = since();
        long resendDays = resendDays(), cancelDays = cancelDays();
        Map<Long, Product> products = new HashMap<>();
        long waiting = saleRepo.findUnconsented(since, now).stream()
                .filter(s -> consentProduct(products.computeIfAbsent(s.getProductId(), id -> id == null ? null : productRepo.findById(id).orElse(null))))
                .count();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("resendDays", resendDays);
        m.put("cancelDays", cancelDays);
        m.put("since", since.format(SINCE_FMT));
        m.put("waiting", waiting); // 적용 대상 미동의 접수 건
        return m;
    }

    /** 스케줄러 활성화 + 기본값 시더(적용 시작 시각은 최초 기동 시각) */
    @Configuration
    @EnableScheduling
    static class SchedulingConfig {}

    @Component
    @Order(23)
    static class Seeder implements CommandLineRunner {
        private final AppSettingRepository repo;
        Seeder(AppSettingRepository repo) { this.repo = repo; }
        @Override public void run(String... args) {
            if (repo.findById(K_RESEND_DAYS).isEmpty()) repo.put(K_RESEND_DAYS, DEF_RESEND);
            if (repo.findById(K_CANCEL_DAYS).isEmpty()) repo.put(K_CANCEL_DAYS, DEF_CANCEL);
            if (repo.findById(K_SINCE).isEmpty()) repo.put(K_SINCE, LocalDateTime.now().format(SINCE_FMT));
        }
    }
}
