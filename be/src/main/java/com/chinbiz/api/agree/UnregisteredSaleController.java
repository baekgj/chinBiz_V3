package com.chinbiz.api.agree;

import com.chinbiz.api.setting.AppSettingRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 미등록 영업관리 설정 (docs/39, 본사 [시스템설정]-[환경설정]). MASTER_ADMIN 전용(/api/org/**).
 *  - GET  /api/org/unreg-sales      : {resendDays, cancelDays, since, waiting}
 *  - PUT  /api/org/unreg-sales      : {resendDays, cancelDays} (0 = 사용 안 함, 재발송일 < 취소일)
 *  - POST /api/org/unreg-sales/run  : 즉시 실행(스케줄러와 동일 로직) → {resent, canceled, ...}
 */
@RestController
@RequestMapping("/api/org/unreg-sales")
public class UnregisteredSaleController {

    private final UnregisteredSaleService service;
    private final AppSettingRepository settingRepo;

    public UnregisteredSaleController(UnregisteredSaleService service, AppSettingRepository settingRepo) {
        this.service = service; this.settingRepo = settingRepo;
    }

    @GetMapping
    public Map<String, Object> get() { return service.status(); }

    public record SaveRequest(Integer resendDays, Integer cancelDays) {}

    @PutMapping
    public ResponseEntity<?> save(@RequestBody SaveRequest req) {
        int r = req.resendDays() == null ? 0 : req.resendDays();
        int c = req.cancelDays() == null ? 0 : req.cancelDays();
        if (r < 0 || c < 0 || r > 365 || c > 365) return bad("일수는 0~365 사이로 입력해 주세요.");
        if (r > 0 && c > 0 && r >= c) return bad("알림톡 재발송 일수는 신청 취소 일수보다 작아야 합니다.");
        settingRepo.put(UnregisteredSaleService.K_RESEND_DAYS, String.valueOf(r));
        settingRepo.put(UnregisteredSaleService.K_CANCEL_DAYS, String.valueOf(c));
        if (settingRepo.getStr(UnregisteredSaleService.K_SINCE, null) == null)
            settingRepo.put(UnregisteredSaleService.K_SINCE, LocalDateTime.now().format(UnregisteredSaleService.SINCE_FMT));
        return ResponseEntity.ok(Map.of("message", "저장되었습니다."));
    }

    @PostMapping("/run")
    public UnregisteredSaleService.RunResult run() { return service.run(); }

    private static ResponseEntity<?> bad(String m) { return ResponseEntity.badRequest().body(Map.of("message", m)); }
}
