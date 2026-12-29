ALTER TABLE disputes
    DROP CONSTRAINT disputes_resolution_actions_chk,
    ADD CONSTRAINT disputes_resolution_actions_chk CHECK (resolution_actions <@ ARRAY [
        'REFUND', 'RELEASE', 'SELLER_REFUND', 'CANCEL_TRADE', 'RESTORE_SCORE', 'HIDE_REVIEW', 'APPLY_PENALTY'
    ]::VARCHAR(15)[]);

ALTER TABLE payments ADD COLUMN seller_refunded_at TIMESTAMPTZ;
ALTER TABLE payments ADD CONSTRAINT payments_seller_refunded_method_chk
    CHECK (seller_refunded_at IS NULL OR method = 'BANK_TRANSFER_QR');

CREATE TABLE seller_refunds (
    dispute_id UUID PRIMARY KEY REFERENCES disputes (id),
    transaction_id UUID NOT NULL UNIQUE,
    buyer_id UUID NOT NULL,
    seller_id UUID NOT NULL,
    payment_id UUID,
    amount BIGINT NOT NULL CHECK (amount > 0),
    status VARCHAR(20) NOT NULL CHECK (status IN ('WAITING_ACCOUNT', 'REQUESTED', 'SENT', 'ESCALATED', 'COMPLETED', 'CLOSED')),
    method VARCHAR(20) CHECK (method IN ('CASH', 'BANK_TRANSFER_QR')),
    evidence_keys VARCHAR(200)[] NOT NULL DEFAULT '{}',
    note VARCHAR(1000) NOT NULL,
    not_received_note VARCHAR(500),
    deadline_at TIMESTAMPTZ,
    next_action_at TIMESTAMPTZ,
    sent_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    extended BOOLEAN NOT NULL DEFAULT FALSE,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT seller_refunds_parties_chk CHECK (buyer_id <> seller_id),
    CONSTRAINT seller_refunds_photos_chk CHECK (cardinality(evidence_keys) BETWEEN 0 AND 3)
);
CREATE INDEX seller_refunds_due_idx ON seller_refunds (next_action_at) WHERE next_action_at IS NOT NULL;
CREATE INDEX seller_refunds_buyer_idx ON seller_refunds (buyer_id) WHERE status = 'WAITING_ACCOUNT';
CREATE INDEX seller_refunds_seller_idx ON seller_refunds (seller_id) WHERE status NOT IN ('COMPLETED', 'CLOSED');

INSERT INTO app_parameters (key, value, description)
VALUES ('seller_refund.wait_account_days', '7', 'Days for the buyer to add an account'),
       ('seller_refund.pay_days', '3', 'Days for the seller to repay once the buyer can receive a transfer'),
       ('seller_refund.remind_hours', '24', 'Hours before the seller deadline and after the seller submits proof'),
       ('seller_refund.confirm_hours', '72', 'Hours for the buyer to confirm or contest submitted proof')
ON CONFLICT (key) DO NOTHING;
