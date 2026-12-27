# Multi-Store Offline-First Retail POS Backend API (Spring Boot)

A multi-module REST API for a multi-store, offline-first retail Point of Sale (POS) and customer marketplace built with **Spring Boot 3**, **Java 17**, **Spring Security (JWT)**, **Spring Data JPA**, **H2 / PostgreSQL**, and **OpenAPI / Swagger UI**.

Base URL: `/api/v1`

## Default Seeded Credentials

- **Super Admin**: `admin@pos.local` / `Admin@123` (Cashier PIN: `1234`)
- **Cashier**: `cashier@pos.local` / `Cashier@123` (Cashier PIN: `5678`, store `STR-001`)
- **Vendor** (`FreshMart Vendor Store`, code `VND-001`): `vendor@pos.local` / `Vendor@123` (includes sample product `VND-001`)
- **Customer** (`APPROVED`): `customer@pos.local` / `Customer@123`

CORS is enabled across origins for local web, mobile (`10.0.2.2`), and desktop clients. OpenAPI JSON is served at `/v3/api-docs` and Swagger UI at `/swagger-ui.html`.

## Implemented Modules (4.1 – 4.37)

- **4.1 Authentication (`/api/v1/auth`)**: `login`, `logout`, `refresh`, `forgot-password`, `reset-password`, `change-password`, `pin/verify`, `me`, `sessions`
- **4.2 User Management (`/api/v1/users`)**: CRUD, soft delete, status toggle, assign roles/stores, reset PIN, `/users/me/permissions`
- **4.3 Roles & Permissions (`/api/v1/roles`, `/api/v1/permissions`)**: Custom roles, permission assignment
- **4.4 Organization & Store (`/api/v1/organizations`, `/api/v1/stores`)**: Multi-store management, store employees, store summary
- **4.5 Device & Terminal (`/api/v1/devices`, `/api/v1/terminals`)**: Registration, heartbeat, status, terminals
- **4.6 Category & Brand (`/api/v1/categories`, `/api/v1/brands`)**: CRUD and `/categories/tree`
- **4.7 Product Management (`/api/v1/products`)**: Search, barcode/SKU lookup, bulk import/export CSV, price updates + history, variants, extra barcodes, images
- **4.8 Inventory Management (`/api/v1/inventory`)**: Stock levels, low-stock, out-of-stock, expiring, adjustments, stock-in/out, movements, physical counts, valuation
- **4.9 Supplier & Purchase Orders (`/api/v1/suppliers`, `/api/v1/purchase-orders`)**: Suppliers, PO lifecycle (`approve`, `receive`, `cancel`, `receipts`)
- **4.10 Stock Transfers (`/api/v1/stock-transfers`)**: Inter-store transfer workflow (`approve`, `dispatch`, `receive`, `cancel`)
- **4.11 Customer Management (`/api/v1/customers`)**: CRUD, search, orders, loyalty, invoices
- **4.12 Cart Management (`/api/v1/carts`)**: Server-side cart, items, discount, hold/resume bills, calculate
- **4.13 Sales & Orders (`/api/v1/sales`, `/api/v1/orders`)**: Create, complete, cancel, void, today's sales, items, payments, receipt, search
- **4.14 Payment Management (`/api/v1/payment-methods`, `/api/v1/payments`)**: Cash, UPI, Paytm, Card, Split, refunds, Paytm webhook, reconciliation
- **4.15 Invoice & Receipt (`/api/v1/invoices`, `/api/v1/invoice-templates`)**: Generate, PDF download, receipt, email, credit notes, templates
- **4.16 Returns & Refunds (`/api/v1/returns`, `/api/v1/refunds`)**: Return requests, approve/reject, refund, restock
- **4.17 Discounts & Promotions (`/api/v1/discounts`, `/api/v1/promotions`, `/api/v1/coupons/validate`)**
- **4.18 Tax & GST (`/api/v1/tax-rates`, `/api/v1/tax-groups`, `/api/v1/tax/calculate`, `/api/v1/tax/hsn-codes`, `/api/v1/reports/gst`)**
- **4.19 Cash Register & Shift (`/api/v1/registers`, `/api/v1/shifts`)**: Open/close shift, cash-in/out, reconciliation
- **4.20 Expense Management (`/api/v1/expenses`, `/api/v1/expense-categories`)**
- **4.21 Dashboard (`/api/v1/dashboard/*`)**
- **4.22 Reports & Analytics (`/api/v1/reports/*`)**
- **4.23 Notifications (`/api/v1/notifications/*`)**: User-scoped in-app notification inbox, read state, preferences, and device tokens
- **4.24 Offline Synchronization (`/api/v1/sync/*`)**: `bootstrap`, `push`, `pull`, `status`, `conflicts`, `checkpoint`
- **4.25 Audit Logs (`/api/v1/audit-logs/*`)**
- **4.26 Application Settings (`/api/v1/settings/*`)**
- **4.27 Loyalty & Rewards (`/api/v1/loyalty/*`)**
- **4.28 Subscription Management (`/api/v1/plans`, `/api/v1/subscriptions/*`)**
- **4.29 File Management (`/api/v1/files/*`)**
- **4.30 Health & Version (`/api/v1/health`, `/api/v1/version`, `/api/v1/app/*`)**
- **4.31 Registration, Profile & Account Deletion (`/api/v1/users/register`, `/api/v1/vendors/register`, `GET/PUT/PATCH /api/v1/me`, `POST/GET/DELETE /api/v1/me/delete-request`)**: Account registration, self-service profile updates, and user/vendor account deletion requests to Super Admin
- **4.32 Super Admin (`/api/v1/admin/*`)**: Platform dashboard, account review & direct soft-delete (`DELETE /users/{id}`, `DELETE /vendors/{id}`), account deletion request review (`/deletion-requests/**`), activity, orders, disputes, payout discovery (`GET /payouts`, `GET /payouts/{id}`), and payout transfer hook
- **4.33 Vendor Portal (`/api/v1/vendor/*`)**: Vendor store profile (`GET/PUT/PATCH /store`), account deletion request (`/account/delete-request`), scoped staff CRUD, full product CRUD (`POST`, `GET`, `PUT` edit, partial `PATCH` update, `PATCH /status`, `DELETE` soft-delete), stock, fulfillment, and settlement ledger
- **4.34 Customer Marketplace (`/api/v1/cart`, `/api/v1/addresses`, `POST /api/v1/checkout/quote`, `POST /api/v1/checkout/orders`, `GET /api/v1/customer/orders`, `GET/POST /api/v1/products/{id}/reviews`)**: Multi-vendor checkout with optional `paymentMethod` and idempotent `clientOrderId`, buyer orders, and public review aggregates
- **4.35 POS Register API (`/api/v1/pos/*`)**: Sale quote, idempotent cash payment (`idempotencyKey`), returns, barcode lookup, shift aliases, and reports
- **4.36 Provider Hooks (`/api/v1/webhooks/payments/*`)**: `PaymentProviderAdapter` and `PayoutProvider` extension points; payment initiation returns `paymentId`, `checkoutUrl`, and `sdkToken` staging metadata
- **4.37 Guest Storefront (`/api/v1/storefront/*`)**: Anonymous catalog browse/search/detail, category tree, and active brands for approved vendor stores and platform listings

## All Run, Build & Test Commands

The project includes the Maven Wrapper (`mvnw.cmd` for Windows, `mvnw` for Linux/macOS), configured to use JDK 17 (`C:\Program Files\Java\jdk-17.0.20.1`) automatically without requiring a global `mvn` installation.

### 1. Run the Spring Boot Application

```powershell
# Windows (PowerShell / CMD)
.\mvnw.cmd spring-boot:run

# Run offline (when dependencies are already cached)
.\mvnw.cmd spring-boot:run -o

# Run on a custom port
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.port=8081"
```

```bash
# Linux / macOS / Git Bash
./mvnw spring-boot:run
```

### 2. Run Tests (Unit, Automation & Integration)

```powershell
# Run ALL tests (Unit + API Automation + Integration = 146 tests)
.\mvnw.cmd test

# Run ALL tests offline (fastest when dependencies are cached)
.\mvnw.cmd test -o

# Run ONLY Unit Tests (com.pos.unit.*)
.\mvnw.cmd test -Dtest="com.pos.unit.**"

# Run ONLY API Automation Tests (com.pos.automation.*)
.\mvnw.cmd test -Dtest="com.pos.automation.**"

# Run ONLY Integration Smoke Test
.\mvnw.cmd test -Dtest="PosApiIntegrationTest"

# Run a single test class (example)
.\mvnw.cmd test -Dtest="OrderServiceTest"
.\mvnw.cmd test -Dtest="CustomerCartSalesAutomationTest"
```

### 3. Build & Run Executable JAR

```powershell
# Clean compile only
.\mvnw.cmd clean compile

# Build executable JAR (runs all tests)
.\mvnw.cmd clean package

# Build executable JAR skipping tests
.\mvnw.cmd clean package -DskipTests

# Run the packaged JAR
java -jar target\backend-pos-1.0.0.jar
```

*(If Maven is already installed globally on your `PATH`, you can replace `.\mvnw.cmd` with `mvn` in any command above.)*

### 4. Useful Local URLs & Database

- **Swagger UI**: `http://localhost:8080/swagger-ui.html`
- **OpenAPI JSON**: `http://localhost:8080/v3/api-docs`
- **Health Check**: `http://localhost:8080/api/v1/health`
- **H2 Console**: `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:posdb`, User: `sa`, Password: *(empty)*)

To run against **PostgreSQL**, pass datasource properties or update `src/main/resources/application.yml`:

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--spring.datasource.url=jdbc:postgresql://localhost:5432/posdb --spring.datasource.driver-class-name=org.postgresql.Driver --spring.datasource.username=postgres --spring.datasource.password=your_password"
```

### 5. Run with Docker & Docker Compose (PostgreSQL)

```powershell
# Start PostgreSQL + POS Backend API together
docker compose up --build

# Run in detached mode
docker compose up --build -d

# Stop containers
docker compose down
```

### 6. CI/CD Pipeline (GitHub Actions)

Workflow file: `.github/workflows/ci-cd.yml`
- **`unit-tests`**: Runs `com.pos.unit.**` on JDK 17 (`ubuntu-latest`) and uploads Surefire reports.
- **`automation-tests`**: Runs `com.pos.automation.**` + `PosApiIntegrationTest` in parallel with `unit-tests` and uploads reports.
- **`build-package`**: Runs after both test jobs pass, packages `target/backend-pos-1.0.0.jar`, and uploads it as a build artifact.
- **`docker-publish`**: On pushes to `main`, builds the multi-stage `Dockerfile` and pushes tagged images (`sha-*`, `latest`) to GitHub Container Registry (`ghcr.io`).

### 7. Included Docs & Postman Files

- **API endpoint reference (POS and marketplace)**: `API_ENDPOINTS.md`
- **Complete Request & Response reference (all 374 endpoints)**: `API_REQUEST_RESPONSE.md`
- **Postman Collection (v2.1)**: `pos-api.postman_collection.json` includes modules 4.1–4.37. Set `vendorAccessToken` and `customerAccessToken` for the vendor and marketplace folders; the default `accessToken` is used elsewhere.
- **Postman Environment**: `pos-local.postman_environment.json`
- **Interview Questions & Answers**: `INTERVIEW_QA.md`

### 8. Web Frontend Portal (`web/`)

A zero-dependency web portal in [`web/`](web/README.md) integrates all backend modules with dedicated views (Guest Storefront, Auth & Profile, Super Admin, Vendor Portal, Customer Cart & Checkout, POS Register, Catalog & GST, Reports & Sync, and an interactive 400-endpoint API Explorer):

```powershell
cd web
npm start
# Open http://localhost:3000 (proxies /api/* -> http://localhost:8080)
```
