# Nearby backend

Nearby is an Android-first marketplace for buying and selling second-hand goods in GPS-verified areas. This repository contains the backend for the SE114 Introduction to Mobile Applications project by team Prompt AI. It uses Java 25, Spring Boot 4.1, Spring Modulith, and PostgreSQL with PostGIS.

Frontend clients for Android and the Admin Console live in [SE114-android](https://github.com/antss50/SE114-android).

## Cấu trúc thư mục

```text
SE114-Backend/
├── README.md                              # Cách chạy, kiến trúc và lệnh kiểm thử
├── src/
│   ├── main/
│   │   ├── java/vn/edu/uit/nearby/nearby_backend/
│   │   │   ├── identity/                  # Tài khoản, phiên đăng nhập và quyền quản trị
│   │   │   ├── areaverification/          # Xác minh GPS và quản lý khu vực
│   │   │   ├── listing/                   # Tin đăng, danh mục, hình ảnh và tìm kiếm
│   │   │   ├── transaction/               # Đề nghị mua, lịch hẹn và check-in
│   │   │   ├── chat/                      # Tin nhắn và thông báo
│   │   │   ├── payment/                   # Thanh toán, hoàn tiền và sổ cái
│   │   │   ├── reputation/                # Đánh giá và điểm uy tín
│   │   │   ├── moderation/                # Báo cáo, tranh chấp và xử lý vi phạm
│   │   │   └── shared/                    # Bảo mật, lưu trữ và tiện ích dùng chung
│   │   └── resources/
│   │       ├── application.yml            # Cấu hình Spring Boot
│   │       ├── db/migration/               # Các bản cập nhật cơ sở dữ liệu Flyway
│   │       └── payment/banks.json          # Danh mục ngân hàng
│   └── test/                              # Unit test và integration test theo module
│       ├── java/vn/edu/uit/nearby/nearby_backend/
│       └── resources/db/                  # Dữ liệu DB dùng khi test
├── docs/
│   ├── setup-local.md                     # Hướng dẫn chạy backend trên máy
│   ├── env-config.md                      # Các biến môi trường
│   ├── api/                               # Đặc tả REST, STOMP và OpenAPI
│   ├── postman/                           # Bộ request kiểm thử API
│   ├── demo/                              # Hướng dẫn chạy và thao tác demo
│   ├── plans/                             # Kế hoạch triển khai từng tính năng
│   └── qa/                                # Kịch bản kiểm thử thủ công
├── deploy/
│   ├── docker-compose.yml                 # Các dịch vụ khi triển khai
│   ├── nginx/                             # Reverse proxy cho API và WebSocket
│   ├── prometheus/                        # Thu thập số liệu giám sát
│   └── grafana/                           # Dashboard giám sát
├── demo/backup/                           # Bản sao dữ liệu để khôi phục demo
├── scripts/demo/                          # Nạp, kiểm tra và sao lưu dữ liệu demo
├── .env.example                           # Mẫu biến môi trường cho máy dev
├── compose.yaml                           # PostGIS, Redis, RabbitMQ và MinIO
├── compose.demo.yaml                      # Cấu hình bổ sung để chạy demo
├── Dockerfile                             # Đóng gói backend thành Docker image
├── build.gradle.kts                       # Thư viện và lệnh build, test
├── gradle/wrapper/                        # Cấu hình Gradle Wrapper
└── .github/workflows/ci.yml               # Build và kiểm thử trên GitHub Actions
```

## Quick start

Install **JDK 25** and start **Docker with Docker Compose**. On the first run, copy the development configuration and start the app from the repository root.

**Linux and macOS**

```sh
cp .env.example .env
./gradlew bootRun
```

**Windows PowerShell**

```powershell
Copy-Item .env.example .env
.\gradlew.bat bootRun
```

Spring Boot starts PostGIS (host port `5433`), Redis, RabbitMQ, and MinIO through Docker Compose. Flyway applies the database migrations and loads reference data on startup.

- [Swagger UI](http://localhost:8080/swagger-ui.html) · [Health check](http://localhost:8080/actuator/health)
- [Android emulator and device configuration](docs/setup-local.md#6-calling-the-api-from-the-android-app)
- [Load the optional W03-C demo seed](docs/setup-local.md#load-sample-listings-for-database-tests)
- [Run the two-account demo with fixed data, backup and restore](docs/demo/demo-guide.md) (Docker and Python only, no JDK)

## Modules and API contracts

REST endpoints use `/api/v1`. Use a bearer access token for protected endpoints and follow the individual API contracts for actions that require an `Idempotency-Key`. Chat uses STOMP over `/ws`.

| Module | What it handles | Reference |
| --- | --- | --- |
| `identity` | Phone-first accounts, sessions, profiles, consent, blocks, and administration | [Identity API](docs/api/identity-api.md) |
| `areaverification` | GPS area verification, renewal, and active area selection | [Area API](docs/api/area-api.md) |
| `listing` | Categories, listing management, image processing, favorites, nearby search, and filters | [Listing API](docs/api/listing-api.md) |
| `chat` | Conversations, messages, notifications, and push integration | [Chat and Notification API](docs/api/chat-api.md) · [STOMP frames](docs/api/chat-stomp.md) |
| `transaction` | Offers, reservations, appointments, GPS check-in, and transaction completion | [Transaction API](docs/api/transaction-api.md) |
| `reputation` | Reviews, reputation scores and trust labels | [Reputation API](docs/api/reputation-api.md) |
| `payment` | Payment methods, refunds, payouts and ledger | [Payment API](docs/api/payment-api.md) |
| `moderation` | Reports, disputes, sanctions and appeals | [Moderation API](docs/api/moderation-api.md) |
| `shared` | Security, error handling, storage, and common web utilities | [Code structure](docs/setup-local.md#5-code-structure) |

Import the [Postman collections and local environment](docs/postman/) to try the API. The [OpenAPI definition](docs/api/openapi.yml) is also available in the repository.

Staff sign-in, roles, audit logs and admin workflows are documented in the [Admin Console API](docs/api/admin-api.md) and [Admin Console UI plan](docs/plans/admin-web-ui-plan.md).

## Architecture

Local development calls Spring Boot directly. In deployment, Nginx serves two API and WebSocket replicas. A separate worker runs scheduled jobs. Firebase Cloud Messaging is optional and uses the configuration described in [local setup](docs/setup-local.md#92-firebase-cloud-messaging-real-push-fr-nt-02).

```mermaid
flowchart LR
    A["Android app"] -->|"REST + STOMP"| N["Nginx"]
    A -->|"presigned image URLs"| N
    FCM["Firebase Cloud Messaging (optional)"] -.->|"push"| A

    subgraph VM["Docker Compose"]
        N --> API["app-1 and app-2 (API and realtime)"]
        API --> APP
        W["worker (scheduled jobs)"] --> APP
        N --> M[("MinIO")]

        subgraph APP["Spring Boot modular monolith"]
            direction TB
            ID["identity"]
            AV["areaverification"]
            L["listing"]
            T["transaction"]
            REP["reputation"]
            PAY["payment"]
            MOD["moderation"]
            C["chat"]
            SH["shared"]
        end

        APP --> P[("PostgreSQL + PostGIS")]
        APP --> R[("Redis")]
        APP --> MQ[("RabbitMQ (chat relay)")]
        APP --> M
        PR["Prometheus"] --> APP
        G["Grafana"] --> PR
    end

    APP -.-> FCM
    APP --> SMTP["SMTP"]
```

## Build and test

```sh
./gradlew build
```

On Windows, run `.\gradlew.bat build`. Keep Docker running for Testcontainers. The build checks tests, Spring Modulith boundaries, Java formatting, and JaCoCo line coverage (60% overall and 80% for domain and application packages). Run `./gradlew format` if the formatting check reports changes.

- [Local setup and troubleshooting](docs/setup-local.md)
- [Environment configuration](docs/env-config.md)
- [GitHub Actions and coverage reports](docs/setup-ci.md)
- [Deployment guide](deploy/README.md)
