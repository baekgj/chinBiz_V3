# CLAUDE_MASTER.md · 본사 어드민 (HQ Master / `MASTER_ADMIN`)

> 본사 마스터 어드민 작업 시 이 문서를 우선 참조한다. 공통 규칙(스택·DB·인증·역할 라우팅·가드)은 루트 `CLAUDE.md` 참조.
> **우선순위 2 · 구축 완료**

## 개요
- 역할: `MASTER_ADMIN` (전체 총괄). 실무 분리용 4대 담당자(ROLE_MD/OP/FIN/CS)는 시스템 설정에서 시각적 정의(실 RBAC 세분화는 향후).
- 접근: 홈(8001) `/login` → `admin`/`sample1234!` → `http://localhost:3100/master`.
- 테마: **다크 네이비 + 블루·청록 그라디언트** (`--color-navy-*`, `--color-brand-*`, `cyan`).
- 가드: `admin/src/app/master/layout.tsx` 의 `AuthGuard allow={["MASTER_ADMIN"]}` → 비로그인 홈 로그인, 권한 불일치 시 본인 워크스페이스로 이동.

## 파일 구조
- `admin/src/app/master/layout.tsx` — 셸(AuthGuard + `Sidebar` + `Topbar`)
- `admin/src/app/master/page.tsx` — 대시보드
- `admin/src/app/master/partners/` — 파트너사 관리(리스트 `page.tsx`, 등록 `new/page.tsx`, 수정 `[id]/page.tsx`)
- `admin/src/app/master/products/page.tsx` — 상품 관리 + 7단계 분배 시뮬레이터
- `admin/src/app/master/organization/page.tsx` — 조직망 관리
- `admin/src/app/master/settlement/page.tsx` — 수당·정산(OTP 게이트)
- `admin/src/app/master/complaints/page.tsx` — 민원(Freeze)
- `admin/src/app/master/settings/page.tsx` — 시스템 설정(RBAC/토글)
- 공통 컴포넌트: `components/Sidebar.tsx`, `Topbar.tsx`, `Icon.tsx`, `ui.tsx`, `nav.ts`(LNB 7메뉴), `AuthGuard.tsx`
- 파트너 폼: `components/master/PartnerForm.tsx`

## LNB 7메뉴 (`components/nav.ts`)
대시보드 / 파트너사 관리 / 상품 관리 / 조직망 관리 / 수당 및 정산 관리 / 민원 관리 센터 / 시스템 설정 (경로 `/master`, `/master/partners` …)

## 화면별 현황
| 메뉴 | 상태 | 내용 |
|---|---|---|
| 대시보드 | mock | GMV ₩2,450,000,000·순수익 ₩184,000,000 그라디언트 KPI + 플랫폼 가동 현황(파트너42/상품128/본부5/센터24/매니저350/버즈12,400) + 처리대기·실시간 피드 |
| **파트너사 관리** | **✅ 실 BE 연동(CRUD)** | 아래 별도 항목 |
| **상품 관리** | **✅ 실 BE 연동** | LNB 하위메뉴(카테고리 관리/상품 등록/상품 리스트). 아래 별도 항목 |
| **조직망 관리** | **✅ 실 BE 연동** | 하위메뉴(본부·센터 등록/회원 리스트/조직 관리 트리). 아래 별도 항목 |
| 수당·정산 | mock | 2차 인증(OTP) 게이트 → CP/MP append-only 원장(역정산 예시)·출금 승인 |
| 민원 센터 | mock | VOC 리스트 + 수당 확정 동결(SETTLEMENT_FREEZE) 토글 |
| 시스템 설정 | mock | RBAC 4담당자 + 배정 알고리즘 토글(선착순/리매칭/우회/크로스센터) |

## ★ 파트너사 관리 (실 BE 연동 · `docs/03.txt`)
- **partner 테이블** CRUD. API는 `/api/partners/**` (`hasRole("MASTER_ADMIN")`).
  - `GET /api/partners?page=&size=` 페이징 목록
  - `POST /api/partners` 등록 (비번 BCrypt, 아이디 user+partner 양쪽 중복검사)
  - `GET /api/partners/{id}` 단건 / `PUT /api/partners/{id}` 수정(비번 비우면 유지)
  - `GET /api/partners/check-id?loginId=` **user·partner 양쪽 중복확인**
- BE: `com.chinbiz.api.partner`(`Partner`, `PartnerRepository`, `PartnerController`, `dto/*`).
- FE: 리스트(등록버튼·페이징·상호명 클릭→수정), 폼 14필드(계정/회사/담당자/정산계좌)+다음 우편번호+중복확인. `admin/src/lib/api.ts`가 JWT Bearer 자동 첨부.
- 검증 완료: 등록→리스트→페이징(12건 2p)→수정(상호명·비번)→중복확인→비인증 403.

## ★ 상품 관리 (하위메뉴 · docs/04.txt A · 실 BE 연동)
LNB 상품 관리 아래 하위메뉴: **카테고리 관리 / 상품 등록 / 상품 리스트**. (`components/nav.ts` children, `Sidebar` 확장 렌더)
- **카테고리 관리** `/master/products/categories` — `category` 테이블. 대/중/소(level)·상위 분류(parentId)·카테고리명·운영상태. 상위 선택: **중분류→대분류**, **소분류→대분류+중분류(2단 cascade)**. [등록](모달) + 게시/중지 토글 + 카테고리명 클릭 수정.
  - API `/api/categories`: `GET`(목록)·`POST`·`GET/{id}`·`PUT/{id}`·`POST /{id}/toggle`.
- **상품 등록/수정** `/master/products/new`, `/master/products/[id]/edit` — `ProductForm`. 필드: 상품명·수당유형(RATE/FIXED)·판매가·총수당·**카테고리(대→중→소 3단 cascade)**·파트너사·**이미지(파일 업로드/드래그앤드롭, 최대 5)**·역할별 수당7·상품설명(textarea)·설치/반품 규정·판매여부.
  - **저장 검증**: RATE → 역할별 수당 합계 =100%, FIXED → 합계 =총수당. 불일치 시 메시지·저장 불가(실시간 합계 표시).
  - **이미지 업로드**: `POST /api/uploads`(multipart, MASTER_ADMIN)가 `be/uploads/`에 저장 후 URL 반환 → 상품 image1~5에 URL 저장. 정적 서빙 `GET /uploads/**`(공개, `WebConfig`). BE: `com.chinbiz.api.upload`, multipart 10MB.
- **상품 리스트** `/master/products` — 좌 60%(리스트) / 우 40%(총수당 분배 시뮬레이터). 상단 필터(카테고리/파트너사/판매여부/상품명 검색), 하단 페이징, 상품명 클릭→시뮬레이터 갱신, 수정 버튼.
  - API `/api/products`: `GET`(필터 categoryId/partnerId/onSale/keyword + 페이징)·`POST`·`GET/{id}`·`PUT/{id}`.
- BE: `com.chinbiz.api.category`, `com.chinbiz.api.product`(JpaSpecificationExecutor 필터). 모두 `hasRole("MASTER_ADMIN")`.
- 검증: 카테고리 등록/토글, 상품 등록(UI)→리스트 반영, 필터·페이징·시뮬레이터 E2E 통과.

## ★ 조직망 관리 (하위메뉴 · docs/04.txt B · 일부 실 BE 연동)
LNB 조직망 관리 하위: **본부ᆞ센터 리스트 / 회원 리스트 / 매니저신청 / 조직 관리 / 영업 관리** (본부·센터 등록은 LNB에서 빠지고 리스트 상단 버튼으로 진입, docs/30).
- **center_code 테이블(원본 chin4 재사용)**: `idx`·`head_code`·`head_name`(본부명)·`center_code`(null=본부/not null=센터)·`center_name`(센터명)·**`fix_idx`(할당된 본부장/센터장 user.id)**. 본부/센터 계정은 **user 테이블**에 저장, `user.sales_center_id = center_code.idx`. 데이터 재적재: `db/center_code_reload.sql`(docs/center.xlsx 273행).
- **본부ᆞ센터 리스트** `/master/organization/list` — 정책 **중복등록불가 고정**(2026-10-26 상단 토글 제거, `OrgController.dupAllowed()`=false, app_setting `org_dup_allow` 무시. 본부ᆞ센터등록 selectbox도 본부장/센터장 기할당 코드 미노출), 좌 본부리스트·우 선택 본부의 센터리스트, 행별 [등록](후보 팝업 → fix_idx·sales_center_id 설정)/[삭제](둘 다 해제). API `GET org-list/divisions`·`org-list/centers?divisionIdx=`·`org-list/{idx}/candidates`, `POST|DELETE org-list/{idx}/assign`.
- **본부·센터 등록** `/master/organization/register` — 역할(본부/센터)·아이디+중복확인(user+partner)·비번·이름·전화·이메일·계좌(은행/번호/예금주). 저장 후 `center_code.fix_idx = user.id`(불가 정책 위반 시 409).
  - 본부: `GET /api/org/center-codes/divisions?available=true`(불가 시 본부장 미할당만) 선택 → role=DIVISION_ADMIN.
  - 센터: 본부 목록은 항상 전체(`center-codes/divisions`) → `GET /api/org/center-codes/centers?divisionIdx=&available=true`(불가 시 센터장 미할당만) 선택 → role=CENTER_ADMIN.
- **파트너 등록/수정**: [영업본부] 선택 → `partner.sale_id` = 본부 계정 user_id (입점비 결제 시 본부 수당 수취자). 옆에 [입점비 납부일자](달력) → `partner.entry_fee_paid_date`(지정 시 `entry_fee_paid`=true, 비우면 미납 처리) (2026-10-27).
- **서비스종료일자**(달력): 센터 등록·수정, 매니저 회원 수정 시 이메일 옆 노출 → `user.membership_expiry` (`OrgMemberRequest.membershipExpiry`, BE는 CENTER_ADMIN·MANAGER만 반영, 비우면 null) (2026-10-27).
- **관리비설정**: 회비/입점비 결제 시 수당지급 %(`fee_reward_*_pct`, 소수 둘째자리·0~100) → 결제 확정 시 공급가액(회비−부가세)×% (원 미만 절사)를 allowance MEMBERSHIP/CP로 지급 + 알람 `MEMBERSHIP_ALLOWANCE`(수취자 + 담당영역 C 수당담당자).
- **회원 리스트** `/master/organization/members` — 전체 user 페이징, 역할/소속(center_name) 표시, 회원명 클릭→수정(비번 변경 가능).
- **조직 관리 트리** `/master/organization` — 본부 클릭→산하 센터, 센터 클릭→소속 버즈/매니저 lazy 전개. API `tree/divisions`·`tree/centers?divisionId=`·`tree/members?centerIdx=` (head_code로 본부↔센터 연결, sales_center_id로 센터↔버즈/매니저 연결).
- API `/api/org/**`(`hasRole("MASTER_ADMIN")`): `check-id`·`center-codes/divisions`·`center-codes/centers`·`divisions`·`members`(GET 페이징/POST)·`members/{id}`(GET/PUT). BE: `com.chinbiz.api.org`.
- 검증: 본부·센터 cascade(서울남부→강남구 등), UI 등록→리스트 반영, 중복확인, 회원 목록 소속 매핑 E2E 통과.
- User 엔티티에 `bank_name`/`account_number`/`account_holder` 컬럼 추가됨.

## 실행/검증
- admin: `cd admin && npm run dev`(3100). BE 9001 필요.
- 데모 로그인: `admin` / `sample1234!`.

## 남은 일
- **docs/04.txt C (내정보 수정)**: 상단 우측 업체명 클릭 → 전화/이메일/담당자/계좌/비번 변경.
- 대시보드/정산/민원/설정 실 BE 연동, OTP, RBAC 메뉴 분기, admin_audit_log. (상품 이미지 업로드·상품설명 WYSIWYG 완료)
- 대시보드/조직망/정산/민원/설정 실 BE 연동, 상품 이미지 파일 업로드(스토리지 고도화). (상품설명 WYSIWYG 에디터 완료)
- OTP 실제 2차 인증, RBAC 4담당자 실제 메뉴 권한 분기, admin_audit_log.

## docs/32 (2026-10-29)
- **광고관리**(LNB 대시보드 아래, area SUPER): `/master/ads`(광고리스트·우측상단 [광고등록]) · `/master/ads/new` · `/master/ads/[id]`. `components/master/AdForm` — 게시여부·광고영역ID(unique)·광고위치(MAIN)·광고유형(SLIDE/BANNER/LAYER_POPUP)·등록이미지 수 +/−(최대 10, 칸 증감). BE `ad/*` — `ad_chinbiz` + `ad_chinbiz_image`, `POST /api/ads/upload?adType=` 리사이징(PC 1200/모바일 750, 팝업 600). HOME 노출 `GET /api/public/ads`.
- **교육관리 > 교육자료 등록** `/master/education/materials`: 상품 선택 + 파일 업로드(최대 100MB), 목록·다운로드수·삭제. BE `edu/EduMaterialController` (`/api/education/materials`, MASTER_ADMIN), 파일은 `app.edu-dir`(비공개).
- **시스템설정 > 환경설정**: [검색엔진 최적화(메타태그)] 카드(`SeoSettings`, app_setting `seo_*`) → HOME `<head>`·robots·sitemap.
- **상품등록/수정**: [상품정보 · 검색노출(SEO)] — brand/modelName/manufacturer/origin/specSize/seoTitle/seoDescription/seoKeywords → HOME 상품상세 [상품 정보]·메타·JSON-LD.
- **상품리스트 카테고리 필터**: 하위(중/소) 포함 검색으로 수정, 셀렉트 트리 들여쓰기.
- **공지 알람**: 등록(게시) 시 인앱 알람+푸시(`NOTICE`) — 기존엔 웹푸시만이라 알람 미발생. 버즈대상 → 매니저 동시 발송.

## docs/33 (2026-10-30) 단순배송상품 주문
- **조직망 및 영업관리 > 영업 관리**: 단순배송상품(`product.simple_delivery`) 영업 건은 리스트에서 제외(`AdminSalesController.list`).
- **파트너사 관리 > 주문 관리** `/master/partners/orders` (상담신청 아래, RBAC 담당자 A — 2026-10-30 조직망→파트너사 관리로 이동): `components/OrderManager`(tone=dark, 파트너사 컬럼) — 주문번호·주문일자·구매자명·상품명·판매가격·수량·결제금액·주문상태, 주문번호 클릭→상세(주문자·수령인 배송지별 수량)+상태변경(접수/입금/배송완료/취소). BE `order/OrderAdminController` `GET /api/org/orders`, `GET/PUT /api/org/orders/{id}[/status]`.
- 테이블 `partner_order`(엔티티 `ShopOrder`) + `order_delivery`. 생성은 HOME `PublicOrderController`(아래 CLAUDE.md 참고).

## docs/35 (2026-11-09) 알림톡설정 (카카오 알림톡 · 알리고)
- 메뉴: [시스템 설정] > [알림톡설정] `/master/settings/alimtalk` (`components/master/AlimtalkSettings.tsx`)
- 구성: 알리고 연동 계정(API Key 마스킹) · 발송 문구(이벤트 `SALE1_CUSTOMER` = 1차영업신청 접수 → 가망고객 대표자 핸드폰, #{변수} 치환·버튼·대체문자·미리보기·알리고 템플릿 불러오기) · 테스트 발송 · 발송 이력
- BE: `com.chinbiz.api.alimtalk` (`AligoClient`, `AlimtalkService`, `AlimtalkController` `/api/org/alimtalk/*`), 테이블 `alimtalk_template`/`alimtalk_log`(Insert-Only), 계정은 `app_setting` `aligo_*`
- 발송 지점: `BuzzSalesController.create` → `SaleConsentService.sendProductLink` (비동기)
- 남은 일: 운영 알리고 계정·발송 서버 IP 등록·카카오 템플릿 검수 승인 후 [발송 사용] ON. 다른 이벤트 추가 시 `AlimtalkTemplate` 행 + 발송 지점만 추가.

## docs/42 (2026-12-24) 알림톡·문자설정 — ALIGO 규정 반영 통합 운영 (docs/35 대체)
- 근거: `docs/end_job/42_ALIGO 알림톡(카카오톡) 규정.docx`, `42_친비즈 알림톡·문자 발송 통합 운영 기획안.docx`(+ `_v2(친구톡).docx` 9-1절 친구톡 운영안).
- 메뉴명 **[알림톡·문자설정]** (`/master/settings/alimtalk`, `components/master/AlimtalkSettings.tsx`): ①발송현황(30일) ②알리고 계정(+080 수신거부·지급예정일 안내) ③템플릿 관리(A~F 그룹 탭·24개, 발송수단·자동연동 배지, 미리보기, 템플릿별 테스트 발송) ④발송 이력(수단·템플릿·결과 필터) ⑤광고 수신거부 관리.
- 카탈로그 `alimtalk/MessageCatalog`(코드·그룹·대상·**발송수단 고정**·연동여부·변수·기본문구). 기동 시 시더가 24행 생성(발송중지), 구 `SALE1_CUSTOMER`/`REFERRAL_LINK`는 발송중지·group X(숨김).
- 발송수단: ALIMTALK(정보성, failover 문자) / SMS(90byte 초과 LMS) / AD_SMS(광고: "(광고)"·080 자동 보정, `message_optout` 제외, 21~08시 SKIP) / PUSH(C05·D01, 사내 알람 — 알리고 미발송).
- 자동발송 연결(`AlimtalkService.on*`, 비동기): A03·B02 가입(`AuthController.signup`, `BuzzMemberController.create`) · B04 내정보수정(`UserSelfController`, 연락처 변경 시 변경 전 번호) · C01 1차영업 등록(버즈) · **C02 상품안내 LMS**(가망고객, 미동의 자동 재발송 포함) · C03 3자제공 동의(`PublicSaleConsentController`, 최초 1회) · C04 매니저 배정(우선할당·자동배정) · D04(고객)+E01(버즈) 계약체결 진입 · E02 구매확정(`PartnerSalesController`, 버즈 MP 합계) · E03/E04/E05 정산 마감/정산/지급(`MasterSettlementController`, 회원별, 본사 제외).
- 버즈 추천(`BuzzReferralController`, `ReferralAlimtalk.tsx`): **B01 광고문자(LMS)** 로 전환(일 한도 유지, 이력 event_code B01).
- 미연동(기능 도입 시 연결): A01 인증번호, A02/A04 승인제 가입, B03 조직배정, D02 상담일정, D03 상담완료, F01/F02 대량발송(친구톡 포함 3단계).
- DB: `alimtalk_template.channel/group_code`, `alimtalk_log.channel`, 신규 `message_optout`. 설정 `app_setting` `aligo_optout_080`, `msg_pay_schedule`.
- 운영 전 할 일: 알리고 계정·발신번호·발송서버 IP, 080 수신거부 서비스 신청, 알림톡 템플릿(A~E) 카카오 검수 후 코드 입력·[발송 사용] ON.

## docs/39 (2026-12-03) 미등록 영업관리 · 토스 결제키 · 월관리상품 가입URL
- **[시스템설정]-[환경설정] 미등록 영업관리** (`components/master/UnregisteredSaleSettings.tsx`, 추천마일리지 아래): 1차영업 등록 후 개인정보(3자제공) 미동의 ( N )일 → 상품안내 문자(C02) 재발송(1회), ( M )일 → 신청 자동취소. 기본 7/10, 0=미사용, 재발송일<취소일. [지금 실행] 버튼.
  - BE `agree/UnregisteredSaleService`(@Scheduled 매시 10분, `@EnableScheduling` 내장) + `UnregisteredSaleController` `GET/PUT /api/org/unreg-sales`, `POST /run`. 설정 `app_setting` `unreg_resend_days`/`unreg_cancel_days`/`unreg_since`.
  - 대상: status 접수 · agree_check≠Y · 매니저 미배정 · order_no 有 · 단순배송/월관리상품 제외 · created_at ≥ `unreg_since`(최초 기동 시각 — 배포 전 기존 건 일괄취소 방지).
  - 재발송: `SaleConsentService.sendProductLink` + `sale.consent_resent_at` + 메모. 자동취소: `AllowanceService.cancelOrder`(CANCEL −전표 Insert) + 상태 취소/반품 + 메모 + ORDER_CANCEL 알람.
- **[시스템설정]-[관리비설정] 토스페이먼츠 결제키** (`components/master/TossKeySettings.tsx`): 클라이언트키/시크릿키(마스킹, 비우면 유지) 등록·삭제. BE `payment/TossConfigController` `GET/PUT/DELETE /api/org/toss-config`, 저장 `app_setting` `toss_client_key`/`toss_secret_key`(일반 app-settings API 비노출). `TossPaymentClient`는 DB 키 우선 → 없으면 `TOSS_*` 환경변수 → 시크릿 없으면 mock. 매니저/센터 회비·파트너 입점비 결제(`PaymentController`)에 적용.
- **상품등록 월관리상품 → 회원가입 페이지 URL** (`product.join_url`, http/https만 저장). HOME 카카오 링크 상품상세: 월관리 → [등록하기](가입URL 이동) / 단순배송 → [구매하기] / 그 외 → 개인정보 동의 패널 (`ProductDetailView` `MonthlyJoinPanel`).
