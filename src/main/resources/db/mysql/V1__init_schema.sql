CREATE TABLE users (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    middle_name VARCHAR(100),
    age INT,
    phone_number VARCHAR(20) NOT NULL,
    address VARCHAR(500) NOT NULL,
    telegram_user_id BIGINT,
    telegram_chat_id BIGINT,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uk_users_phone UNIQUE (phone_number)
);

CREATE INDEX idx_users_phone ON users (phone_number);
CREATE INDEX idx_users_telegram ON users (telegram_user_id);

CREATE TABLE admins (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    phone_number VARCHAR(20) NOT NULL,
    telegram_user_id BIGINT,
    telegram_chat_id BIGINT,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uk_admins_phone UNIQUE (phone_number)
);

CREATE INDEX idx_admins_telegram ON admins (telegram_user_id);

CREATE TABLE debts (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    user_id BIGINT NOT NULL,
    created_date DATE NOT NULL,
    reason_text TEXT NOT NULL,
    reason_photo_file_id VARCHAR(255),
    total_amount DECIMAL(19, 2) NOT NULL,
    paid_amount DECIMAL(19, 2) NOT NULL DEFAULT 0,
    due_date DATE NOT NULL,
    note TEXT,
    status VARCHAR(20) NOT NULL,
    last_reminder_at DATE,
    CONSTRAINT fk_debts_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_debts_user_id ON debts (user_id);
CREATE INDEX idx_debts_created_date ON debts (created_date);
CREATE INDEX idx_debts_due_date ON debts (due_date);
CREATE INDEX idx_debts_status ON debts (status);

CREATE TABLE payments (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    user_id BIGINT NOT NULL,
    debt_id BIGINT NOT NULL,
    amount DECIMAL(19, 2) NOT NULL,
    receipt_file_id VARCHAR(255) NOT NULL,
    receipt_caption VARCHAR(500),
    status VARCHAR(30) NOT NULL,
    admin_comment VARCHAR(500),
    processed_at TIMESTAMP NULL,
    processed_by_admin_id BIGINT,
    CONSTRAINT fk_payments_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_payments_debt FOREIGN KEY (debt_id) REFERENCES debts (id) ON DELETE CASCADE,
    CONSTRAINT fk_payments_admin FOREIGN KEY (processed_by_admin_id) REFERENCES admins (id)
);

CREATE INDEX idx_payments_user_id ON payments (user_id);
CREATE INDEX idx_payments_debt_id ON payments (debt_id);
CREATE INDEX idx_payments_status ON payments (status);

CREATE TABLE bank_accounts (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    bank_name VARCHAR(150) NOT NULL,
    holder_name VARCHAR(150) NOT NULL,
    card_number VARCHAR(32) NOT NULL,
    note VARCHAR(500),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by_admin_id BIGINT,
    CONSTRAINT fk_bank_accounts_admin FOREIGN KEY (created_by_admin_id) REFERENCES admins (id)
);

CREATE TABLE audit_logs (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    actor_type VARCHAR(20) NOT NULL,
    actor_phone VARCHAR(20),
    action VARCHAR(100) NOT NULL,
    entity_type VARCHAR(100) NOT NULL,
    entity_id BIGINT,
    payload TEXT
);

CREATE INDEX idx_audit_logs_entity ON audit_logs (entity_type, entity_id);
CREATE INDEX idx_audit_logs_action ON audit_logs (action);

CREATE TABLE conversation_sessions (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    telegram_user_id BIGINT NOT NULL,
    chat_id BIGINT NOT NULL,
    actor_type VARCHAR(20) NOT NULL,
    state VARCHAR(50) NOT NULL,
    payload TEXT NOT NULL,
    current_page INT NOT NULL DEFAULT 0,
    CONSTRAINT uk_conversation_sessions_telegram_user UNIQUE (telegram_user_id)
);

CREATE INDEX idx_conversation_sessions_chat_id ON conversation_sessions (chat_id);

CREATE TABLE system_settings (
    setting_key VARCHAR(120) NOT NULL PRIMARY KEY,
    setting_value TEXT NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
