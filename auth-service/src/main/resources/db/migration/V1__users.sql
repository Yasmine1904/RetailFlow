CREATE TABLE users (
 id uuid PRIMARY KEY, username varchar(80) NOT NULL UNIQUE, display_name varchar(100) NOT NULL,
 password_hash varchar(100) NOT NULL, role varchar(20) NOT NULL CHECK(role IN ('MANAGER','EMPLOYEE'))
);
