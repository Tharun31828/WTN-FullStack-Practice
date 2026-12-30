<<<<<<< HEAD
# MedCore HMS — Hospital Management System

A full-stack **Hospital Management System** implementing all **25 requirements across 8 core modules and 17 functional areas**, intentionally designed as a **simple, clean modular monolith** for **100–150 concurrent users** — with **NO Kafka**, **NO Redis cluster**, **NO microservices**, and **NO S3/MinIO required**.

## Tech Stack
- **Frontend:** React 18 + Vite + React Router v6 + Axios + Recharts + Lucide React + `@stomp/stompjs`
- **Backend:** Spring Boot 3.4.5 (compiled for Java 17 LTS compatibility) — Spring Security + JWT + Spring Data JPA + Spring WebSocket (STOMP in-memory broker) + Spring Events (`@Async` + `@Scheduled`)
- **Database:** MySQL 8.0+ / 9.2 (`hms_db`, HikariCP pool max 20 connections — plenty for 100–150 users)
- **File Storage:** Local disk storage (`./uploads/`) with UUID filenames, extension/MIME validation, path-traversal guards, and authenticated downloads

## Simplified Architecture (100–150 Users, Zero Kafka)
```
React JS (:5173)  ──►  Spring Boot Modular Monolith (:8080)  ──►  MySQL (hms_db)
  REST + JWT             • Tomcat 150 threads / HikariCP 20         • InnoDB ACID
  STOMP WebSocket        • In-memory STOMP broker (/ws)             • Row locks (no double-book)
                         • Spring Events + @Async + @Scheduled      • FEFO batch locks
                         • Local disk uploads (./uploads/)
                         • DB notification outbox logs
```

## Quick Start

### 1. Database (MySQL)
MySQL creates `hms_db` automatically on backend startup (`createDatabaseIfNotExist=true`). A reference DDL script is also provided at [`database/schema.sql`](database/schema.sql).

If your MySQL root user has a password, pass it via environment variable:
```powershell
$env:DB_USERNAME="root"
$env:DB_PASSWORD="your_mysql_password"
```

### 2. Start Backend (`http://localhost:8080`)
```powershell
.\start-backend.ps1
```
On first boot, `DataInitializer` automatically seeds departments, roles, permissions, sample staff/patients, schedules, appointments, medical records, prescriptions, pharmacy batches (including 1 low-stock & 1 expiring soon alert), lab tests, invoices, payments, notifications, and a sample chat conversation.

### 3. Start Frontend (`http://localhost:5173`)
```powershell
.\start-frontend.ps1
```
The Vite dev server proxies `/api` and `/ws` directly to `http://localhost:8080`.

### 4. Demo Credentials
All seeded accounts share the password **`Password@123`** (also available as one-click fill buttons on the login page):

| Role | Email |
|---|---|
| **Admin** | `admin@hms.local` |
| **Doctor (Cardiology)** | `dr.sharma@hms.local` |
| **Doctor (General Medicine)** | `dr.patel@hms.local` |
| **Doctor (Pediatrics)** | `dr.nair@hms.local` |
| **Doctor (Orthopedics)** | `dr.reddy@hms.local` |
| **Nurse** | `nurse.anita@hms.local` |
| **Receptionist** | `reception@hms.local` |
| **Pharmacist** | `pharmacist@hms.local` |
| **Lab Technician** | `labtech@hms.local` |
| **Patient (Arjun)** | `patient.arjun@hms.local` |
| **Patient (Priya)** | `patient.priya@hms.local` |

## Optional Production Integrations (Env Vars)
By default, payment gateways and Email/SMS run safely in local dev/sandbox mode so everything works out-of-the-box:

| Feature | Env Vars | Default |
|---|---|---|
| **MySQL** | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | `localhost:3306/hms_db`, `root` |
| **JWT** | `JWT_SECRET`, `JWT_ACCESS_MINUTES`, `JWT_REFRESH_DAYS` | Dev secret (override in prod!) |
| **Payment Gateway** | `PAYMENT_GATEWAY_MODE` (`SIMULATED` / `RAZORPAY`), `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `PAYMENT_WEBHOOK_SECRET` | `SIMULATED` (HMAC-SHA256 verified + idempotent webhooks) |
| **Email (SMTP)** | `EMAIL_ENABLED=true`, `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD` | Logs safely to DB `notification_logs` |
| **SMS (Twilio)** | `SMS_ENABLED=true`, `TWILIO_ACCOUNT_SID`, `TWILIO_AUTH_TOKEN`, `TWILIO_FROM_NUMBER` | Logs safely to DB `notification_logs` |

## Running Automated Backend Tests
```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
cd backend
mvn test
```
The test profile uses H2 in `MODE=MySQL` and verifies RBAC isolation, double-booking prevention, auto-billing, FEFO pharmacy deduction & alerts, HMAC payment verification & webhook deduplication, direct lab report upload to patient EHR, analytics/CSV exports, and chat authorization.

## Requirements Traceability Matrix (25 / 25 Complete)
| Req. ID | Module | Requirement | Implementation |
|---|---|---|---|
| HMS-1.1 | User Management | Create, update, delete users | `AdminPage` + `UserController` (`/api/v1/users`) |
| HMS-1.2 | User Management | Role-based access control & permissions | `Role`, `Permission`, `@PreAuthorize`, RBAC matrix UI |
| HMS-1.3 | User Management | Doctor manage schedules & appointments | `AppointmentsPage` + Doctor Availability tab |
| HMS-1.4 | User Management | Doctor access patient medical records | `PatientsPage` Patient Chart modal |
| HMS-1.5 | User Management | Patient view own records & history | `/my-records` + patient-scoped API checks |
| HMS-1.6 | User Management | Patient book, reschedule, cancel appointments | `AppointmentsPage` slot picker + modals |
| HMS-2.1 | Patient Management | Register demographics, insurance, emergency contact | `RegisterPatientModal` + auto MRN (`MRN-YYYY-NNNN`) |
| HMS-2.2 | Patient Management | Maintain history, diagnoses, treatment plans | `medical_records` (vitals, outcome, `@Version`) |
| HMS-2.3 | Patient Management | Upload & manage test reports & prescriptions | `FileStorageService` + authenticated download |
| HMS-3.1 | Appointment Scheduling | Integrated calendar with slot availability | Monthly grid + `GET /doctors/{id}/slots` |
| HMS-3.2 | Appointment Scheduling | Status (Scheduled, Completed, Cancelled) | Pessimistic row lock prevents double-booking |
| HMS-3.3 | Appointment Scheduling | Manage doctor working hours & time slots | `doctor_schedules` + `doctor_leaves` |
| HMS-4.1 | Billing & Invoicing | Generate bills for treatments, consults, tests | Itemized invoices + auto-charge hooks |
| HMS-4.2 | Billing & Invoicing | Third-party payment gateway integration | `PaymentGatewayService` (SIMULATED / Razorpay + HMAC webhooks) |
| HMS-4.3 | Billing & Invoicing | Manage payment history & dues | Partial/full payments + printable receipt |
| HMS-5.1 | Reporting & Analytics | Dashboard for revenue, appointments, patients | `DashboardPage` Recharts KPIs & charts |
| HMS-5.2 | Reporting & Analytics | Filter by time range, department, doctor | Live filter bar wired to all API queries |
| HMS-5.3 | Reporting & Analytics | Custom staff/resource/outcome reports | Tabs + CSV export + Print view |
| HMS-6.1 | Pharmacy Management | Manage stock levels for medicines & equipment | Batches, FEFO deduction, `stock_movements` ledger |
| HMS-6.2 | Pharmacy Management | Notify for low-stock & expiry | Live alert banner + daily `@Scheduled` scan |
| HMS-6.3 | Pharmacy Management | Link prescriptions to records & orders | One-click `Dispense (FEFO)` from prescription queue |
| HMS-7.1 | Laboratory Management | Track test requests, results, payments | 5-stage pipeline + auto-billing |
| HMS-7.2 | Laboratory Management | Upload test results directly to patient records | Multipart upload creates `medical_documents` record |
| HMS-8.1 | Notifications | Email/SMS alerts for appointments, billing, health | Spring Events + `@Async` + DB outbox + `@Scheduled` reminders/retries |
| HMS-8.2 | Notifications | Real-time chat between patients & staff | Native STOMP WebSocket (`/ws`) + MySQL history + REST fallback |
=======
# WTN-FullStack-Practice
>>>>>>> 14f2c295432cdac4fb71fa6720cd038325b56058
