-- V2's CHECK constraint used lowercase values ('pending', 'accepted'), but the
-- JPA entity (FriendshipStatus, @Enumerated(EnumType.STRING)) persists uppercase
-- names ('PENDING', 'ACCEPTED'), causing every insert/update to violate the check.
ALTER TABLE friendship DROP CONSTRAINT chk_friendship_status;
ALTER TABLE friendship ADD CONSTRAINT chk_friendship_status CHECK (status IN ('PENDING', 'ACCEPTED'));
ALTER TABLE friendship ALTER COLUMN status SET DEFAULT 'PENDING';
