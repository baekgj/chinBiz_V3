package com.chinbiz.api.payment;

import com.chinbiz.api.setting.AppSettingRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 토스페이먼츠 결제키 등록 (본사 [시스템설정]-[관리비설정], docs/39). MASTER_ADMIN 전용(/api/org/**).
 * 등록 키는 매니저/센터 회비 · 파트너 입점비 결제(PaymentController)에 사용된다.
 *  - GET /api/org/toss-config : clientKey(공개키) + 시크릿키 마스킹 + 출처(DB/ENV/NONE) + 결제모드
 *  - PUT /api/org/toss-config {clientKey, secretKey} : 시크릿키를 비우면 기존 값 유지
 *  - DELETE /api/org/toss-config : DB 등록키 삭제 → 환경변수 키(또는 mock)로 복귀
 * ⚠ "API 개별 연동" 키(test_ck_/live_ck_, test_sk_/live_sk_)만 허용 — 위젯 키(gck/gsk)는 결제창 방식에서 오류.
 */
@RestController
@RequestMapping("/api/org/toss-config")
public class TossConfigController {

    private final TossPaymentClient toss;
    private final AppSettingRepository settingRepo;

    public TossConfigController(TossPaymentClient toss, AppSettingRepository settingRepo) {
        this.toss = toss; this.settingRepo = settingRepo;
    }

    @GetMapping
    public Map<String, Object> get() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("clientKey", toss.clientKey());
        m.put("clientKeySource", toss.clientKeySource());
        m.put("secretKeyMasked", toss.maskedSecret());
        m.put("secretKeySource", toss.secretKeySource());
        m.put("enabled", toss.enabled()); // false = mock 모드(승인 없이 완료)
        m.put("live", toss.clientKey().startsWith("live_"));
        return m;
    }

    public record ConfigRequest(String clientKey, String secretKey) {}

    @PutMapping
    public ResponseEntity<?> save(@RequestBody ConfigRequest req) {
        String ck = req.clientKey() == null ? "" : req.clientKey().trim();
        String sk = req.secretKey() == null ? "" : req.secretKey().trim();
        if (ck.isEmpty()) return bad("클라이언트 키를 입력해 주세요.");
        if (!ck.matches("^(test|live)_ck_[A-Za-z0-9]+$"))
            return bad("클라이언트 키 형식이 올바르지 않습니다. (API 개별 연동 키 test_ck_… / live_ck_…)");
        boolean hasSecret = !sk.isEmpty() || settingRepo.getStr(TossPaymentClient.K_SECRET_KEY, null) != null;
        if (!sk.isEmpty() && !sk.matches("^(test|live)_sk_[A-Za-z0-9]+$"))
            return bad("시크릿 키 형식이 올바르지 않습니다. (API 개별 연동 키 test_sk_… / live_sk_…)");
        if (!hasSecret) return bad("시크릿 키를 입력해 주세요.");
        String secretNow = sk.isEmpty() ? settingRepo.getStr(TossPaymentClient.K_SECRET_KEY, "") : sk;
        if (!ck.substring(0, 4).equals(secretNow.substring(0, 4)))
            return bad("클라이언트 키와 시크릿 키의 모드(test/live)가 일치하지 않습니다.");
        settingRepo.put(TossPaymentClient.K_CLIENT_KEY, ck);
        if (!sk.isEmpty()) settingRepo.put(TossPaymentClient.K_SECRET_KEY, sk);
        return ResponseEntity.ok(Map.of("message", "저장되었습니다."));
    }

    @DeleteMapping
    public ResponseEntity<?> reset() {
        settingRepo.findById(TossPaymentClient.K_CLIENT_KEY).ifPresent(settingRepo::delete);
        settingRepo.findById(TossPaymentClient.K_SECRET_KEY).ifPresent(settingRepo::delete);
        return ResponseEntity.ok(Map.of("message", "등록 키를 삭제했습니다. 환경변수 키(미설정 시 mock)로 결제됩니다."));
    }

    private static ResponseEntity<?> bad(String msg) { return ResponseEntity.badRequest().body(Map.of("message", msg)); }
}
