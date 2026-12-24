-- =====================================================================
--  친비즈(ChinBiz) V3 · DB 스키마 (chin4)
--  생성 기준: 2026-07-20  (JPA ddl-auto=update 로 생성된 실제 스키마 덤프)
--  실행: mysql -u root -p chin4 < db\schema_chin4.sql
--        (DB/계정은 db\init_chin4.sql 로 먼저 생성)
--  주의: 테이블은 평소 애플리케이션 기동 시 ddl-auto 가 자동 생성/변경함.
--        본 파일은 신규 서버 배포·문서화용 스냅샷.
--  참고: center_code(지역 본부/센터 코드)는 참조 데이터가 필요 → 별도 적재.
-- =====================================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS=0;

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `allowance` (
  `member_id` varchar(60) COLLATE utf8mb4_unicode_ci NOT NULL,
  `member_type` enum('BUZZ','BUZZ_CENTER','DIVISION','HQ','MANAGER','MANAGER_CENTER','MASTER','TOPBUZZ') COLLATE utf8mb4_unicode_ci NOT NULL,
  `order_no` varchar(60) COLLATE utf8mb4_unicode_ci NOT NULL,
  `type` enum('CANCEL','CANCEL_FEE','ORDER') COLLATE utf8mb4_unicode_ci NOT NULL,
  `account_holder` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `account_number` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `amount` bigint DEFAULT NULL,
  `bank_name` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `confirm_date` date DEFAULT NULL,
  `contract_date` date DEFAULT NULL,
  `fixed_date` datetime(6) DEFAULT NULL,             -- 확정일자
  `fixed_month` varchar(6) COLLATE utf8mb4_unicode_ci DEFAULT NULL, -- 확정월(YYYYMM)
  `created_at` datetime(6) NOT NULL,
  `handler_id` varchar(60) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `paid` bit(1) NOT NULL,
  `paid_date` date DEFAULT NULL,
  `partner_id` bigint DEFAULT NULL,
  `product_id` bigint DEFAULT NULL,
  `seq` bigint NOT NULL AUTO_INCREMENT,
  `status` enum('CP','MP') COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  PRIMARY KEY (`member_id`,`member_type`,`order_no`,`type`),
  UNIQUE KEY `seq` (`seq`)
) ENGINE=InnoDB AUTO_INCREMENT=62 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

--
-- 정산(수당지급) 테이블 — 회원·확정월 단위 지급 관리
--
CREATE TABLE IF NOT EXISTS `allowance_payment` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `member_id` varchar(60) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `member_type` enum('BUZZ','BUZZ_CENTER','DIVISION','HQ','MANAGER','MANAGER_CENTER','MASTER','TOPBUZZ') COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `fixed_month` varchar(6) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `payment_amount` bigint DEFAULT NULL,
  `created_date` datetime(6) DEFAULT NULL,
  `payment_flag` char(1) COLLATE utf8mb4_unicode_ci DEFAULT 'N',
  `payment_date` datetime(6) DEFAULT NULL,
  `account_holder` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `account_number` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `account_bankname` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `category` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) NOT NULL,
  `level` enum('LARGE','MEDIUM','SMALL') COLLATE utf8mb4_unicode_ci NOT NULL,
  `name` varchar(60) COLLATE utf8mb4_unicode_ci NOT NULL,
  `parent_id` bigint DEFAULT NULL,
  `status` enum('ACTIVE','INACTIVE') COLLATE utf8mb4_unicode_ci NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=8 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `center_code` (
  `idx` bigint NOT NULL,
  `head_code` varchar(40) DEFAULT NULL,
  `head_name` varchar(255) DEFAULT NULL,
  `center_code` varchar(40) DEFAULT NULL,
  `center_name` varchar(255) DEFAULT NULL,
  `Head_code_idx` int DEFAULT NULL COMMENT '지원센터가 소속된 교육센터의  idx 값',
  `status` varchar(255) DEFAULT NULL,
  `Regdate` datetime DEFAULT NULL COMMENT '등록일 ',
  `search_key` varchar(255) DEFAULT NULL,
  `match_key` varchar(255) DEFAULT NULL,
  `name` varchar(100) DEFAULT NULL,
  `fix_idx` bigint DEFAULT NULL COMMENT '할당된 본부장/센터장 user.id',
  PRIMARY KEY (`idx`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb3;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `education` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `approved` bit(1) NOT NULL,
  `approved_at` datetime(6) DEFAULT NULL,
  `approver_id` bigint DEFAULT NULL,
  `completed` bit(1) NOT NULL,
  `completed_at` datetime(6) DEFAULT NULL,
  `auto_assign` bit(1) NOT NULL DEFAULT b'0',  -- 교육완료 시 자동배정 허용 동의(동의=1/미동의=0)
  `created_at` datetime(6) NOT NULL,
  `manager_id` bigint NOT NULL,
  `manager_referral_code` varchar(60) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `partner_id` bigint DEFAULT NULL,
  `product_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_edu_product_manager` (`product_id`,`manager_id`)
) ENGINE=InnoDB AUTO_INCREMENT=6 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `notice` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `all_flag` bit(1) NOT NULL,
  `content` text COLLATE utf8mb4_unicode_ci,
  `created_at` datetime(6) NOT NULL,
  `published` bit(1) NOT NULL,
  `target_id` bigint DEFAULT NULL,
  `target_type` enum('BUZZ','CENTER','DIVISION','MANAGER') COLLATE utf8mb4_unicode_ci NOT NULL,
  `title` varchar(200) COLLATE utf8mb4_unicode_ci NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=17 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `partner` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `sale_id` varchar(60) COLLATE utf8mb4_unicode_ci DEFAULT NULL,   -- 영업본부(본부 계정 user.user_id)
  `account_holder` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `account_number` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `address` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `address_detail` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `bank_name` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `business_number` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `ceo_name` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `ceo_phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,       -- 대표자 핸드폰 (docs/27)
  `company_name` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL,
  `company_phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `email` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `manager_name` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `manager_phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `partner_id` varchar(30) COLLATE utf8mb4_unicode_ci NOT NULL,
  `password` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `zipcode` varchar(10) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_partner_partner_id` (`partner_id`)
) ENGINE=InnoDB AUTO_INCREMENT=15 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- 파트너사 입점 상담신청 (home 입점제안 접수 → 본사 파트너사관리 [상담신청])
--   status: NEW(접수) / DONE(상담완료) / CANCELED(신청취소)
--
CREATE TABLE IF NOT EXISTS `partner_inquiry` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `company_name` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `contact_name` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `phone` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `email` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `stage` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `message` text COLLATE utf8mb4_unicode_ci,
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `product` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `buzz_reward` bigint DEFAULT NULL,
  `category_id` bigint DEFAULT NULL,
  `chinku_reward` bigint DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `description` longtext COLLATE utf8mb4_unicode_ci,
  `division_reward` bigint DEFAULT NULL,
  `hq_reward` bigint DEFAULT NULL,
  `image1` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `image2` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `image3` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `image4` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `image5` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `install_policy` text COLLATE utf8mb4_unicode_ci,
  `manager_reward` bigint DEFAULT NULL,
  `mgmt_center_reward` bigint DEFAULT NULL,
  `name` varchar(150) COLLATE utf8mb4_unicode_ci NOT NULL,
  `on_sale` bit(1) NOT NULL,
  `partner_id` bigint DEFAULT NULL,
  `return_policy` text COLLATE utf8mb4_unicode_ci,
  `reward_type` enum('FIXED','RATE') COLLATE utf8mb4_unicode_ci NOT NULL,
  `sale_price` bigint DEFAULT NULL,
  `sales_center_reward` bigint DEFAULT NULL,
  `total_allowance` bigint DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `contract_end_date` date DEFAULT NULL,
  `install_product` bit(1) NOT NULL,
  `simple_delivery` bit(1) NOT NULL DEFAULT b'0',   -- 단순배송상품 여부
  `cancel_fee_flag` bit(1) NOT NULL DEFAULT b'0',   -- 취소 시 매니저 보전비 있음
  `cancel_amount` bigint DEFAULT 0,                 -- 취소비용(매니저 보전비, 원)
  `shipping_type` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT 'FREE', -- 택배비 설정(FREE/PER_QTY/PER_ADDRESS/PER_ADDRESS_QTY, docs/34)
  `shipping_unit_qty` int DEFAULT 1,               -- 택배비 기준수량((N)개 상품당)
  `shipping_fee` bigint DEFAULT 0,                 -- 택배비 금액(원)
  `kw_popular` bit(1) NOT NULL,
  `kw_recommended` bit(1) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=12 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `sale` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `address` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `address_detail` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `business_number` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `sub_business_number` varchar(4) COLLATE utf8mb4_unicode_ci DEFAULT NULL,  -- 종사업자번호 (docs/38)
  `business_type` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,       -- 업태 (docs/38)
  `business_item` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,       -- 업종 (docs/38)
  `buzz_id` bigint DEFAULT NULL,
  `category_id` bigint DEFAULT NULL,
  `ceo_name` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `ceo_phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,       -- 대표자 핸드폰 (docs/27)
  `company_name` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `company_phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `email` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `manager_id` bigint DEFAULT NULL,
  `manager_name` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `memo` text COLLATE utf8mb4_unicode_ci,
  `phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `product_id` bigint DEFAULT NULL,
  `status` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `zipcode` varchar(10) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `parent_id` bigint DEFAULT NULL,
  `order_no` varchar(60) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `manager_dated_at` datetime(6) DEFAULT NULL,     -- 매니저 배정(영업권확보) 일시
  `customer_center_id` bigint DEFAULT NULL,         -- 고객 주소 → center_code.idx (매니저 지역 배정 기준)
  `install_photos` text COLLATE utf8mb4_unicode_ci,  -- 현장설치 사진 URL(콤마)
  `agree_check` varchar(1) COLLATE utf8mb4_unicode_ci DEFAULT 'N', -- 개인정보 3자제공 동의 (docs/27)
  `agree_date` datetime(6) DEFAULT NULL,
  `consent_resent_at` datetime(6) DEFAULT NULL,      -- 미등록 영업관리: 미동의 알림톡 재발송 일시 (docs/39)
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=27 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `user` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `address` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `address_detail` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `agree_marketing` bit(1) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `email` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `name` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL,
  `password` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `referral_code` varchar(60) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `role` enum('BUZZ','CENTER_ADMIN','DIVISION_ADMIN','MANAGER','MASTER_ADMIN','PARTNER') COLLATE utf8mb4_unicode_ci NOT NULL,
  `user_id` varchar(30) COLLATE utf8mb4_unicode_ci NOT NULL,
  `zipcode` varchar(10) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `sales_center_id` bigint DEFAULT NULL,
  `account_holder` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `account_number` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `bank_name` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `status` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  -- 매니저 신청/승인/활동센터는 manager_center 테이블 참조 (docs/19에서 user.manager_* 제거)
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_user_id` (`user_id`)
) ENGINE=InnoDB AUTO_INCREMENT=41 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

-- 약관/동의서 (본사 [약관설정], docs/15)
CREATE TABLE IF NOT EXISTS `terms` (
  `code` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL,
  `title` varchar(120) COLLATE utf8mb4_unicode_ci NOT NULL,
  `content` longtext COLLATE utf8mb4_unicode_ci,
  `sort_order` int DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 약관 동의 이력 (센터/본부 최초 로그인 동의)
CREATE TABLE IF NOT EXISTS `term_agreement` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `login_id` varchar(60) COLLATE utf8mb4_unicode_ci NOT NULL,
  `term_code` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL,
  `role` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `ip` varchar(60) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `agreed_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_term_agreement_login_code` (`login_id`,`term_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 알람 설정 (본사 [시스템설정]-[알람설정], docs/16)
CREATE TABLE IF NOT EXISTS `alram_setting` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `process_code` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL,
  `process_name` varchar(60) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `trigger_desc` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `sort_order` int DEFAULT NULL,
  `target` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `target_order` int DEFAULT NULL,
  `message` text COLLATE utf8mb4_unicode_ci,
  `enabled` bit(1) NOT NULL DEFAULT b'0',
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_alram_setting_proc_target` (`process_code`,`target`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 매니저 활동센터 신청 (다중센터, docs/19)
CREATE TABLE IF NOT EXISTS `manager_center` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `buzz_id` bigint NOT NULL,
  `center_id` bigint NOT NULL,
  `apply_date` date DEFAULT NULL,
  `approve_date` date DEFAULT NULL,
  `status` varchar(1) COLLATE utf8mb4_unicode_ci DEFAULT 'I',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_manager_center_buzz_center` (`buzz_id`,`center_id`),
  KEY `idx_manager_center_center` (`center_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 환경설정 키-값 (본사 [환경설정] 추천마일리지 등, docs/18)
CREATE TABLE IF NOT EXISTS `app_setting` (
  `code` varchar(60) COLLATE utf8mb4_unicode_ci NOT NULL,
  `value` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 발생 알람 (docs/16)
CREATE TABLE IF NOT EXISTS `alram` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `process_code` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `target` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `recipient_id` varchar(60) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `recipient_name` varchar(60) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `recipient_role` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `message` text COLLATE utf8mb4_unicode_ci,
  `ref_type` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `ref_id` bigint DEFAULT NULL,
  `read_flag` varchar(1) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'N',
  `read_at` datetime(6) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_alram_recipient` (`recipient_id`),
  KEY `idx_alram_process` (`process_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 본사 RBAC 담당자 지정 (docs/20 Task4). 행 없음 = 슈퍼(전체 접근).
CREATE TABLE IF NOT EXISTS `admin_scope` (
  `login_id` varchar(60) COLLATE utf8mb4_unicode_ci NOT NULL,
  `areas` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  PRIMARY KEY (`login_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 고객 동의 기록 (docs/27) — provide(개인정보3자제공) / marketing(마케팅동의)
CREATE TABLE IF NOT EXISTS `agree` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `agree_type` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `name` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `email` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `address` varchar(400) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `agree_check` varchar(1) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'N',
  `agree_date` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_agree_lookup` (`agree_type`,`name`,`phone`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

SET FOREIGN_KEY_CHECKS=1;


-- ── [2026-10-29] docs/32 신규 테이블 (product 상품정보·SEO 컬럼 8종 / app_setting.value 1000 은 migration_new_fields.sql 참조) ──
-- 교육자료 (본사 [교육관리]-[교육자료 등록]) — 파일은 BE app.edu-dir(기본 ./edu-materials) 에 저장
CREATE TABLE IF NOT EXISTS `edu_material` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `product_id` bigint NOT NULL,
  `title` varchar(200) COLLATE utf8mb4_unicode_ci NOT NULL,
  `description` text COLLATE utf8mb4_unicode_ci,
  `stored_name` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL,
  `original_name` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `content_type` varchar(150) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `file_size` bigint DEFAULT NULL,
  `created_by` varchar(60) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_edu_material_product` (`product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 교육자료 다운로드 이력 (Insert-Only) — 상품 자료 전체 다운로드 시 매니저 [교육완료] 활성화
CREATE TABLE IF NOT EXISTS `edu_material_download` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `material_id` bigint NOT NULL,
  `product_id` bigint NOT NULL,
  `manager_id` bigint NOT NULL,
  `downloaded_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_edu_dl_manager_product` (`manager_id`,`product_id`),
  KEY `idx_edu_dl_material` (`material_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- HOME 광고 (본사 [광고관리]) — 이미지는 ad_chinbiz_image (리사이징 PC/모바일 URL)
CREATE TABLE IF NOT EXISTS `ad_chinbiz` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `title` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `area_id` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL,
  `position` enum('MAIN') COLLATE utf8mb4_unicode_ci NOT NULL,
  `ad_type` enum('BANNER','LAYER_POPUP','SLIDE') COLLATE utf8mb4_unicode_ci NOT NULL,
  `published` bit(1) NOT NULL,
  `image_count` int NOT NULL,
  `area_height` int DEFAULT NULL,
  `width_mode` varchar(10) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'DEFAULT',
  `area_width` int DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ad_area_id` (`area_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `ad_chinbiz_image` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `ad_id` bigint NOT NULL,
  `sort_order` int NOT NULL,
  `image_url` varchar(500) COLLATE utf8mb4_unicode_ci NOT NULL,
  `mobile_url` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `link_url` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `alt_text` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `width` int DEFAULT NULL,
  `height` int DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_ad_image_ad` (`ad_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ── [partner_order / order_delivery] 단순배송상품 주문 (docs/33) ─────────
-- HOME 상품상세(카카오 링크 refId·ordNo) [구매하기] → 주문서 → 결제하기(무통장). 주문상태: 접수/입금/배송완료/취소
CREATE TABLE IF NOT EXISTS `partner_order` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_no` varchar(60) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `sale_id` bigint DEFAULT NULL,
  `product_id` bigint DEFAULT NULL,
  `partner_id` bigint DEFAULT NULL,
  `product_name` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `sale_price` bigint DEFAULT NULL,
  `quantity` int NOT NULL,
  `total_amount` bigint DEFAULT NULL,
  `shipping_fee` bigint DEFAULT 0,                 -- 택배비(원, docs/34) — total_amount 에 포함
  `pay_method` varchar(10) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `status` varchar(10) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `orderer_name` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `orderer_tel` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `orderer_mobile` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `orderer_email` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `orderer_zipcode` varchar(10) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `orderer_address` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `orderer_address_detail` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_order_partner` (`partner_id`),
  KEY `idx_order_sale` (`sale_id`, `order_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `order_delivery` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_id` bigint NOT NULL,
  `receiver_name` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `receiver_mobile` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `zipcode` varchar(10) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `address` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `address_detail` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `quantity` int NOT NULL,
  `courier_code` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `invoice_no` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `delivery_status` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `tracking_detail` varchar(300) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `tracked_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_order_delivery_order` (`order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `alimtalk_template` (
  `event_code` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL,
  `button_json` text COLLATE utf8mb4_unicode_ci,
  `enabled` varchar(1) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `event_name` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `failover` varchar(1) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `fmessage` text COLLATE utf8mb4_unicode_ci,
  `fsubject` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `message` text COLLATE utf8mb4_unicode_ci,
  `subject` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `tpl_code` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `channel` varchar(12) COLLATE utf8mb4_unicode_ci DEFAULT NULL,      -- ALIMTALK/SMS/AD_SMS/PUSH (docs/42)
  `group_code` varchar(2) COLLATE utf8mb4_unicode_ci DEFAULT NULL,    -- A~F (X=폐기)
  `updated_at` datetime(6) DEFAULT NULL,
  PRIMARY KEY (`event_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE IF NOT EXISTS `alimtalk_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) NOT NULL,
  `event_code` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `message` text COLLATE utf8mb4_unicode_ci,
  `mid` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `receiver` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `recv_name` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `ref_id` bigint DEFAULT NULL,
  `result` varchar(10) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `result_code` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `result_message` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `test_mode` varchar(1) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `tpl_code` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `channel` varchar(12) COLLATE utf8mb4_unicode_ci DEFAULT NULL,      -- ALIMTALK/SMS/LMS/AD_SMS (docs/42)
  PRIMARY KEY (`id`),
  KEY `idx_alimtalk_log_ref` (`event_code`,`ref_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
-- 광고 수신거부 번호 (docs/42) — AD_SMS 발송 제외
CREATE TABLE IF NOT EXISTS `message_optout` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `phone` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `source` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `memo` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_by` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_message_optout_phone` (`phone`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
