CREATE TABLE activity_events (
 event_id uuid PRIMARY KEY,task_id uuid NOT NULL,actor_id uuid NOT NULL,actor varchar(80) NOT NULL,
 type varchar(40) NOT NULL,title varchar(160) NOT NULL,timestamp timestamptz NOT NULL,processed_at timestamptz NOT NULL,details text NOT NULL
);
CREATE INDEX activity_task_date ON activity_events(task_id,timestamp DESC);
