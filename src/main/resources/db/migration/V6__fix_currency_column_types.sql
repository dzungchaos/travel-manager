-- V1/V4 used CHAR(3) (Postgres bpchar) for currency codes, but the JPA entities
-- map these String fields to VARCHAR by default, causing Hibernate schema
-- validation to fail with "wrong column type encountered... found [bpchar],
-- but expecting [varchar(3)]" on startup.
ALTER TABLE trip ALTER COLUMN default_currency TYPE VARCHAR(3);
ALTER TABLE expense ALTER COLUMN currency TYPE VARCHAR(3);
