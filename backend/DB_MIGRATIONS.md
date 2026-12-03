# Database migrations

Before deploying a backend version that stores refresh-token sessions, apply
`src/main/resources/db/manual/001_create_auth_refresh_session.sql` to the
configured MySQL database. The application uses `spring.jpa.hibernate.ddl-auto=validate`
and will not create this table automatically.

Back up the database before applying the script. The migration is additive and
does not change existing user or password rows. Existing JWTs do not include a
token-purpose claim and are rejected by the updated API; users will need to sign
in again after deployment.
