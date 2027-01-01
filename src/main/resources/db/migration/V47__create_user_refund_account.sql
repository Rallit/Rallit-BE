CREATE TABLE user_refund_account (
    user_id BIGINT PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    bank VARCHAR(30) NOT NULL,
    account_number VARCHAR(255) NOT NULL,
    account_holder VARCHAR(50) NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);
