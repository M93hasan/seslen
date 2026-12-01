-- Retain the most recently seen active television for each account.
UPDATE devices SET revoked=1
WHERE revoked=0 AND id NOT IN (
 SELECT id FROM (
  SELECT id, ROW_NUMBER() OVER (PARTITION BY owner ORDER BY last_seen DESC, rowid DESC) AS rn
  FROM devices WHERE revoked=0
 ) WHERE rn=1
);
CREATE TRIGGER IF NOT EXISTS seslen_one_active_tv BEFORE INSERT ON devices
WHEN NEW.revoked=0
BEGIN
 UPDATE devices SET revoked=1 WHERE owner=NEW.owner AND revoked=0;
END;
CREATE UNIQUE INDEX IF NOT EXISTS seslen_one_active_tv_owner ON devices(owner) WHERE revoked=0;
