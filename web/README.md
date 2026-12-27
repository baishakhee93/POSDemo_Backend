# POS & Marketplace Web Frontend

Full-featured web portal integrated with the Spring Boot POS & Marketplace backend (`http://localhost:8080/api/v1`).

## Quick Start

1. **Start the Spring Boot backend** (from repo root):
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```
2. **Start the Web App** (from `web/`):
   ```powershell
   cd web
   npm start
   ```
3. Open **http://localhost:3000** in your browser.

All `/api/*` requests are proxied to `BACKEND_URL` (default `http://127.0.0.1:8080`), or you can configure a custom API base URL directly in the top bar.

## Included Portals & Modules (All 37 API Modules)
- **Guest Storefront:** Browse & search active vendor/platform products, filter by categories/brands, view product reviews.
- **Auth & Profile:** Login (with quick demo buttons), Customer & Vendor Registration (with category, estimated store value, image), Profile & Avatar upload, Change Password, Session management, Account deletion requests.
- **Super Admin Portal:** Dashboard, Vendor Review (Category, Owner Name, Phone, Email, Business Address, Store Value, Password, Image), Vendor/Customer Approval & Password/Image management, Admin Vendor Product CRUD, Account Deletion Requests, Disputes, Payouts, Users, Roles & Permissions, Organizations, Stores, Devices/Terminals, Audit Logs, Global Settings, SaaS Plans.
- **Vendor Portal:** Dashboard, Store Profile & Image upload, Product CRUD & Image upload, Inventory & Stock Movements, Staff Management, Fulfillment Order transitions, Payouts, Self-service Password change.
- **Customer Marketplace:** Cart, Addresses, Checkout Quote & Order placement, Order Tracking, Cancellation & Return requests, Verified Reviews.
- **POS Register & Finance:** Register Cart (Hold/Resume, Discounts/Coupons, Tax Calc), POS Sales & Cash Tender, Receipts, Shifts & Cash Registers, Sales/Orders, Payments & Refunds, Invoices (PDF/Email/Templates), Returns.
- **Catalog, Inventory & Operations:** Categories, Brands, Master Products (Variants, Barcodes, Price History, Bulk Import, CSV Export), Inventory Counts & Valuation, Suppliers & Purchase Orders, Stock Transfers, Customers & Loyalty, Discounts & Promotions, Tax/GST/HSN, Expenses.
- **Analytics & System:** Executive Dashboard, all 19 Reports + CSV Export, Notifications, Offline Sync, File Manager, Health & App Config, Payment Webhook Tester, plus an **All 400 Endpoints API Explorer**.
