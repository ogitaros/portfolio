# GitHub Actions の運用方針

## Pull request の検証

- Pull request では、フロントエンドとバックエンドの検証だけを実行します。AWSの認証情報は検証ジョブに渡しません。両workflowはすべてのPull requestで実行し、必須チェックとして設定できるようにします。
- mainブランチのルールで直接pushを制限し、次のチェックを必須にしてください。
  - `Backend CI/CD / ビルドとユニットテスト`
  - `Frontend CI/CD / ビルド検証`
- バックエンドのCIは、MySQLを必要とする `BackendApplicationTests` を除き、`*Test` に一致するユニットテストを実行します。データベースを使う統合テストを追加するときは、専用のテスト用データベースを用意してください。

## デプロイ設定

- mainへのpushでは、検証が成功した場合にだけデプロイジョブへ進みます。手動実行もmainブランチに限定します。
- 誤デプロイを防ぐため、リポジトリ変数 `AWS_DEPLOY_ENABLED` が `true` の場合だけデプロイします。この変数はGitHubの「Settings」→「Secrets and variables」→「Actions」→「Variables」で、保護設定を済ませた後に登録してください。未登録ならデプロイは停止します。
- デプロイジョブは `production` 環境を使います。GitHubの「Settings」→「Environments」で同名の環境を作り、デプロイ可能ブランチをmainに制限し、必須レビュアーを設定してください。レビュアーを設定しない場合、手動承認は有効になりません。
- `AWS_ACCESS_KEY_ID` と `AWS_SECRET_ACCESS_KEY` は `production` 環境のシークレットとして登録してください。リポジトリレベルに同名シークレットがある場合は削除し、AWS権限をElastic Beanstalkの対象アプリと環境に必要な範囲へ制限したうえで、定期的にローテーションしてください。

## Actionの固定

第三者が提供するActionは、タグではなく40文字のコミットSHAで固定します。コメントのバージョン表記と公式リリース・変更履歴を確認してからSHAを更新してください。固定済みActionも定期的に更新します。

## AWS認証の今後

現在の設定では、AWS側のIAMロールとGitHub OIDC信頼ポリシーをこのリポジトリだけで設定できないため、長期アクセスキーを環境シークレットに隔離する方式です。AWSアカウントでOIDCプロバイダーと対象リソースに限定したIAMロールを設定できる段階で、アクセスキーを削除してOIDCへ移行します。無料ホスティング先へ移行した後は、AWS向けデプロイworkflowと関連シークレットも削除してください。
