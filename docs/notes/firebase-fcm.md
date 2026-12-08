# Firebase Cloud Messaging

Firebase project ID: privacy-messenger-d06e4.
Plan: Spark.

Registered Android applications:
- `com.iamasaw.privacy.local`
- `com.iamasaw.privacy.dev`
- `com.iamasaw.privacy.demo`

Firebase provides FCM only. Supabase remains the authentication and message backend.

The three flavor-specific `google-services.json` files are committed so a checkout can build all variants. They contain non-secret client configuration, including project identifiers and a client API key.
