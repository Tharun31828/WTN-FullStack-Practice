-- =====================================================================
-- MedCore Hospital Management System — MySQL 8.0+ / 9.2 Schema
-- Simplified Modular Monolith (No Kafka, No Redis, No PostgreSQL)
-- Note: Spring Boot automatically creates/updates these tables via JPA
--       (spring.jpa.hibernate.ddl-auto=update) on startup. This file
--       serves as the reference DDL and manual DB setup script.
-- =====================================================================

CREATE DATABASE IF NOT EXISTS hms_db
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE hms_db;

-- Module 1: Users, Roles, Permissions, Departments, Doctors
CREATE TABLE IF NOT EXISTS permissions (
  id VARCHAR(36) PRIMARY KEY,
  name VARCHAR(80) NOT NULL UNIQUE,
  description VARCHAR(255)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS roles (
  id VARCHAR(36) PRIMARY KEY,
  name VARCHAR(40) NOT NULL UNIQUE,
  description VARCHAR(255)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS role_permissions (
  role_id VARCHAR(36) NOT NULL,
  permission_id VARCHAR(36) NOT NULL,
  PRIMARY KEY (role_id, permission_id),
  FOREIGN KEY (role_id) REFERENCES roles(id),
  FOREIGN KEY (permission_id) REFERENCES permissions(id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS users (
  id VARCHAR(36) PRIMARY KEY,
  email VARCHAR(150) NOT NULL UNIQUE,
  password_hash VARCHAR(255) NOT NULL,
  full_name VARCHAR(150) NOT NULL,
  phone VARCHAR(30),
  active BOOLEAN NOT NULL DEFAULT TRUE,
  deleted_at DATETIME(6),
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  INDEX idx_users_email (email),
  INDEX idx_users_active (active, deleted_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS user_roles (
  user_id VARCHAR(36) NOT NULL,
  role_id VARCHAR(36) NOT NULL,
  PRIMARY KEY (user_id, role_id),
  FOREIGN KEY (user_id) REFERENCES users(id),
  FOREIGN KEY (role_id) REFERENCES roles(id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS departments (
  id VARCHAR(36) PRIMARY KEY,
  name VARCHAR(100) NOT NULL UNIQUE,
  description VARCHAR(255),
  active BOOLEAN NOT NULL DEFAULT TRUE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS doctors (
  id VARCHAR(36) PRIMARY KEY,
  user_id VARCHAR(36) NOT NULL UNIQUE,
  department_id VARCHAR(36),
  specialization VARCHAR(120),
  license_no VARCHAR(80) UNIQUE,
  consultation_fee DECIMAL(10,2) NOT NULL DEFAULT 500.00,
  experience_years INT DEFAULT 0,
  bio VARCHAR(500),
  room_number VARCHAR(30),
  FOREIGN KEY (user_id) REFERENCES users(id),
  FOREIGN KEY (department_id) REFERENCES departments(id),
  INDEX idx_doctors_dept (department_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS refresh_tokens (
  id VARCHAR(36) PRIMARY KEY,
  token_hash VARCHAR(128) NOT NULL UNIQUE,
  user_id VARCHAR(36) NOT NULL,
  expires_at DATETIME(6) NOT NULL,
  revoked BOOLEAN NOT NULL DEFAULT FALSE,
  FOREIGN KEY (user_id) REFERENCES users(id),
  INDEX idx_refresh_token_hash (token_hash),
  INDEX idx_refresh_user (user_id)
) ENGINE=InnoDB;

-- Module 2: Patients, EHR Medical Records, Documents, Prescriptions
CREATE TABLE IF NOT EXISTS patients (
  id VARCHAR(36) PRIMARY KEY,
  mrn VARCHAR(30) NOT NULL UNIQUE,
  user_id VARCHAR(36) UNIQUE,
  first_name VARCHAR(80) NOT NULL,
  last_name VARCHAR(80) NOT NULL,
  date_of_birth DATE,
  gender VARCHAR(20),
  blood_group VARCHAR(10),
  email VARCHAR(150),
  phone VARCHAR(30),
  address VARCHAR(400),
  allergies VARCHAR(500),
  insurance_provider VARCHAR(120),
  insurance_policy_no VARCHAR(80),
  emergency_contact_name VARCHAR(120),
  emergency_contact_phone VARCHAR(30),
  emergency_contact_relation VARCHAR(60),
  consent_given BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  FOREIGN KEY (user_id) REFERENCES users(id),
  INDEX idx_patients_mrn (mrn),
  INDEX idx_patients_user (user_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS medical_records (
  id VARCHAR(36) PRIMARY KEY,
  patient_id VARCHAR(36) NOT NULL,
  doctor_id VARCHAR(36) NOT NULL,
  appointment_id VARCHAR(36),
  visit_date DATE NOT NULL,
  chief_complaint VARCHAR(500),
  diagnosis VARCHAR(500) NOT NULL,
  treatment_plan TEXT,
  notes TEXT,
  blood_pressure VARCHAR(30),
  heart_rate VARCHAR(20),
  temperature VARCHAR(20),
  outcome VARCHAR(120),
  version INT NOT NULL DEFAULT 0,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  FOREIGN KEY (patient_id) REFERENCES patients(id),
  FOREIGN KEY (doctor_id) REFERENCES doctors(id),
  INDEX idx_ehr_patient (patient_id),
  INDEX idx_ehr_doctor (doctor_id),
  INDEX idx_ehr_appt (appointment_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS medical_documents (
  id VARCHAR(36) PRIMARY KEY,
  patient_id VARCHAR(36) NOT NULL,
  medical_record_id VARCHAR(36),
  lab_order_id VARCHAR(36),
  category VARCHAR(40) NOT NULL,
  title VARCHAR(180) NOT NULL,
  original_filename VARCHAR(255) NOT NULL,
  storage_key VARCHAR(255) NOT NULL UNIQUE,
  content_type VARCHAR(120) NOT NULL,
  size_bytes BIGINT NOT NULL,
  uploaded_by_user_id VARCHAR(36),
  uploaded_by_name VARCHAR(150),
  uploaded_at DATETIME(6) NOT NULL,
  FOREIGN KEY (patient_id) REFERENCES patients(id),
  INDEX idx_doc_patient (patient_id),
  INDEX idx_doc_record (medical_record_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS prescriptions (
  id VARCHAR(36) PRIMARY KEY,
  patient_id VARCHAR(36) NOT NULL,
  doctor_id VARCHAR(36) NOT NULL,
  medical_record_id VARCHAR(36),
  notes VARCHAR(500),
  status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
  created_at DATETIME(6) NOT NULL,
  FOREIGN KEY (patient_id) REFERENCES patients(id),
  FOREIGN KEY (doctor_id) REFERENCES doctors(id),
  INDEX idx_rx_patient (patient_id),
  INDEX idx_rx_record (medical_record_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS prescription_items (
  id VARCHAR(36) PRIMARY KEY,
  prescription_id VARCHAR(36) NOT NULL,
  inventory_item_id VARCHAR(36),
  medication_name VARCHAR(150) NOT NULL,
  dosage VARCHAR(80),
  frequency VARCHAR(80),
  duration_days INT,
  quantity INT NOT NULL DEFAULT 1,
  instructions VARCHAR(300),
  FOREIGN KEY (prescription_id) REFERENCES prescriptions(id)
) ENGINE=InnoDB;

-- Module 3: Scheduling & Appointments
CREATE TABLE IF NOT EXISTS doctor_schedules (
  id VARCHAR(36) PRIMARY KEY,
  doctor_id VARCHAR(36) NOT NULL,
  day_of_week VARCHAR(15) NOT NULL,
  start_time TIME NOT NULL,
  end_time TIME NOT NULL,
  slot_duration_minutes INT NOT NULL DEFAULT 30,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  UNIQUE KEY uk_doc_day (doctor_id, day_of_week),
  FOREIGN KEY (doctor_id) REFERENCES doctors(id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS doctor_leaves (
  id VARCHAR(36) PRIMARY KEY,
  doctor_id VARCHAR(36) NOT NULL,
  leave_date DATE NOT NULL,
  reason VARCHAR(255),
  FOREIGN KEY (doctor_id) REFERENCES doctors(id),
  INDEX idx_doc_leave_date (doctor_id, leave_date)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS appointments (
  id VARCHAR(36) PRIMARY KEY,
  patient_id VARCHAR(36) NOT NULL,
  doctor_id VARCHAR(36) NOT NULL,
  appointment_date DATE NOT NULL,
  start_time TIME NOT NULL,
  end_time TIME NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
  reason VARCHAR(500),
  cancellation_reason VARCHAR(300),
  notes VARCHAR(500),
  reminder_sent BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  FOREIGN KEY (patient_id) REFERENCES patients(id),
  FOREIGN KEY (doctor_id) REFERENCES doctors(id),
  INDEX idx_appt_doctor_date (doctor_id, appointment_date, status),
  INDEX idx_appt_patient (patient_id),
  INDEX idx_appt_date (appointment_date)
) ENGINE=InnoDB;

-- Module 4: Billing, Payments, Webhooks
CREATE TABLE IF NOT EXISTS invoices (
  id VARCHAR(36) PRIMARY KEY,
  invoice_no VARCHAR(40) NOT NULL UNIQUE,
  patient_id VARCHAR(36) NOT NULL,
  appointment_id VARCHAR(36),
  doctor_id VARCHAR(36),
  department_id VARCHAR(36),
  issue_date DATE NOT NULL,
  due_date DATE,
  subtotal DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  tax_rate_percent DECIMAL(5,2) NOT NULL DEFAULT 5.00,
  tax_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  total_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  paid_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  due_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  status VARCHAR(20) NOT NULL DEFAULT 'UNPAID',
  notes VARCHAR(500),
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  FOREIGN KEY (patient_id) REFERENCES patients(id),
  INDEX idx_inv_patient (patient_id),
  INDEX idx_inv_status (status),
  INDEX idx_inv_date (issue_date)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS invoice_line_items (
  id VARCHAR(36) PRIMARY KEY,
  invoice_id VARCHAR(36) NOT NULL,
  item_type VARCHAR(30) NOT NULL,
  reference_id VARCHAR(64),
  description VARCHAR(255) NOT NULL,
  quantity INT NOT NULL DEFAULT 1,
  unit_price DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  FOREIGN KEY (invoice_id) REFERENCES invoices(id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS payments (
  id VARCHAR(36) PRIMARY KEY,
  invoice_id VARCHAR(36) NOT NULL,
  amount DECIMAL(12,2) NOT NULL,
  method VARCHAR(30) NOT NULL,
  gateway_provider VARCHAR(30),
  gateway_order_id VARCHAR(100),
  gateway_ref VARCHAR(120) UNIQUE,
  status VARCHAR(20) NOT NULL DEFAULT 'SUCCESS',
  notes VARCHAR(300),
  paid_at DATETIME(6) NOT NULL,
  FOREIGN KEY (invoice_id) REFERENCES invoices(id),
  INDEX idx_pay_invoice (invoice_id),
  INDEX idx_pay_ref (gateway_ref)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS payment_webhook_logs (
  id VARCHAR(36) PRIMARY KEY,
  event_id VARCHAR(120) NOT NULL UNIQUE,
  provider VARCHAR(30) NOT NULL,
  signature_valid BOOLEAN NOT NULL,
  payload TEXT,
  received_at DATETIME(6) NOT NULL
) ENGINE=InnoDB;

-- Module 6: Pharmacy Inventory, FEFO Batches, Orders & Ledger
CREATE TABLE IF NOT EXISTS inventory_items (
  id VARCHAR(36) PRIMARY KEY,
  sku VARCHAR(50) NOT NULL UNIQUE,
  name VARCHAR(150) NOT NULL,
  category VARCHAR(30) NOT NULL,
  unit VARCHAR(30) NOT NULL DEFAULT 'STRIP',
  reorder_level INT NOT NULL DEFAULT 20,
  unit_price DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  description VARCHAR(300),
  created_at DATETIME(6) NOT NULL,
  INDEX idx_inv_item_sku (sku)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS inventory_batches (
  id VARCHAR(36) PRIMARY KEY,
  inventory_item_id VARCHAR(36) NOT NULL,
  batch_number VARCHAR(60) NOT NULL,
  expiry_date DATE NOT NULL,
  quantity_on_hand INT NOT NULL,
  purchase_cost DECIMAL(10,2),
  manufacturer VARCHAR(120),
  received_at DATETIME(6) NOT NULL,
  FOREIGN KEY (inventory_item_id) REFERENCES inventory_items(id),
  INDEX idx_batch_fefo (inventory_item_id, expiry_date)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS pharmacy_orders (
  id VARCHAR(36) PRIMARY KEY,
  order_no VARCHAR(40) NOT NULL UNIQUE,
  prescription_id VARCHAR(36),
  patient_id VARCHAR(36) NOT NULL,
  invoice_id VARCHAR(36),
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  total_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  dispensed_by VARCHAR(150),
  dispensed_at DATETIME(6),
  created_at DATETIME(6) NOT NULL,
  FOREIGN KEY (patient_id) REFERENCES patients(id),
  INDEX idx_ph_order_patient (patient_id),
  INDEX idx_ph_order_rx (prescription_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS pharmacy_order_items (
  id VARCHAR(36) PRIMARY KEY,
  order_id VARCHAR(36) NOT NULL,
  inventory_item_id VARCHAR(36),
  item_name VARCHAR(150) NOT NULL,
  quantity INT NOT NULL,
  unit_price DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  line_total DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  batch_allocations VARCHAR(300),
  FOREIGN KEY (order_id) REFERENCES pharmacy_orders(id),
  FOREIGN KEY (inventory_item_id) REFERENCES inventory_items(id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS stock_movements (
  id VARCHAR(36) PRIMARY KEY,
  inventory_item_id VARCHAR(36) NOT NULL,
  batch_number VARCHAR(60),
  movement_type VARCHAR(30) NOT NULL,
  quantity_delta INT NOT NULL,
  reference_id VARCHAR(64),
  reason VARCHAR(300),
  actor_email VARCHAR(150),
  created_at DATETIME(6) NOT NULL,
  FOREIGN KEY (inventory_item_id) REFERENCES inventory_items(id),
  INDEX idx_stock_mov_item (inventory_item_id),
  INDEX idx_stock_mov_date (created_at)
) ENGINE=InnoDB;

-- Module 7: Laboratory
CREATE TABLE IF NOT EXISTS lab_test_catalog (
  id VARCHAR(36) PRIMARY KEY,
  code VARCHAR(40) NOT NULL UNIQUE,
  name VARCHAR(150) NOT NULL,
  category VARCHAR(80),
  sample_type VARCHAR(60),
  reference_range VARCHAR(200),
  price DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  turnaround_hours INT DEFAULT 24,
  active BOOLEAN NOT NULL DEFAULT TRUE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS lab_orders (
  id VARCHAR(36) PRIMARY KEY,
  order_no VARCHAR(40) NOT NULL UNIQUE,
  patient_id VARCHAR(36) NOT NULL,
  doctor_id VARCHAR(36),
  test_id VARCHAR(36) NOT NULL,
  medical_record_id VARCHAR(36),
  invoice_id VARCHAR(36),
  status VARCHAR(30) NOT NULL DEFAULT 'REQUESTED',
  payment_status VARCHAR(20) NOT NULL DEFAULT 'UNPAID',
  fee DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  result_value VARCHAR(255),
  result_notes TEXT,
  abnormal_flag BOOLEAN NOT NULL DEFAULT FALSE,
  result_document_id VARCHAR(36),
  verified_by VARCHAR(150),
  requested_at DATETIME(6) NOT NULL,
  verified_at DATETIME(6),
  FOREIGN KEY (patient_id) REFERENCES patients(id),
  FOREIGN KEY (doctor_id) REFERENCES doctors(id),
  FOREIGN KEY (test_id) REFERENCES lab_test_catalog(id),
  INDEX idx_lab_order_patient (patient_id),
  INDEX idx_lab_order_status (status)
) ENGINE=InnoDB;

-- Module 8: Notifications, Delivery Outbox Logs, Real-Time Chat & Audit Logs
CREATE TABLE IF NOT EXISTS notifications (
  id VARCHAR(36) PRIMARY KEY,
  recipient_user_id VARCHAR(36) NOT NULL,
  category VARCHAR(40) NOT NULL,
  title VARCHAR(160) NOT NULL,
  message VARCHAR(600) NOT NULL,
  is_read BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(6) NOT NULL,
  INDEX idx_notif_user (recipient_user_id, is_read, created_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS notification_logs (
  id VARCHAR(36) PRIMARY KEY,
  recipient_user_id VARCHAR(36),
  recipient_address VARCHAR(160) NOT NULL,
  channel VARCHAR(15) NOT NULL,
  category VARCHAR(40) NOT NULL,
  subject VARCHAR(160),
  body TEXT,
  status VARCHAR(20) NOT NULL DEFAULT 'LOGGED',
  attempt_count INT NOT NULL DEFAULT 0,
  last_error VARCHAR(500),
  created_at DATETIME(6) NOT NULL,
  sent_at DATETIME(6),
  INDEX idx_notif_log_status (status)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS chat_conversations (
  id VARCHAR(36) PRIMARY KEY,
  participant_a_id VARCHAR(36) NOT NULL,
  participant_b_id VARCHAR(36) NOT NULL,
  subject VARCHAR(150),
  last_message_preview VARCHAR(200),
  last_message_at DATETIME(6),
  created_at DATETIME(6) NOT NULL,
  FOREIGN KEY (participant_a_id) REFERENCES users(id),
  FOREIGN KEY (participant_b_id) REFERENCES users(id),
  INDEX idx_chat_conv_p (participant_a_id, participant_b_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS chat_messages (
  id VARCHAR(36) PRIMARY KEY,
  conversation_id VARCHAR(36) NOT NULL,
  sender_id VARCHAR(36) NOT NULL,
  body TEXT NOT NULL,
  is_read BOOLEAN NOT NULL DEFAULT FALSE,
  sent_at DATETIME(6) NOT NULL,
  FOREIGN KEY (conversation_id) REFERENCES chat_conversations(id),
  FOREIGN KEY (sender_id) REFERENCES users(id),
  INDEX idx_chat_msg_conv (conversation_id, sent_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS audit_logs (
  id VARCHAR(36) PRIMARY KEY,
  actor_user_id VARCHAR(36),
  actor_email VARCHAR(150),
  action VARCHAR(80) NOT NULL,
  entity_type VARCHAR(80) NOT NULL,
  entity_id VARCHAR(64),
  details VARCHAR(1000),
  created_at DATETIME(6) NOT NULL,
  INDEX idx_audit_entity (entity_type, entity_id),
  INDEX idx_audit_created (created_at)
) ENGINE=InnoDB;
