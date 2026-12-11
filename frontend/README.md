# CreatorFlow frontend

## Run locally

1. Start the CreatorFlow backend (by default, `http://localhost:8080`).
2. From this directory, install dependencies and start Vite:

   ```powershell
   npm install
   npm run dev
   ```

3. Open the local URL printed by Vite. The development server proxies `/api`
   requests to `APP_BACKEND_URL`; it defaults to `http://localhost:8080`.
   Set `APP_BACKEND_URL` in `.env` when the backend runs elsewhere.

The app uses the backend's session cookie and CSRF flow. Do not configure a
browser token or expose backend secrets in frontend environment variables.

## Validation

```powershell
npm run lint
npm run build
```

## Backend capabilities reflected in the UI

Authentication, Instagram account status/verification/OAuth, dashboard summary,
paginated delivery history, and automation-rule CRUD use the existing backend
endpoints. Automation rules support one keyword (`EXACT` or `CONTAINS`), an
optional numeric media ID, one private reply message, an active flag, and
priority.

Story and direct-message triggers, Any Word matching, public reply rotation,
link-button persistence, and an Instagram media-list endpoint are not available
in the current backend. The builder identifies these as unsupported and blocks
saving incompatible configurations. The Content picker remains visibly labeled
as sample content.
