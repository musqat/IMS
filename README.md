# IMS — Inventory Management System

[![CI](https://github.com/musqat/IMS/actions/workflows/ci.yml/badge.svg)](https://github.com/musqat/IMS/actions/workflows/ci.yml)

> 제조업 파트너사 협업을 위한 BOM 기반 재고관리 시스템

![IMS Demo](docs/demo.gif)

## Overview

파트너사 간 재고 협업은 ERP 도입 후에도 엑셀로 처리되는 경우가 많습니다. 협력사마다 재고 기준이 달라 생산 계획이 어긋나고, 부품 부족은 결산 후에야 드러납니다.

IMS는 회사 단위 계정과 초대 기반 Partnership으로 협력사를 연결합니다. 창고 공유 권한(VIEW/FULL), BOM 기반 최대 생산량 자동 계산, 자정 배치 결산까지 하나의 시스템에서 처리합니다.


## Live Demo

**https://ims-green-nu.vercel.app**

<details>
<summary><b>데모 계정 5개</b> — 초대 방향과 PENDING 상태까지 확인할 수 있습니다</summary>

<br>

| 계정 | 회사 | 역할 |
|------|------|------|
| `a@ims.dev` | 아이테크조립(주) | **메인 데모 계정** — E가 초대했고, B·C를 초대했다 |
| `b@ims.dev` | 비전전자(주) | A가 초대 (전자부품) |
| `c@ims.dev` | 씨메카닉스(주) | A가 초대 (기계부품) |
| `d@ims.dev` | 디로지스(주) | 초대 대기(PENDING) 상태 확인용 |
| `e@ims.dev` | 이스마트코리아(주) | A를 초대 |

비밀번호는 공통 `Test1234!` 입니다. 최근 90일치 데모 데이터(생산 75건, 결산 70건)가 적재되어 있어 분석·결산 화면을 바로 확인할 수 있습니다. 매일 00:10에 데모 계정의 하루치 거래(부품 입고 · 완성품 출고 · 생산 등록)가 실제 서비스 경로로 쌓이고, 다음 자정 결산이 그 생산을 처리합니다. 일주일 넘게 거래가 없으면 서버가 기동할 때 데모 데이터를 오늘 기준으로 다시 넣고, 방문자가 바꾼 데모 계정 비밀번호는 기동할 때마다 되돌립니다.

</details>

<details>
<summary><b>첫 접속이 느리거나 화면이 설명과 다를 수 있습니다</b></summary>

<br>

**콜드 스타트**

Render 무료 인스턴스는 15분간 요청이 없으면 슬립됩니다. 깨어나 JVM이 기동하기까지 65~192초가 걸립니다(측정값, 편차가 큽니다).

서버를 상시 깨워 두지 않습니다. 외부 스케줄러는 하루 한 번(KST 09:00) DB · Redis 상태 확인만 보냅니다. 그 밖의 시간에는 첫 방문자가 기동을 기다리고, 그동안 화면 전체에 깨우는 중 안내가 뜨며 준비되면 바로 다음 화면으로 넘어갑니다. 자정 결산과 데모 거래는 서버가 뜰 때 놓친 몫을 따라잡습니다.

**공개 데모 데이터**

방문자 누구나 재고를 수정하거나 생산 기록을 취소할 수 있습니다. 화면이 설명과 다르다면 앞선 방문자의 조작입니다.

둘 다 로컬 실행에는 없습니다. `docker compose up -d` 한 번으로 같은 데모 데이터가 적재됩니다.

</details>

## 배포 구성

```
브라우저 ──▶ Vercel        정적 페이지 (전 페이지 클라이언트 렌더링)
브라우저 ──▶ Render        Spring Boot API (Singapore)
                ├──▶ Supabase   PostgreSQL 17
                └──▶ Upstash    Redis
```

## Tech Stack

| 영역 | 기술 |
|------|------|
| Backend | Java 21, Spring Boot 3.x, Spring Security, Spring Data JPA, Spring Batch |
| Database | PostgreSQL — 로컬 Docker 16 · Supabase 17 (배포) · Redis (Refresh Token · 로그인 시도 카운터) |
| Frontend | Next.js 14 (App Router), TypeScript, Tailwind CSS, shadcn/ui |
| Auth | JWT — Access Token (15분) + Refresh Token (2주, Redis에 기기별 저장 · 재사용 감지) · 로그인 실패 5회 시 10분 잠금 |
| Test | JUnit 5, Mockito, @WebMvcTest, @DataJpaTest · Vitest · Playwright |
| Infra | Docker, Docker Compose |

## 시스템 구조

```
┌──────────────────────────────────────────────────────┐
│  Next.js 14 (App Router)                             │
│  대시보드 · 재고 · 생산 · 파트너 · 분석              │
└─────────────────────┬────────────────────────────────┘
                      │ REST API (JWT Bearer)
┌─────────────────────▼────────────────────────────────┐
│  Spring Boot 3 — 기능별 패키지                        │
│  user · partnership · warehouse · item               │
│  inventory · production · global                     │
│                  ┌───────────────┐                   │
│  Spring Batch ──▶│ 자정 결산 배치 │ (cron 00:05)      │
│                  └───────────────┘                   │
└──────┬──────────────────────────────┬────────────────┘
       │ JPA                          │ RedisTemplate
┌──────▼──────┐               ┌───────▼───────┐
│ PostgreSQL  │               │     Redis     │
│  (주 DB)    │               │ (Refresh 토큰) │
└─────────────┘               └───────────────┘
```

## 핵심 도메인

<details>
<summary><b>회사 간 협력 구조 (Partnership)</b> — 초대로 관계를 맺고, 창고를 VIEW/FULL로 공유한다</summary>

<br>

각 회사가 독립 계정으로 가입 후, 초대로 파트너 관계를 맺습니다.

```
이스마트코리아(E) ──[ACCEPTED]──▶ 아이테크조립(A) ──[ACCEPTED]──▶ 비전전자(B)
                                        │
                                        ├──[ACCEPTED]──▶ 씨메카닉스(C)
                                        │
                                        └──[PENDING] ──▶ 디로지스(D)  ← 초대 대기 중
```

- 한 회사가 여러 파트너를 동시에 가질 수 있습니다 (다중 Partnership)
- 파트너 목록은 회사마다 따로 갖습니다. 계정이 없는 상대는 이름만 등록하고(등록만),
  초대가 수락되면 같은 줄이 연결됨으로 바뀝니다
- 입고 · 출고에는 상대 파트너를 적습니다. 창고 소유자의 목록에서 고르고, 목록에 없는 이름은 그 자리에서 등록됩니다.
  분석 화면과 엑셀에서 파트너별 입출고를 봅니다
- 창고 공유(WarehouseShare)는 ACCEPTED 관계인 파트너에게만 부여 가능
- 공유 권한: `VIEW` (조회만) / `FULL` (입출고 포함)
- 소유자는 창고의 현재 공유 목록에서 바로 회수합니다.
  공유 대상에는 초대 방향과 무관하게 수락된 파트너가 모두 나옵니다
- 권한 부여 · 변경 · 회수는 이력으로 남고 창고 소유자가 조회합니다.
  파트너 관계를 해제해 사라진 공유도 구분해 기록합니다
- 화살표는 초대 방향입니다. 관계가 맺어진 뒤로는 두 회사가 대등합니다 —
  창고 공유 판정이 양방향이고 권한은 소유자·FULL·VIEW로만 갈립니다

</details>

<details>
<summary><b>BOM 기반 생산 계획</b> — ITEM 셀프 조인 다단계 트리에서 최대 생산 가능 수량을 산출한다</summary>

<br>

`ITEM` 테이블 하나로 완성품 · 반제품 · 부품을 통합 관리합니다.  
BOM은 ITEM 간 셀프 조인으로 다단계 구조를 구성합니다.

```
스마트스피커 (PRODUCT)
├── 메인보드 (SEMI) × 1
│    ├── PCB기판 (PART) × 1
│    ├── WiFi/BT모듈 (PART) × 1
│    └── 전원IC (PART) × 4
├── 스피커유닛 (PART) × 1
├── 마이크모듈 (PART) × 2
├── 케이스(소) (PART) × 1
└── DC어댑터 (PART) × 1
```

- BOM 트리 전체 탐색 → 부품별 필요 수량 계산 → 창고 재고와 비교 → **최대 생산 가능 수량 자동 산출**
- 순환 참조 방지 (DFS 검사)
- 인접 리스트를 한 번에 로드한 뒤 인메모리 DFS로 탐색 (탐색 중 추가 쿼리 없음)
- 서브트리 탐색 결과를 재활용하여 중복 순회 방지

</details>

<details>
<summary><b>생산 기록 &amp; 자정 결산 배치</b> — Spring Batch가 전날 PENDING을 일괄 결산한다</summary>

<br>

```
생산 기록 등록 (PENDING)
    │
    ├─ 결산 전 → CANCELLED 처리 가능
    ├─ 강제 결산 → 즉시 Settlement 생성
    │
    └─ 자정 배치 (Spring Batch, 00:05)
         │  전날 PENDING 레코드 일괄 처리
         ├─ BOM 기반 부품 재고 차감
         ├─ InventoryHistory (PRODUCTION_DEDUCTION) 기록
         ├─ Settlement 생성 — SUCCESS / ANOMALY
         └─ ProductionRecord.status → SETTLED
```

레코드별 독립 트랜잭션 (`REQUIRES_NEW`). 한 건 실패가 다른 결산을 롤백하지 않음.  
BOM 부품 재고는 단일 IN 쿼리로 일괄 조회하여 N+1 방지.  
부품 재고는 재고 ID 순으로 잠가, 겹치는 부품을 쓰는 두 결산이 교착에 빠지지 않습니다.

`Settlement`를 별도 엔티티로 분리한 이유: **결산 로직을 생산 기록 없이 독립 단위 테스트로 검증**하기 위해.  
부품 재고 부족 시 `anomalyDetail`에 품목별 필요량 · 현재 재고를 JSON으로 기록합니다.

</details>

<details>
<summary><b>입출고 요청 키</b> — 같은 요청이 두 번 와도 재고는 한 번만 움직인다</summary>

<br>

버튼을 두 번 누르거나 응답이 늦어 다시 보내면 같은 입출고가 두 번 도착합니다.
비관적 락은 동시 요청을 차례로 처리할 뿐이라 두 번 다 반영됩니다.

- 입고 · 출고 · 실사 보정 · 재고 등록 · 생산 기록 등록이 `Idempotency-Key` 헤더를 받습니다
- 키는 Redis가 아니라 Postgres 테이블에 두고 **재고 변경과 같은 트랜잭션**으로 저장합니다.
  처리가 롤백되면 키도 함께 사라져 같은 키로 다시 보낼 수 있습니다
- 같은 키가 동시에 오면 유니크 제약이 하나만 통과시키고, 늦은 쪽은 먼저 끝난 응답을 그대로 받습니다
- 같은 키에 다른 경로나 다른 내용이 오면 처음 응답을 돌려주지 않고 409로 거부합니다
- 화면은 같은 내용을 다시 보낼 때만 같은 키를 쓰고, 내용이 바뀌거나 성공하면 새 키를 씁니다
- 키는 24시간 보관하고 자정 배치가 지웁니다

</details>

## 테스트 전략

TDD로 개발. 총 **692개 테스트** — 백엔드 549 · 프론트 단위 121 · E2E 22.
백엔드는 JaCoCo 기준 **라인 96.7% / 브랜치 92.1%**

<details>
<summary><b>레이어별 테스트 구성과 커버리지 기준</b></summary>

<br>

| 레이어 | 도구 | 검증 대상 |
|--------|------|----------|
| Service 단위 | Mockito | 결산 SUCCESS/ANOMALY, 권한 검증, BOM 탐색, 재고 차감 |
| Controller 슬라이스 | @WebMvcTest | 엔드포인트 응답 코드, 인증 필터, JSON 직렬화 |
| Repository 슬라이스 | @DataJpaTest | BOM 다단계 조회, 재고 집계 쿼리 |
| 배치 통합 | @SpringBootTest | PENDING → SETTLED 전체 플로우, ANOMALY 처리 |
| Security | Spring Security Test | JWT 필터 분기, 미인증 401, 권한 없음 403 |
| 동시성 | 실제 PostgreSQL · Redis | 비관적 락, 동시 출고 시 lost update, 같은 요청 키의 동시 도착, 결산의 락 순서, 같은 리프레시 토큰의 동시 재발급 |
| 멱등성 | MockMvc + H2 | 같은 요청 키로 다시 보내면 재고가 한 번만 움직이는지 |
| 실행 계획 | 실제 PostgreSQL | 조회 패턴 인덱스가 대량 데이터에서 Seq Scan을 피하는지 |
| 프론트 단위 | Vitest | 날짜 변환, 조회 실패 판정, 캐시 키, 비밀번호 정책, 렌더 예외 경계, 요청 키 |
| 화면 흐름 | Playwright | 로그인·권한·공유 창고·초대 수락·공유 회수를 브라우저로 |
| 쿼리 수 | Hibernate Statistics | 데이터가 늘어도 쿼리 수가 늘지 않는지 |

```bash
./gradlew test jacocoTestReport   # 백엔드 + 커버리지 리포트
npm test                          # 프론트 단위
npm run e2e                       # 화면 흐름 (백엔드 실행 필요)
```

프론트 테스트는 화면 개수가 아니라 **실제로 틀렸던 곳**을 기준으로 골랐습니다.
`toISOString()`이 UTC라 날짜가 밀리던 것, 조회 실패가 "데이터 없음"으로 보이던 것,
캐시 키에 `size`가 빠져 목록이 서로 덮어쓰던 것 — 전부 [문제 해결](docs/problem-solving.md)에
기록된 결함입니다.

커버리지 수치는 DTO · 엔티티 · 설정 클래스를 제외한 값입니다. 롬복이 생성하는 게터·빌더가
포함되면 수치는 올라가지만 실제 로직의 검증 정도를 나타내지 못하기 때문입니다.
`jacocoTestCoverageVerification`에 라인 90% / 브랜치 80% 하한선을 두어 회귀를 막습니다.

세 가지 모두 CI에서 돌아갑니다. 커버리지 게이트와 린트도 같이 걸려 있어,
수치가 내려가거나 경고가 하나라도 생기면 PR이 막힙니다.

백엔드 의존성은 Trivy로 스캔합니다. CRITICAL이 하나라도 나오면 PR이 막힙니다.
HIGH는 목록으로만 남깁니다. 아직 패치가 없는 것들이라 막으면 항상 빨간 상태가 됩니다.

</details>

## 만들며 겪은 것

이 프로젝트에서 가장 값이 컸던 부분

- [시행착오](docs/trial-and-error.md) — 될 거라 보고 정한 것들을 확인해보니 반대인 게 여럿이었다. 예상과 확인 결과를 나란히 적었다
- [문제 해결](docs/problem-solving.md) — 겪은 장애와 버그를 문제 → 원인 → 해결
- [성능 튜닝](docs/performance.md) — 조회 경로의 쿼리 수. 수치마다 잰 조건을 붙였다

## Getting Started

<details>
<summary><b>설치와 실행 방법</b></summary>

<br>

### Prerequisites

- Docker & Docker Compose
- Java 21 (로컬 실행 시)
- Node.js 20+ (로컬 실행 시)

### Docker Compose로 전체 실행 (권장)

```bash
# 최초 실행 (이미지 빌드 + DB/Redis 포함)
docker-compose up --build -d

# 재시작 (코드 변경 없을 때)
docker-compose up -d
```

앱 기동 시 `DataInitializer`가 자동으로 데모 데이터를 삽입합니다.

| 서비스 | 주소 |
|--------|------|
| Frontend | http://localhost:3000 |
| Backend API | http://localhost:8080/api/v1 |
| PostgreSQL | localhost:5432 |
| Redis | localhost:6379 |

### 로컬 개발 실행

```bash
# PostgreSQL + Redis만 Docker로 실행
docker-compose up -d postgres redis

# 백엔드
cd backend
./gradlew bootRun

# 프론트엔드
cd frontend
npm install
npm run dev
```

</details>

## 프로젝트 구조

<details>
<summary><b>디렉터리 트리</b></summary>

<br>

```
IMS/
├── backend/
│   ├── src/main/java/com/ims/
│   │   ├── user/            # 회사 계정 관리, JWT 인증
│   │   ├── partnership/     # 파트너 초대 · 수락 · 관리
│   │   ├── counterparty/    # 회사별 파트너 목록 (등록만 · 연결됨)
│   │   ├── warehouse/       # 창고 CRUD, 공유 권한(WarehouseShare)
│   │   ├── item/            # 품목 마스터 (PRODUCT · PART · SEMI)
│   │   ├── inventory/       # 창고별 실시간 재고, 입출고 이력
│   │   ├── production/      # 생산 기록, Settlement, ProductionOrder
│   │   └── global/
│   │       ├── security/    # JwtProvider, JwtAuthFilter, SecurityConfig
│   │       ├── scheduler/   # SettlementBatchConfig, SettlementJobScheduler
│   │       ├── config/      # RedisConfig, BatchConfig, DataInitializer
│   │       └── exception/   # ImsException, ErrorCode, GlobalExceptionHandler
│   └── src/test/            # 단위 · 통합 · 슬라이스 테스트 (549개)
│
├── frontend/
│   └── app/
│       ├── (auth)/login/    # 로그인 페이지
│       └── (main)/
│           ├── dashboard/   # KPI, 생산 추이
│           ├── inventory/   # 재고 목록, 입출고
│           ├── production/  # 생산 기록, 결산
│           ├── partners/    # Partnership 관리
│           └── analytics/   # 분석, 안전재고 추천
│
├── docs/
│   └── API.md               # REST API 전체 명세
└── docker-compose.yml
```

</details>

## License

[MIT](LICENSE)
