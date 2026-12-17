CREATE TABLE notifications (
 id uuid PRIMARY KEY,message_id uuid NOT NULL UNIQUE,task_id uuid NOT NULL,recipient_id uuid NOT NULL,
 type varchar(40) NOT NULL,message varchar(500) NOT NULL,created_at timestamptz NOT NULL,processed_at timestamptz NOT NULL,read_at timestamptz
);
CREATE INDEX notifications_recipient_date ON notifications(recipient_id,created_at DESC);
