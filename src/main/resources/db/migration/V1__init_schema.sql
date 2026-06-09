CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    middle_name VARCHAR(100),
    age INTEGER,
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
    id BIGSERIAL PRIMARY KEY,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    phone_number VARCHAR(20) NOT NULL,
    telegram_user_id BIGINT,
    telegram_chat_id BIGINT,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uk_admins_phone UNIQUE (phone_number)
);

CREATE INDEX idx_admins_telegram ON admins (telegram_user_id);

CREATE TABLE debts (
    id BIGSERIAL PRIMARY KEY,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    user_id BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    created_date DATE NOT NULL,
    reason_text TEXT NOT NULL,
    reason_photo_file_id VARCHAR(255),
    total_amount NUMERIC(19, 2) NOT NULL,
    paid_amount NUMERIC(19, 2) NOT NULL DEFAULT 0,
    due_date DATE NOT NULL,
    note TEXT,
    status VARCHAR(20) NOT NULL,
    last_reminder_at DATE
);

CREATE INDEX idx_debts_user_id ON debts (user_id);
CREATE INDEX idx_debts_created_date ON debts (created_date);
CREATE INDEX idx_debts_due_date ON debts (due_date);
CREATE INDEX idx_debts_status ON debts (status);

CREATE TABLE payments (
    id BIGSERIAL PRIMARY KEY,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    user_id BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    debt_id BIGINT NOT NULL REFERENCES debts (id) ON DELETE CASCADE,
    amount NUMERIC(19, 2) NOT NULL,
    receipt_file_id VARCHAR(255) NOT NULL,
    receipt_caption VARCHAR(500),
    status VARCHAR(30) NOT NULL,
    admin_comment VARCHAR(500),
    processed_at TIMESTAMP WITH TIME ZONE,
    processed_by_admin_id BIGINT REFERENCES admins (id)
);

CREATE INDEX idx_payments_user_id ON payments (user_id);
CREATE INDEX idx_payments_debt_id ON payments (debt_id);
CREATE INDEX idx_payments_status ON payments (status);

CREATE TABLE bank_accounts (
    id BIGSERIAL PRIMARY KEY,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    bank_name VARCHAR(150) NOT NULL,
    holder_name VARCHAR(150) NOT NULL,
    card_number VARCHAR(32) NOT NULL,
    note VARCHAR(500),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by_admin_id BIGINT REFERENCES admins (id)
);

CREATE TABLE audit_logs (
    id BIGSERIAL PRIMARY KEY,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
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
    id BIGSERIAL PRIMARY KEY,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    telegram_user_id BIGINT NOT NULL,
    chat_id BIGINT NOT NULL,
    actor_type VARCHAR(20) NOT NULL,
    state VARCHAR(50) NOT NULL,
    payload TEXT NOT NULL,
    current_page INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT uk_conversation_sessions_telegram_user UNIQUE (telegram_user_id)
);

CREATE INDEX idx_conversation_sessions_chat_id ON conversation_sessions (chat_id);

CREATE TABLE system_settings (
    setting_key VARCHAR(120) PRIMARY KEY,
    setting_value TEXT NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
