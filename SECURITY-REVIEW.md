# Security Review Findings

Scope: SQL injection and direct API endpoint calls that bypass the application's
login or staff-authorization gates in `backend/ReviewApp.java`.

No SQL injection issues were identified in the reviewed paths.

| # | Severity | Lines | Vulnerability | Confidence |
|---|----------|-------|---------------|------------|
| 1 | HIGH | 632-716 | Account-information, account-change, and account-deletion handlers use a caller-supplied account ID without authenticating the caller or checking that the caller owns the account. A caller who can reach the localhost listener and knows or guesses an account ID can access account information, change account details, or delete the account. | 9/10 |
| 2 | MEDIUM | 602-616, 736-780 | Review API handlers accept a caller-supplied account ID without verifying the caller is logged in as that account. A caller who can reach the listener can submit a review as another user, retrieve that user's review history, or delete their reviews. | 9/10 |
| 3 | MEDIUM | 913-1055 | Menu-item and menu-listing mutation handlers do not verify authentication or staff authorization. A caller who can reach the listener can add, edit, or delete menu data; deletion can also remove associated reviews. | 9/10 |

These endpoint checks validate the HTTP path and method but do not establish the
caller's identity or authorization.
