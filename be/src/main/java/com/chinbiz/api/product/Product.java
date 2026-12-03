package com.chinbiz.api.product;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 상품. 수당유형(RATE/FIXED), 판매가/총수당, 카테고리·파트너사, 이미지 5개,
 * 7주체 역할별 수당, 상품설명/설치·반품 규정, 판매여부.
 */
@Entity
@Table(name = "product")
public class Product {

    public enum RewardType { RATE, FIXED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "reward_type", nullable = false, length = 10)
    private RewardType rewardType = RewardType.RATE;

    @Column(name = "sale_price")
    private Long salePrice = 0L;

    @Column(name = "total_allowance")
    private Long totalAllowance = 0L;

    @Column(name = "category_id")
    private Long categoryId;

    @Column(name = "partner_id")
    private Long partnerId;

    @Column(length = 500) private String image1;
    @Column(length = 500) private String image2;
    @Column(length = 500) private String image3;
    @Column(length = 500) private String image4;
    @Column(length = 500) private String image5;

    // 7주체 역할별 수당 (RATE=%*100 bp 또는 %, FIXED=원). 여기선 정수로 저장.
    @Column(name = "buzz_reward") private Long buzzReward = 0L;
    @Column(name = "chinku_reward") private Long chinkuReward = 0L;
    @Column(name = "manager_reward") private Long managerReward = 0L;
    @Column(name = "sales_center_reward") private Long salesCenterReward = 0L;
    @Column(name = "mgmt_center_reward") private Long mgmtCenterReward = 0L;
    @Column(name = "division_reward") private Long divisionReward = 0L;
    @Column(name = "hq_reward") private Long hqReward = 0L;

    @Column(columnDefinition = "LONGTEXT") private String description;   // 비로그인 전용 상품설명(구 desc_guest) + 역할별 미등록 시 폴백
    // 대상별 상품설명 (docs/18): 버즈/매니저/파트너/관리자 (비로그인 = description)
    @Column(name = "desc_buzz", columnDefinition = "LONGTEXT") private String descBuzz;
    @Column(name = "desc_manager", columnDefinition = "LONGTEXT") private String descManager;
    @Column(name = "desc_partner", columnDefinition = "LONGTEXT") private String descPartner;
    @Column(name = "desc_admin", columnDefinition = "LONGTEXT") private String descAdmin;
    @Column(name = "install_policy", columnDefinition = "TEXT") private String installPolicy;
    @Column(name = "return_policy", columnDefinition = "TEXT") private String returnPolicy;

    @Column(name = "on_sale", nullable = false) private boolean onSale = true;

    /** 계약(영업) 종료일 — 캘린더 선택. null이면 종료일 없음. (docs/07 상품마켓 D-day 표시 근거) */
    @Column(name = "contract_end_date") private LocalDate contractEndDate;

    /** 설치상품 여부 (체크박스). true=설치형 상품 */
    @Column(name = "install_product", nullable = false) private boolean installProduct = false;

    /** 단순배송상품 여부 (체크박스). true=단순배송 → 관리마켓/교육관리에서 제외 */
    @Column(name = "simple_delivery", nullable = false) private boolean simpleDelivery = false;

    /** 취소 시 매니저 보전비 있음 (체크박스) */
    @Column(name = "cancel_fee_flag", nullable = false) private boolean cancelFeeFlag = false;

    /** 취소비용(매니저 보전비, 원) — cancel_fee_flag=true 일 때 사용 */
    @Column(name = "cancel_amount") private Long cancelAmount = 0L;

    /** 택배비 설정 (docs/34) — FREE(택배비없음) / PER_QTY(개별부과) / PER_ADDRESS(배송지별부과) / PER_ADDRESS_QTY(배송지별개별부과) */
    @Column(name = "shipping_type", length = 20) private String shippingType = "FREE";
    /** 택배비 부과 기준 수량 — PER_QTY / PER_ADDRESS_QTY 에서 (N)개 상품당 */
    @Column(name = "shipping_unit_qty") private Integer shippingUnitQty = 1;
    /** 택배비 금액(원) — 기준 단위당 부과 금액 */
    @Column(name = "shipping_fee") private Long shippingFee = 0L;

    // 상품 특성 플래그 (docs/25) — 키워드 태그 위 노출
    @Column(name = "monthly_care", nullable = false) private boolean monthlyCare = false; // 월관리상품 여부
    @Column(name = "as_support", nullable = false) private boolean asSupport = false;     // AS지원상품 여부
    // 월관리상품 회원가입 페이지 URL (docs/39) — 홈 상품상세 [등록하기] 버튼 이동 대상
    @Column(name = "join_url", length = 500) private String joinUrl;

    // 상품영상 URL (docs/25) — 상품설명 위 / 상세화면 자동재생
    @Column(name = "video_url", length = 500) private String videoUrl;

    // 상세 설명 확장 4종 (docs/25) — 에디터 HTML, 등록 내용 있을 때만 노출
    @Column(name = "spec_effect", columnDefinition = "LONGTEXT") private String specEffect;       // 핵심스펙/효과
    @Column(name = "sales_target", columnDefinition = "LONGTEXT") private String salesTarget;     // 영업대상
    @Column(name = "product_feature", columnDefinition = "LONGTEXT") private String productFeature; // 상품특성
    @Column(name = "process_flow", columnDefinition = "LONGTEXT") private String processFlow;     // 처리프로세스

    // 상품정보 고시 + 검색엔진 최적화(SEO) (docs/32) — HOME 상품상세 [상품 정보]·메타태그·구조화 데이터(JSON-LD)
    @Column(length = 100) private String brand;                                   // 브랜드
    @Column(name = "model_name", length = 100) private String modelName;          // 모델명
    @Column(length = 100) private String manufacturer;                            // 제조사
    @Column(length = 100) private String origin;                                  // 원산지
    @Column(name = "spec_size", length = 255) private String specSize;            // 규격/크기·용량
    @Column(name = "seo_title", length = 150) private String seoTitle;            // 검색 노출 제목(미입력 시 상품명)
    @Column(name = "seo_description", length = 500) private String seoDescription; // 검색 노출 설명(미입력 시 상품설명 요약)
    @Column(name = "seo_keywords", length = 500) private String seoKeywords;      // 검색 키워드(콤마 구분)

    // 키워드 태그 (마켓 배지). 상품등록 시 선택
    @Column(name = "kw_popular", nullable = false) private boolean popular = false;      // 인기
    @Column(name = "kw_recommended", nullable = false) private boolean recommended = false; // 추천

    @Column(name = "created_at", nullable = false, updatable = false) private LocalDateTime createdAt;
    @Column(name = "updated_at") private LocalDateTime updatedAt;

    @PrePersist void onCreate() { createdAt = LocalDateTime.now(); updatedAt = createdAt; }
    @PreUpdate void onUpdate() { updatedAt = LocalDateTime.now(); }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String v) { name = v; }
    public RewardType getRewardType() { return rewardType; }
    public void setRewardType(RewardType v) { rewardType = v; }
    public Long getSalePrice() { return salePrice; }
    public void setSalePrice(Long v) { salePrice = v; }
    public Long getTotalAllowance() { return totalAllowance; }
    public void setTotalAllowance(Long v) { totalAllowance = v; }
    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long v) { categoryId = v; }
    public Long getPartnerId() { return partnerId; }
    public void setPartnerId(Long v) { partnerId = v; }
    public String getImage1() { return image1; } public void setImage1(String v) { image1 = v; }
    public String getImage2() { return image2; } public void setImage2(String v) { image2 = v; }
    public String getImage3() { return image3; } public void setImage3(String v) { image3 = v; }
    public String getImage4() { return image4; } public void setImage4(String v) { image4 = v; }
    public String getImage5() { return image5; } public void setImage5(String v) { image5 = v; }
    public Long getBuzzReward() { return buzzReward; } public void setBuzzReward(Long v) { buzzReward = v; }
    public Long getChinkuReward() { return chinkuReward; } public void setChinkuReward(Long v) { chinkuReward = v; }
    public Long getManagerReward() { return managerReward; } public void setManagerReward(Long v) { managerReward = v; }
    public Long getSalesCenterReward() { return salesCenterReward; } public void setSalesCenterReward(Long v) { salesCenterReward = v; }
    public Long getMgmtCenterReward() { return mgmtCenterReward; } public void setMgmtCenterReward(Long v) { mgmtCenterReward = v; }
    public Long getDivisionReward() { return divisionReward; } public void setDivisionReward(Long v) { divisionReward = v; }
    public Long getHqReward() { return hqReward; } public void setHqReward(Long v) { hqReward = v; }
    public String getDescription() { return description; } public void setDescription(String v) { description = v; }
    public String getDescBuzz() { return descBuzz; } public void setDescBuzz(String v) { descBuzz = v; }
    public String getDescManager() { return descManager; } public void setDescManager(String v) { descManager = v; }
    public String getDescPartner() { return descPartner; } public void setDescPartner(String v) { descPartner = v; }
    public String getDescAdmin() { return descAdmin; } public void setDescAdmin(String v) { descAdmin = v; }
    public String getInstallPolicy() { return installPolicy; } public void setInstallPolicy(String v) { installPolicy = v; }
    public String getReturnPolicy() { return returnPolicy; } public void setReturnPolicy(String v) { returnPolicy = v; }
    public boolean isOnSale() { return onSale; } public void setOnSale(boolean v) { onSale = v; }
    public LocalDate getContractEndDate() { return contractEndDate; } public void setContractEndDate(LocalDate v) { contractEndDate = v; }
    public boolean isInstallProduct() { return installProduct; } public void setInstallProduct(boolean v) { installProduct = v; }
    public boolean isSimpleDelivery() { return simpleDelivery; } public void setSimpleDelivery(boolean v) { simpleDelivery = v; }
    public boolean isCancelFeeFlag() { return cancelFeeFlag; } public void setCancelFeeFlag(boolean v) { cancelFeeFlag = v; }
    public Long getCancelAmount() { return cancelAmount; } public void setCancelAmount(Long v) { cancelAmount = v; }
    public String getShippingType() { return shippingType == null ? "FREE" : shippingType; } public void setShippingType(String v) { shippingType = v; }
    public Integer getShippingUnitQty() { return shippingUnitQty == null ? 1 : shippingUnitQty; } public void setShippingUnitQty(Integer v) { shippingUnitQty = v; }
    public Long getShippingFee() { return shippingFee == null ? 0L : shippingFee; } public void setShippingFee(Long v) { shippingFee = v; }
    public boolean isPopular() { return popular; } public void setPopular(boolean v) { popular = v; }
    public boolean isRecommended() { return recommended; } public void setRecommended(boolean v) { recommended = v; }
    public boolean isMonthlyCare() { return monthlyCare; } public void setMonthlyCare(boolean v) { monthlyCare = v; }
    public String getJoinUrl() { return joinUrl; } public void setJoinUrl(String v) { joinUrl = v; }
    public boolean isAsSupport() { return asSupport; } public void setAsSupport(boolean v) { asSupport = v; }
    public String getVideoUrl() { return videoUrl; } public void setVideoUrl(String v) { videoUrl = v; }
    public String getSpecEffect() { return specEffect; } public void setSpecEffect(String v) { specEffect = v; }
    public String getSalesTarget() { return salesTarget; } public void setSalesTarget(String v) { salesTarget = v; }
    public String getProductFeature() { return productFeature; } public void setProductFeature(String v) { productFeature = v; }
    public String getProcessFlow() { return processFlow; } public void setProcessFlow(String v) { processFlow = v; }
    public String getBrand() { return brand; } public void setBrand(String v) { brand = v; }
    public String getModelName() { return modelName; } public void setModelName(String v) { modelName = v; }
    public String getManufacturer() { return manufacturer; } public void setManufacturer(String v) { manufacturer = v; }
    public String getOrigin() { return origin; } public void setOrigin(String v) { origin = v; }
    public String getSpecSize() { return specSize; } public void setSpecSize(String v) { specSize = v; }
    public String getSeoTitle() { return seoTitle; } public void setSeoTitle(String v) { seoTitle = v; }
    public String getSeoDescription() { return seoDescription; } public void setSeoDescription(String v) { seoDescription = v; }
    public String getSeoKeywords() { return seoKeywords; } public void setSeoKeywords(String v) { seoKeywords = v; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
