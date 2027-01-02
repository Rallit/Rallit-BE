# Rallit MVP ERD

MVP 기능을 기준으로 설계한 데이터베이스 구조입니다.
참가비는 계좌 입금으로 받고 운영자가 확인하며, 스키마는 Flyway로 관리합니다.

## 1. ERD

```mermaid
erDiagram
    USERS ||--o{ SOCIAL_ACCOUNT : "logs in with"
    USERS ||--o{ USER_PREFERRED_MATCH_TYPE : prefers
    USERS ||--o{ USER_PREFERRED_TIME_SLOT : prefers
    USERS ||--o{ USER_ACTIVITY_AREAS : "active in"
    USERS ||--o{ USER_FAVORITE_AREAS : favorites
    USERS ||--o{ USER_SAVED_TIME : saves
    USERS ||--o| USER_RECENT_CONDITIONS : "last searched with"
    USER_RECENT_CONDITIONS ||--o{ USER_RECENT_MATCH_TYPE : includes
    USERS ||--o| USER_REFUND_ACCOUNT : "refunded to"
    USERS ||--o{ FAVORITE_PLAYER : registers
    USERS ||--o{ FAVORITE_PLAYER : "registered as"
    CITIES ||--o{ AREAS : contains
    AREAS ||--o{ USER_ACTIVITY_AREAS : includes
    AREAS ||--o{ USER_FAVORITE_AREAS : includes
    AREAS |o--o{ COURT : locates
    COURT ||--o{ COURT_SLOT : has
    USERS ||--o{ COURT_SLOT : registers
    COURT_SLOT ||--o| MATCH : "opened as"
    USERS ||--o{ MATCH : hosts
    MATCH ||--o{ MATCH_MATCH_TYPE : offers
    MATCH ||--o{ MATCH_PREFERRED_AGE_GROUP : targets
    MATCH ||--o{ MATCH_APPLICATION : receives
    USERS ||--o{ MATCH_APPLICATION : applies
    MATCH ||--o{ MATCH_PROPOSAL : "offered by"
    USERS ||--o{ MATCH_PROPOSAL : receives
    MATCH ||--o{ MATCH_GAME : records
    MATCH_GAME ||--|{ MATCH_GAME_PLAYER : includes
    USERS ||--o{ MATCH_GAME_PLAYER : plays
    MATCH ||--o{ MATCH_ATTENDANCE : marks
    USERS ||--o{ MATCH_ATTENDANCE : attends
    MATCH ||--o| MATCH_RESULT : "confirmed as"
    MATCH_RESULT ||--o{ MATCH_RESULT_PLAYER : includes
    USERS ||--o{ MATCH_RESULT_PLAYER : earns
    MATCH ||--o{ MATCH_RESULT_REPORT : receives
    USERS ||--o{ MATCH_RESULT_REPORT : reports
    USERS ||--o{ MATCH_REQUEST : saves
    MATCH_APPLICATION ||--o{ PAYMENT : attempts
    PAYMENT ||--o{ PAYMENT_REFUND : refunds
    MATCH ||--o| SETTLEMENT : settles
    USERS ||--o{ NOTIFICATION : receives
    USERS ||--o{ PUSH_SUBSCRIPTION : registers
    MATCH |o--o{ NOTIFICATION : about
    MATCH_APPLICATION |o--o{ NOTIFICATION : about
    MATCH_PROPOSAL |o--o{ NOTIFICATION : about
    USERS ||--o{ IMAGE_UPLOAD : uploads

    USERS {
        bigint id PK
        varchar role
        varchar status
        varchar nickname UK
        varchar email
        varchar email_key UK
        varchar profile_image_key
        varchar gender
        varchar age_group
        date tennis_started_on
        numeric ntrp
        boolean same_gender_only
        boolean proposal_enabled
        timestamptz withdrawn_at
    }
    SOCIAL_ACCOUNT {
        bigint id PK
        bigint user_id FK
        varchar provider
        varchar provider_user_id
        varchar display_name
    }
    USER_REFUND_ACCOUNT {
        bigint user_id PK,FK
        varchar bank
        varchar account_number
        varchar account_holder
    }
    USER_PREFERRED_MATCH_TYPE {
        bigint user_id PK,FK
        varchar match_type PK
    }
    USER_PREFERRED_TIME_SLOT {
        bigint user_id PK,FK
        varchar time_slot PK
    }
    USER_ACTIVITY_AREAS {
        bigint user_id PK,FK
        bigint area_id PK,FK
    }
    USER_FAVORITE_AREAS {
        bigint user_id PK,FK
        bigint area_id PK,FK
    }
    USER_SAVED_TIME {
        bigint id PK
        bigint user_id FK
        int start_minute
        int end_minute
    }
    USER_RECENT_CONDITIONS {
        bigint user_id PK,FK
        boolean same_gender_only
        numeric min_ntrp
        numeric max_ntrp
    }
    USER_RECENT_MATCH_TYPE {
        bigint user_id PK,FK
        varchar match_type PK
    }
    FAVORITE_PLAYER {
        bigint id PK
        bigint user_id FK
        bigint player_user_id FK
    }
    CITIES {
        bigint id PK
        varchar code UK
        varchar name
    }
    AREAS {
        bigint id PK
        bigint city_id FK
        varchar code UK
        varchar name
        numeric center_latitude
        numeric center_longitude
    }
    COURT {
        bigint id PK
        bigint area_id FK
        varchar kakao_place_id UK
        varchar name
        varchar address
        numeric latitude
        numeric longitude
        varchar thumbnail_image_key
    }
    COURT_SLOT {
        bigint id PK
        bigint court_id FK
        bigint registrant_user_id FK
        varchar court_number
        timestamptz starts_at
        timestamptz ends_at
    }
    MATCH {
        bigint id PK
        bigint court_slot_id FK,UK
        bigint host_user_id FK
        varchar status
        int male_recruit_count
        int female_recruit_count
        numeric min_ntrp
        numeric max_ntrp
        boolean same_gender_only
        boolean ranked
        int participation_fee
        timestamptz recruitment_deadline
        timestamptz recruitment_extended_at
        varchar confirmation_type
        timestamptz confirmed_at
        timestamptz completed_at
        timestamptz canceled_at
        varchar cancel_reason
        varchar cancel_reason_detail
    }
    MATCH_MATCH_TYPE {
        bigint match_id PK,FK
        varchar match_type PK
    }
    MATCH_PREFERRED_AGE_GROUP {
        bigint match_id PK,FK
        varchar age_group PK
    }
    MATCH_APPLICATION {
        bigint id PK
        bigint match_id FK
        bigint applicant_user_id FK
        varchar applicant_gender
        varchar status
        varchar cancel_reason
        varchar expire_reason
        timestamptz refund_policy_agreed_at
        timestamptz accept_due_at
        timestamptz proposed_at
        timestamptz accepted_at
        timestamptz payment_due_at
        varchar payer_name
        varchar payer_phone
        varchar depositor_name
        timestamptz payment_agreed_at
        timestamptz payment_reported_at
        timestamptz payment_confirmed_at
        bigint payment_confirmed_by_user_id FK
        timestamptz canceled_at
        timestamptz closed_at
    }
    MATCH_PROPOSAL {
        bigint id PK
        bigint match_id FK
        bigint recipient_user_id FK
        varchar message
        varchar status
        timestamptz reply_due_at
        timestamptz responded_at
    }
    MATCH_GAME {
        bigint id PK
        bigint match_id FK
        int winner_score
        int loser_score
        bigint modified_by_user_id FK
        bigint version
    }
    MATCH_GAME_PLAYER {
        bigint match_game_id PK,FK
        bigint user_id PK,FK
        varchar outcome
    }
    MATCH_ATTENDANCE {
        bigint id PK
        bigint match_id FK
        bigint user_id FK
        bigint marked_by_user_id FK
    }
    MATCH_RESULT {
        bigint id PK
        bigint match_id FK,UK
        timestamptz confirmed_at
        varchar void_reason
    }
    MATCH_RESULT_PLAYER {
        bigint match_result_id PK,FK
        bigint user_id PK,FK
        int wins
        int losses
        varchar outcome
        int points
    }
    MATCH_RESULT_REPORT {
        bigint id PK
        bigint match_id FK
        bigint reporter_user_id FK
        varchar reason
        varchar detail
    }
    MATCH_REQUEST {
        bigint id PK
        bigint owner_id FK
        jsonb conditions
        timestamptz expires_at
        timestamptz deleted_at
    }
    PAYMENT {
        bigint id PK
        bigint match_application_id FK
        varchar order_id UK
        varchar payment_key UK
        varchar status
        int amount
        int balance_amount
        varchar method
        timestamptz approved_at
        timestamptz processing_started_at
    }
    PAYMENT_REFUND {
        bigint id PK
        bigint payment_id FK
        varchar idempotency_key UK
        int amount
        varchar reason
        varchar status
        varchar transaction_key
        timestamptz canceled_at
        timestamptz last_requested_at
    }
    SETTLEMENT {
        bigint id PK
        bigint match_id FK,UK
        int amount
        varchar status
        timestamptz settled_at
    }
    NOTIFICATION {
        bigint id PK
        bigint recipient_user_id FK
        bigint match_id FK
        bigint match_application_id FK
        bigint match_proposal_id FK
        varchar type
        varchar title
        varchar body
        varchar dedupe_key UK
        timestamptz read_at
    }
    PUSH_SUBSCRIPTION {
        bigint id PK
        bigint user_id FK
        varchar endpoint UK
        varchar p256dh
        varchar auth
    }
    ADMIN_ACCESS_LOG {
        bigint id PK
        bigint admin_user_id
        varchar ip_address
        varchar action
        bigint target_user_id
        bigint match_application_id
        timestamptz accessed_at
    }
    IMAGE_UPLOAD {
        uuid id PK
        bigint owner_id FK
        bigint target_id
        varchar purpose
        varchar content_type
        bigint content_size
        timestamptz expires_at
        timestamptz completed_at
    }
```

## 2. 주요 설계 사항

- **회원:** 카카오·구글 로그인을 지원하기 위해 `User`와 `SocialAccount`를 분리했습니다. 회원은 소셜 로그인 직후 `ONBOARDING` 상태로 생성되고, 온보딩을 마치면 `ACTIVE`가 됩니다. 테니스 경력은 시작 연월(`tennis_started_on`, 매월 1일로 저장)로 관리합니다.
- **지역:** 법정동코드 기준 시·도(`cities`)와 자치구(`areas`)를 관리합니다. 사용자 활동 지역은 자치구 다중 선택(`user_activity_areas`)으로 저장하고, 코트는 소속 자치구(`area_id`)를 가집니다. 자치구 중심 좌표는 매치 검색·추천의 거리 계산에 사용합니다.
- **코트:** 카카오 장소 검색으로 등록한 코트는 카카오 장소 ID(`kakao_place_id`)로 재사용합니다.
- **코트 예약:** 매치 개설 시 코트 예약(`court_slot`)과 매치를 함께 저장하고 매치는 예약 인증 없이 즉시 `RECRUITING`으로 모집합니다. 다른 호스트는 같은 코트·코트 번호·시간대로도 개설할 수 있으며, 같은 호스트는 취소되지 않은 매치와 같은 코트·코트 번호에 시간이 겹치게 개설할 수 없습니다.
- **매치:** 호스트는 참가 인원에 포함되며, 별도의 참가 신청이나 결제는 하지 않습니다. 전체 정원은 `1 + 남성 모집 인원 + 여성 모집 인원`입니다. 매치 유형은 복수 선택(`match_match_type`)할 수 있습니다.
- **참가 신청:** 신청 → 호스트 수락 → 계좌 입금과 [입금했어요] → 운영자 입금 확인 → 참가 확정 순서로 진행합니다. 입금 정보와 확인 기록은 `match_application`에 저장합니다. 자리는 [입금했어요]를 누른 순서대로 잡으며, 누를 때 자리가 없으면 만료됩니다. 만료되면 사유(`expire_reason`)와 끝난 시각(`closed_at`)을 저장합니다. 성별 잔여석은 신청 시점의 성별 스냅샷(`applicant_gender`)으로 계산합니다.
- **경기 제안:** 호스트가 회원에게 매치를 제안(`match_proposal`)하고, 회원이 수락하면 호스트의 추가 승인 없이 입금 대기 상태의 참가 신청이 생깁니다. 같은 매치에 수락 대기 중인 신청이 있으면 그 신청을 입금 대기로 바꿉니다. 제안을 수락해 생긴 신청은 환불 정책 동의를 결제 화면에서 받으므로 `refund_policy_agreed_at`이 비어 있습니다. 한 회원에게 같은 매치로 응답 대기나 거절 상태인 제안은 하나만 둘 수 있고, 수락한 제안은 다시 제안해도 수락으로 남습니다.
- **경기 결과:** 경기가 끝난 뒤 72시간 동안 참가자가 함께 게임(`match_game`, `match_game_player`)을 적습니다. 그동안의 승패와 점수는 저장하지 않고 조회할 때 계산합니다. 72시간이 지나면 1분마다 도는 작업이 매치마다 `match_result`를, 회원마다 `match_result_player`를 저장합니다. 랭킹 매치가 아니면 게임에 이름이 있는 회원만 저장합니다. 게임 기록이 없거나 참가자의 3/4 이상이 신고하면(`match_result_report`) 무효 이유(`void_reason`)만 남기고 회원별 행은 두지 않습니다. 그래서 `match_result_player`의 행은 모두 유효한 결과입니다. `points`는 랭킹 매치에만 있습니다. 랭킹 매치에서 게임에 이름이 없는 사람은 노쇼이고, 다른 참가자가 참석으로 표시하면 `match_attendance`에 저장합니다.
- **환불 계좌:** 회원마다 하나를 `user_refund_account`에 저장합니다. 계좌번호(`account_number`)는 AES-256-GCM으로 암호화하며, 키는 환경 변수 `DATA_ENCRYPTION_KEY`로 받습니다. 삭제하면 행을 지웁니다.
- **관심 플레이어:** 회원이 등록한 다른 회원을 `favorite_player`에 저장합니다. 순위와 점수는 저장하지 않고 조회할 때 랭킹과 같은 방법으로 계산합니다. 등록된 회원이 탈퇴해도 행은 남고 조회에서 빠집니다.
- **매칭 요청:** 사용자가 저장한 검색 조건을 `conditions`(JSONB)에 보관합니다. 만료 시각(`expires_at`)이 지나거나 삭제(`deleted_at`)되면 비활성 요청으로 봅니다.
- **결제:** `payment`와 `payment_refund`는 PG 결제를 전제로 만든 테이블이며, 계좌 입금 방식으로 바뀐 뒤 현재 입금 처리에는 쓰지 않습니다.
- **알림:** 매치, 신청, 제안의 상태를 바꾸는 트랜잭션에서 알림(`notification`)을 함께 저장합니다. 경기 예정, 제안 답장 기한 지남, 인원 미달, 경기 결과 입력 알림은 1분마다 때가 된 매치를 찾아 저장합니다. 제목과 본문은 만들 때의 문구를 그대로 보관하고, 분류와 상대 프로필 사진은 매치, 신청(`match_application_id`), 제안(`match_proposal_id`) 참조로 계산합니다. 같은 일로 두 번 생기지 않도록 `dedupe_key`에 알림 종류와 신청 또는 제안 ID를 저장합니다. 경기 예정, 인원 미달, 경기 결과 입력은 매치 ID, 받는 회원 ID, 경기 시작 시각을 저장하고, 경기 예정은 전날과 3시간 전도 구분합니다.
- **웹 푸시:** 회원이 알림을 허용한 브라우저를 `push_subscription`에 저장하고, 알림이 커밋된 뒤 각 브라우저의 푸시 서버로 보냅니다. `endpoint`는 브라우저마다 하나이며, 다른 회원이 같은 브라우저를 등록하면 그 회원의 것으로 바뀝니다. 푸시 서버가 만료됐다고 답한 구독은 지웁니다. 보낸 기록은 남기지 않습니다.
- **이미지:** 프로필·코트 썸네일 이미지는 S3 Presigned URL로 업로드하고, DB에는 URL 대신 객체 키(`profile_image_key`, `thumbnail_image_key`)만 저장합니다. 업로드 발급 이력은 `image_upload`로 관리하며, `target_id`는 `purpose`에 따라 회원 ID(`PROFILE`, `RESERVATION_SCAN`) 또는 코트 ID(`COURT`)를 가리킵니다.
- **운영자 접속기록:** 운영자가 회원의 정보를 조회하거나 처리하면 같은 트랜잭션에서 `admin_access_log`에 신청마다 한 줄을 저장합니다. 저장하지 못하면 조회와 처리도 실패합니다. 회원 행이 없어져도 기록은 남아야 하므로 외래 키를 걸지 않고 ID만 저장합니다. 트리거가 수정과 삭제를 거절합니다. 회원의 정보를 보여 주거나 바꾸는 운영자 API를 더할 때도 같은 트랜잭션에서 저장하고, 한 일은 `AdminAccessAction`에 값을 더합니다.
- **삭제:** 결제·정산 기록 보존을 위해 회원과 매치는 물리 삭제하지 않습니다.

## 3. 주요 제약조건

- 소셜 계정은 `(provider, provider_user_id)` 조합으로 중복을 방지합니다.
- 닉네임과 이메일은 대소문자를 구분하지 않고 UNIQUE 제약을 적용합니다.
- `ACTIVE` 회원은 닉네임과 성별이 필수입니다.
- 회원 NTRP는 1.0~7.0, 매치 NTRP 범위는 1.0~4.0입니다. 매치의 4.0은 4.0 이상 구간을 의미합니다.
- 코트의 카카오 장소 ID에 UNIQUE 제약을 적용합니다.
- 매치 전체 정원은 호스트 포함 2~6명입니다.
- 동일 사용자의 중복 진행 신청을 제한하되, 취소·거절 이력은 보존합니다.
- 관심 플레이어는 회원과 등록한 회원의 조합마다 1건이며, 본인은 등록할 수 없습니다.
- 경기 결과는 매치당 1건, 참석 표시와 신고는 매치와 회원의 조합마다 1건입니다. 본인의 참석은 본인이 표시할 수 없습니다.
- 신청당 진행 중이거나 성공한 결제는 1건, 결제당 진행 중인 환불은 1건으로 제한합니다.
- 결제 주문번호, PG 결제 키, 환불 멱등키, 알림 중복 방지 키에 UNIQUE 제약을 적용합니다.
- 이미지 업로드는 JPEG·PNG 형식, 최대 5MB로 제한합니다.

## 4. 참고사항

- 현재 범위는 MVP로 제한합니다.
- 환불·정산의 세부 정책은 기능 구현 시 확정합니다.
- 실제 스키마는 `src/main/resources/db/migration`의 Flyway 마이그레이션을 기준으로 합니다.
