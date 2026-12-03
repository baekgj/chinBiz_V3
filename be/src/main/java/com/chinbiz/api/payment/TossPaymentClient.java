package com.chinbiz.api.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * 토스페이먼츠 결제 승인 클라이언트.
 *  - 시크릿키(본사 [관리비설정] 등록값 app_setting.toss_secret_key → 없으면 TOSS_SECRET_KEY) 가 설정되면 실제 승인 API 호출.
 *  - 미설정(로컬/미연동)이면 mock 모드: 승인 없이 DONE 처리(개발용).
 * 승인 API: POST https://api.tosspayments.com/v1/payments/confirm  (Basic base64(secretKey:))
 */
@Component
public class TossPaymentClient {

    /** 본사 [시스템설정]-[관리비설정] 에서 등록하는 결제키 (app_setting, docs/39). 미등록 시 환경변수(toss.*) 사용 */
    public static final String K_CLIENT_KEY = "toss_client_key";
    public static final String K_SECRET_KEY = "toss_secret_key";

    @Value("${toss.client-key:}") private String envClientKey;
    @Value("${toss.secret-key:}") private String envSecretKey;

    private final com.chinbiz.api.setting.AppSettingRepository settingRepo;

    public TossPaymentClient(com.chinbiz.api.setting.AppSettingRepository settingRepo) { this.settingRepo = settingRepo; }

    private static String nz(String v) { return v == null ? "" : v.trim(); }
    /** 결제창 공개키 — DB 등록값 우선, 없으면 환경변수 */
    public String clientKey() { return settingRepo.getStr(K_CLIENT_KEY, nz(envClientKey)); }
    /** 승인 시크릿키 — DB 등록값 우선, 없으면 환경변수 */
    String secretKey() { return settingRepo.getStr(K_SECRET_KEY, nz(envSecretKey)); }
    /** 키 출처: DB / ENV / NONE */
    public String clientKeySource() { return settingRepo.getStr(K_CLIENT_KEY, null) != null ? "DB" : (nz(envClientKey).isEmpty() ? "NONE" : "ENV"); }
    public String secretKeySource() { return settingRepo.getStr(K_SECRET_KEY, null) != null ? "DB" : (nz(envSecretKey).isEmpty() ? "NONE" : "ENV"); }
    /** 시크릿키 마스킹 (화면 노출용) */
    public String maskedSecret() {
        String s = secretKey();
        if (s.isEmpty()) return "";
        return s.length() <= 12 ? "****" : s.substring(0, 8) + "****" + s.substring(s.length() - 4);
    }
    @Value("${toss.api-base:https://api.tosspayments.com}") private String apiBase;

    private final ObjectMapper om = new ObjectMapper();
    private final HttpClient http = HttpClient.newHttpClient();

    public boolean enabled() { return !secretKey().isBlank(); }

    public record ConfirmResult(boolean ok, String status, String method, String cashReceiptKey, String message) {}

    /** JSON 노드에서 안전하게 문자열 추출(없거나 null이면 null) */
    private static String str(JsonNode node) {
        return node == null || node.isMissingNode() || node.isNull() ? null : node.asText();
    }

    /**
     * 결제 승인. mock 모드면 항상 성공(DONE) 반환.
     * 실제 모드면 토스 confirm 호출 후 status(DONE / WAITING_FOR_DEPOSIT 등)와
     * 결제창에서 요청한 현금영수증(cashReceipt.receiptKey) 결과를 반환.
     */
    public ConfirmResult confirm(String paymentKey, String orderId, long amount) {
        if (!enabled()) {
            return new ConfirmResult(true, "DONE", "MOCK", null, "mock 승인(테스트 키 미설정)");
        }
        try {
            String body = om.writeValueAsString(java.util.Map.of(
                    "paymentKey", paymentKey, "orderId", orderId, "amount", amount));
            String auth = Base64.getEncoder().encodeToString((secretKey() + ":").getBytes(StandardCharsets.UTF_8));
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(apiBase + "/v1/payments/confirm"))
                    .header("Authorization", "Basic " + auth)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonNode json = om.readTree(res.body());
            if (res.statusCode() / 100 == 2) {
                String status = json.path("status").asText("DONE");
                String method = json.path("method").asText("");
                String cashReceiptKey = str(json.path("cashReceipt").path("receiptKey")); // 결제창에서 발급된 현금영수증
                return new ConfirmResult(true, status, method, cashReceiptKey, null);
            }
            String msg = json.path("message").asText("결제 승인에 실패했습니다.");
            return new ConfirmResult(false, "FAILED", null, null, msg);
        } catch (Exception e) {
            return new ConfirmResult(false, "FAILED", null, null, "결제 승인 통신 오류: " + e.getMessage());
        }
    }

    public record ReceiptResult(boolean ok, String receiptKey, String message) {}

    /**
     * 현금영수증 발행 — 토스 실 API: POST /v1/cash-receipts.
     *  identityNumber: 주민번호(뒷자리 없이 전체)/휴대폰번호/사업자번호. type: "소득공제" | "지출증빙".
     *  mock 모드면 발행 없이 성공 처리.
     */
    public ReceiptResult issueCashReceipt(String orderId, long amount, String orderName, String identityNumber, String type) {
        if (!enabled()) return new ReceiptResult(true, "MOCK-CASH-" + orderId, "mock 현금영수증(키 미설정)");
        try {
            String body = om.writeValueAsString(java.util.Map.of(
                    "orderId", orderId, "orderName", orderName == null ? "결제" : orderName,
                    "amount", amount, "customerIdentityNumber", identityNumber == null ? "" : identityNumber,
                    "type", type == null ? "소득공제" : type));
            String auth = Base64.getEncoder().encodeToString((secretKey() + ":").getBytes(StandardCharsets.UTF_8));
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(apiBase + "/v1/cash-receipts"))
                    .header("Authorization", "Basic " + auth)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonNode json = om.readTree(res.body());
            if (res.statusCode() / 100 == 2) {
                String key = json.path("receiptKey").asText(json.path("cashReceiptKey").asText("ISSUED"));
                return new ReceiptResult(true, key, null);
            }
            return new ReceiptResult(false, null, json.path("message").asText("현금영수증 발행 실패"));
        } catch (Exception e) {
            return new ReceiptResult(false, null, "현금영수증 통신 오류: " + e.getMessage());
        }
    }
}
