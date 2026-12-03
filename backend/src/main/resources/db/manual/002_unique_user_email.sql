-- Check for existing duplicates first; the result must be empty:
-- SELECT email, COUNT(*) FROM USER_M GROUP BY email HAVING COUNT(*) > 1;
ALTER TABLE USER_M
    ADD CONSTRAINT uk_user_m_email UNIQUE (email);
