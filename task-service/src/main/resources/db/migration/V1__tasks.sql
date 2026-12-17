CREATE TABLE tasks (
 id uuid PRIMARY KEY, title varchar(160) NOT NULL CHECK(length(trim(title))>0), description varchar(4000) NOT NULL,
 category varchar(30) NOT NULL CHECK(category IN ('RESTOCKING','EXPIRY_CHECK','PRICE_UPDATE','CLEANING','INVENTORY_CHECK','OTHER')),
 priority varchar(10) NOT NULL CHECK(priority IN ('LOW','MEDIUM','HIGH')),
 status varchar(20) NOT NULL CHECK(status IN ('TODO','IN_PROGRESS','COMPLETED')),
 assigned_to uuid, assignee_name varchar(100), created_by uuid NOT NULL, created_at timestamptz NOT NULL,
 updated_at timestamptz NOT NULL, due_date timestamptz, completed_at timestamptz, version bigint NOT NULL DEFAULT 0,
 CHECK (status='TODO' OR assigned_to IS NOT NULL), CHECK ((status='COMPLETED')=(completed_at IS NOT NULL))
);
CREATE INDEX tasks_assignee_status ON tasks(assigned_to,status);
INSERT INTO tasks(id,title,description,category,priority,status,assigned_to,assignee_name,created_by,created_at,updated_at,due_date,completed_at) VALUES
 ('10000000-0000-0000-0000-000000000001','Restock breakfast aisle','Fill the cereal shelves and check labels.','RESTOCKING','HIGH','TODO','00000000-0000-0000-0000-000000000002','Maria','00000000-0000-0000-0000-000000000001','2026-11-30T08:00:00Z','2026-11-30T08:00:00Z',NULL,NULL),
 ('10000000-0000-0000-0000-000000000002','Check dairy expiry dates','Check milk and yoghurt; flag products expiring today.','EXPIRY_CHECK','HIGH','IN_PROGRESS','00000000-0000-0000-0000-000000000003','Andrei','00000000-0000-0000-0000-000000000001','2026-11-30T08:00:00Z','2026-11-30T08:05:00Z',NULL,NULL),
 ('10000000-0000-0000-0000-000000000003','Clean checkout counters','Clean all counters before opening.','CLEANING','MEDIUM','COMPLETED','00000000-0000-0000-0000-000000000004','Elena','00000000-0000-0000-0000-000000000001','2026-11-30T07:00:00Z','2026-11-30T07:30:00Z',NULL,'2026-11-30T07:30:00Z'),
 ('10000000-0000-0000-0000-000000000004','Update seasonal price labels','Replace promotional shelf labels.','PRICE_UPDATE','LOW','TODO',NULL,NULL,'00000000-0000-0000-0000-000000000001','2026-11-30T08:00:00Z','2026-11-30T08:00:00Z',NULL,NULL);
