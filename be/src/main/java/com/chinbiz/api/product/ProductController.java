package com.chinbiz.api.product;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 상품 관리 API (본사 마스터 어드민 전용). CRUD + 필터 페이징.
 */
@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductRepository repo;
    private final com.chinbiz.api.alarm.AlarmService alarmService;
    private final com.chinbiz.api.category.CategoryRepository categoryRepo;

    public ProductController(ProductRepository repo, com.chinbiz.api.alarm.AlarmService alarmService,
                             com.chinbiz.api.category.CategoryRepository categoryRepo) {
        this.repo = repo; this.alarmService = alarmService; this.categoryRepo = categoryRepo;
    }

    public record ProductRequest(
            String name, String rewardType, Long salePrice, Long totalAllowance,
            Long categoryId, Long partnerId,
            String image1, String image2, String image3, String image4, String image5,
            Long buzzReward, Long chinkuReward, Long managerReward, Long salesCenterReward,
            Long mgmtCenterReward, Long divisionReward, Long hqReward,
            String description, String installPolicy, String returnPolicy, Boolean onSale,
            String contractEndDate, Boolean installProduct,
            Boolean simpleDelivery, Boolean cancelFeeFlag, Long cancelAmount,
            Boolean popular, Boolean recommended,
            String descBuzz, String descManager, String descPartner, String descAdmin,
            // docs/25 확장 항목
            Boolean monthlyCare, Boolean asSupport, String videoUrl, String joinUrl,
            String specEffect, String salesTarget, String productFeature, String processFlow,
            // docs/32 상품정보·SEO
            String brand, String modelName, String manufacturer, String origin, String specSize,
            String seoTitle, String seoDescription, String seoKeywords,
            // docs/34 택배비 설정
            String shippingType, Integer shippingUnitQty, Long shippingFee
    ) {}

    private Map<String, Object> dto(Product p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("name", p.getName());
        m.put("rewardType", p.getRewardType().name());
        m.put("salePrice", p.getSalePrice());
        m.put("totalAllowance", p.getTotalAllowance());
        m.put("categoryId", p.getCategoryId());
        m.put("partnerId", p.getPartnerId());
        m.put("image1", p.getImage1()); m.put("image2", p.getImage2()); m.put("image3", p.getImage3());
        m.put("image4", p.getImage4()); m.put("image5", p.getImage5());
        m.put("buzzReward", p.getBuzzReward());
        m.put("chinkuReward", p.getChinkuReward());
        m.put("managerReward", p.getManagerReward());
        m.put("salesCenterReward", p.getSalesCenterReward());
        m.put("mgmtCenterReward", p.getMgmtCenterReward());
        m.put("divisionReward", p.getDivisionReward());
        m.put("hqReward", p.getHqReward());
        m.put("description", p.getDescription());
        m.put("descBuzz", p.getDescBuzz());
        m.put("descManager", p.getDescManager());
        m.put("descPartner", p.getDescPartner());
        m.put("descAdmin", p.getDescAdmin());
        m.put("installPolicy", p.getInstallPolicy());
        m.put("returnPolicy", p.getReturnPolicy());
        m.put("onSale", p.isOnSale());
        m.put("contractEndDate", p.getContractEndDate() == null ? null : p.getContractEndDate().toString());
        m.put("installProduct", p.isInstallProduct());
        m.put("simpleDelivery", p.isSimpleDelivery());
        m.put("cancelFeeFlag", p.isCancelFeeFlag());
        m.put("cancelAmount", p.getCancelAmount());
        m.put("shippingType", p.getShippingType());
        m.put("shippingUnitQty", p.getShippingUnitQty());
        m.put("shippingFee", p.getShippingFee());
        m.put("popular", p.isPopular());
        m.put("recommended", p.isRecommended());
        m.put("monthlyCare", p.isMonthlyCare());
        m.put("joinUrl", p.getJoinUrl());
        m.put("asSupport", p.isAsSupport());
        m.put("videoUrl", p.getVideoUrl());
        m.put("specEffect", p.getSpecEffect());
        m.put("salesTarget", p.getSalesTarget());
        m.put("productFeature", p.getProductFeature());
        m.put("processFlow", p.getProcessFlow());
        m.put("brand", p.getBrand());
        m.put("modelName", p.getModelName());
        m.put("manufacturer", p.getManufacturer());
        m.put("origin", p.getOrigin());
        m.put("specSize", p.getSpecSize());
        m.put("seoTitle", p.getSeoTitle());
        m.put("seoDescription", p.getSeoDescription());
        m.put("seoKeywords", p.getSeoKeywords());
        m.put("createdAt", p.getCreatedAt() == null ? null : p.getCreatedAt().toString());
        return m;
    }

    /** 카테고리 id + 모든 하위(중/소분류) id */
    private List<Long> withDescendants(Long rootId) {
        List<com.chinbiz.api.category.Category> all = categoryRepo.findAll();
        List<Long> ids = new ArrayList<>(List.of(rootId));
        for (int i = 0; i < ids.size(); i++) {
            Long parent = ids.get(i);
            for (var c : all) if (parent.equals(c.getParentId()) && !ids.contains(c.getId())) ids.add(c.getId());
        }
        return ids;
    }

    /** 목록 (필터 + 페이징) */
    @GetMapping
    public Map<String, Object> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long partnerId,
            @RequestParam(required = false) Boolean onSale,
            @RequestParam(required = false) String keyword) {

        List<Specification<Product>> specs = new ArrayList<>();
        // 대/중분류 선택 시 하위 카테고리 상품까지 포함(상품은 주로 중/소분류에 연결 — docs/32 카테고리 검색 오류)
        if (categoryId != null) {
            List<Long> ids = withDescendants(categoryId);
            specs.add((r, q, cb) -> r.get("categoryId").in(ids));
        }
        if (partnerId != null) specs.add((r, q, cb) -> cb.equal(r.get("partnerId"), partnerId));
        if (onSale != null) specs.add((r, q, cb) -> cb.equal(r.get("onSale"), onSale));
        if (keyword != null && !keyword.isBlank())
            specs.add((r, q, cb) -> cb.like(r.get("name"), "%" + keyword.trim() + "%"));
        Specification<Product> spec = specs.stream().reduce(Specification::and).orElse(null);

        Page<Product> pg = repo.findAll(spec, PageRequest.of(Math.max(page, 0), Math.max(size, 1), Sort.by(Sort.Direction.DESC, "id")));
        return Map.of(
                "content", pg.getContent().stream().map(this::dto).toList(),
                "page", pg.getNumber(), "size", pg.getSize(),
                "totalElements", pg.getTotalElements(), "totalPages", pg.getTotalPages()
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> get(@PathVariable Long id) {
        return repo.findById(id).map(p -> ResponseEntity.ok((Object) dto(p)))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "상품을 찾을 수 없습니다.")));
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody ProductRequest req) {
        if (req.name() == null || req.name().isBlank())
            return ResponseEntity.badRequest().body(Map.of("message", "상품명을 입력해 주세요."));
        Product p = new Product();
        apply(p, req);
        repo.save(p);
        // [상품등록] 알람 (전체 버즈/매니저/센터) — docs/16
        try { alarmService.fireProductRegister(p); } catch (Exception ignore) {}
        return ResponseEntity.status(HttpStatus.CREATED).body(dto(p));
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable Long id, @RequestBody ProductRequest req) {
        Product p = repo.findById(id).orElse(null);
        if (p == null) return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "상품을 찾을 수 없습니다."));
        apply(p, req);
        repo.save(p);
        return ResponseEntity.ok(dto(p));
    }

    private long n(Long v) { return v == null ? 0L : v; }

    private void apply(Product p, ProductRequest req) {
        if (req.name() != null) p.setName(req.name().trim());
        p.setRewardType("FIXED".equals(req.rewardType()) ? Product.RewardType.FIXED : Product.RewardType.RATE);
        p.setSalePrice(n(req.salePrice()));
        p.setTotalAllowance(n(req.totalAllowance()));
        p.setCategoryId(req.categoryId());
        p.setPartnerId(req.partnerId());
        p.setImage1(req.image1()); p.setImage2(req.image2()); p.setImage3(req.image3());
        p.setImage4(req.image4()); p.setImage5(req.image5());
        p.setBuzzReward(n(req.buzzReward()));
        p.setChinkuReward(n(req.chinkuReward()));
        p.setManagerReward(n(req.managerReward()));
        p.setSalesCenterReward(n(req.salesCenterReward()));
        p.setMgmtCenterReward(n(req.mgmtCenterReward()));
        p.setDivisionReward(n(req.divisionReward()));
        p.setHqReward(n(req.hqReward()));
        p.setDescription(req.description());
        p.setDescBuzz(req.descBuzz());
        p.setDescManager(req.descManager());
        p.setDescPartner(req.descPartner());
        p.setDescAdmin(req.descAdmin());
        p.setInstallPolicy(req.installPolicy());
        p.setReturnPolicy(req.returnPolicy());
        p.setOnSale(req.onSale() == null ? true : req.onSale());
        p.setContractEndDate(parseDate(req.contractEndDate()));
        p.setInstallProduct(req.installProduct() != null && req.installProduct());
        p.setSimpleDelivery(req.simpleDelivery() != null && req.simpleDelivery());
        p.setCancelFeeFlag(req.cancelFeeFlag() != null && req.cancelFeeFlag());
        p.setCancelAmount(req.cancelAmount() == null ? 0L : req.cancelAmount());
        p.setPopular(req.popular() != null && req.popular());
        p.setRecommended(req.recommended() != null && req.recommended());
        p.setMonthlyCare(req.monthlyCare() != null && req.monthlyCare());
        // 월관리상품 회원가입 URL (docs/39) — 월관리상품일 때만 유지
        String ju = req.joinUrl() == null ? "" : req.joinUrl().trim();
        // http(s) 만 허용 (javascript: 등 스킴 차단 — 홈 버튼 href 로 사용)
        p.setJoinUrl(p.isMonthlyCare() && ju.matches("(?i)^https?://\\S+$") && ju.length() <= 500 ? ju : null);
        p.setAsSupport(req.asSupport() != null && req.asSupport());
        p.setVideoUrl(req.videoUrl());
        p.setSpecEffect(req.specEffect());
        p.setSalesTarget(req.salesTarget());
        p.setProductFeature(req.productFeature());
        p.setProcessFlow(req.processFlow());
        p.setBrand(trimOrNull(req.brand()));
        p.setModelName(trimOrNull(req.modelName()));
        p.setManufacturer(trimOrNull(req.manufacturer()));
        p.setOrigin(trimOrNull(req.origin()));
        p.setSpecSize(trimOrNull(req.specSize()));
        p.setSeoTitle(trimOrNull(req.seoTitle()));
        p.setSeoDescription(trimOrNull(req.seoDescription()));
        p.setSeoKeywords(trimOrNull(req.seoKeywords()));
        // 택배비 설정 (docs/34) — 무료면 금액 0, 기준수량은 1 이상
        String st = com.chinbiz.api.order.ShippingFee.normalizeType(req.shippingType());
        p.setShippingType(st);
        p.setShippingUnitQty(req.shippingUnitQty() == null || req.shippingUnitQty() < 1 ? 1 : req.shippingUnitQty());
        p.setShippingFee("FREE".equals(st) ? 0L : Math.max(0L, n(req.shippingFee())));
    }

    private String trimOrNull(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    /** "YYYY-MM-DD" 문자열 → LocalDate (빈값/파싱실패 → null) */
    private java.time.LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        try { return java.time.LocalDate.parse(s.trim()); } catch (Exception e) { return null; }
    }
}
