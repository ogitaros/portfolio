# データベースのマイグレーション

refresh-tokenセッションを保存するバックエンドをデプロイする前に、設定済みのMySQLデータベースで
`src/main/resources/db/manual/001_create_auth_refresh_session.sql` を実行してください。
`spring.jpa.hibernate.ddl-auto=validate` の設定により、このテーブルはアプリケーション起動時に自動作成されません。

SQLを適用する前に、データベースをバックアップしてください。このマイグレーションはテーブルを追加するもので、既存のユーザー情報やパスワード行は変更しません。
既存のJWTにはトークン用途を示すclaimがないため、更新後のAPIでは受け付けられません。デプロイ後、利用者は再ログインする必要があります。
