# PRIV-A-48 — Catch-all exception handling that never logs values

| Field | Value |
|---|---|
| Source | EFVP action A-48 (`docs/compliance/README.md`, `efvp-produit.md` §10, §8.1 "Journaux applicatifs", §8.2); finding FX-7, risk R-02 |
| Severity / gate | Medium / Prod |
| Status | implemented and lead-verified 2026-11-27 (review fixes applied, full gate green), awaiting commit |
| Type | code (API + small web) |
| Size | S/M (about 1 day) |
| Depends on | Phase 1B merged (it edits `GlobalExceptionHandler`, `ApiError` and `ApiException` and adds `details`) |
| Batch | B1 |

## Why
Hard rule "never log PHI" and LRSSS art. 105 al. 2 par. 3°. An unexpected exception today is written by the servlet
container with its message and full stack; JDBC, Hibernate and Jackson messages routinely contain request values
(names, e-mails, NAM digits, link codes). Logs are copied to hosts, log services and support tickets that the EFVP does
not cover, and the EFVP's claim "no health data in our logs" is only "observed, not guaranteed by a test" (appendix A).

## Current state (verified in code)
- `M/Exceptions/GlobalExceptionHandler.java:20-24`: "There is deliberately no catch-all handler."; handlers at `:32-82`
  cover `ApiException`, validation, unreadable body, type mismatch, data integrity, optimistic lock, upload size,
  missing part/parameter only.
- Anything else propagates to the `DispatcherServlet`; Tomcat's `StandardWrapperValve` logs
  `Servlet.service() … threw exception` with message and stack, then Boot's `/error` answers
  `{timestamp,status,error,path}` — not the standard `ApiError` body.
- Exceptions thrown in filters (`StaffContextFilter` → `StaffAccessService.resolve` hits the DB;
  `PublicRateLimitFilter`) never reach `@RestControllerAdvice` at all.
- `R/application.yml:58` already silences `SqlExceptionHelper`; nothing else.
- Authorisation is URL-based (`SecurityConfig` + `AccessPolicy`), so controllers do not throw
  `AccessDeniedException` today; a catch-all must still not swallow one if it ever does.

## Change
1. `GlobalExceptionHandler`: add `@ExceptionHandler(Exception.class) handleUnexpected(Exception ex, HttpServletRequest req, HttpServletResponse res)`:
   - `AccessDeniedException`, `AuthenticationException` → rethrow (Spring Security's handlers answer).
   - `ex instanceof ErrorResponse er` (`NoResourceFoundException`, `HttpRequestMethodNotSupportedException`,
     `HttpMediaTypeNotSupportedException`, `ResponseStatusException`, …) → its status, keeping `er.getHeaders()`
     (e.g. `Allow` on 405), body `ApiError` with code `NOT_FOUND` "Not found" (404), `METHOD_NOT_ALLOWED` "Method not
     allowed" (405), `UNSUPPORTED_MEDIA_TYPE` (415, existing code), `NOT_ACCEPTABLE` "Not acceptable" (406), else
     `ERROR` "Request failed"; no log above DEBUG.
   - client aborts (`org.apache.catalina.connector.ClientAbortException`, `AsyncRequestNotUsableException`) → DEBUG
     line with the class name, return `null`.
   - otherwise: `ref` = 8 random hex characters; **one** line
     `log.error("Unhandled {} ref={} {} {} causes={} at={}", ex.getClass().getName(), ref, req.getMethod(), pattern, causeClasses, firstAppFrame)`
     where `pattern` = request attribute `HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE` (e.g.
     `/api/public/q/{code}`, never `getRequestURI()`), `causeClasses` = up to 5 cause class names, `firstAppFrame` =
     the first stack element in `com.aftercare` as `Class.method:line`. Never `getMessage()`, never the throwable as
     the last logger argument. Response 500 `ApiError(500, "INTERNAL_ERROR", "Unexpected error", …)` with
     `details.reference = ref` (1B's `details` member), `Cache-Control: no-store`; if the response is already committed
     (streamed download), log and return `null`.
   - Replace the class comment.
2. `M/config/UnhandledExceptionFilter extends OncePerRequestFilter`, registered by a `FilterRegistrationBean` at
   `Ordered.HIGHEST_PRECEDENCE` (before `springSecurityFilterChain`): catches `Exception` around the chain (lets
   `Error`s propagate), writes the same single log line (pattern: `/api/public/q/{code}` for that prefix, otherwise
   the first two path segments + `/…`) and the same 500 body if not committed.
3. `R/application.yml`: pin `server.error.include-message: never`, `include-stacktrace: never`,
   `include-binding-errors: never`, `include-exception: false`.
4. Web `W/app/i18n/api-errors.ts`: codes `INTERNAL_ERROR`, `METHOD_NOT_ALLOWED`, `NOT_ACCEPTABLE` with
   `error.code.*` keys — fr « Erreur inattendue. Réessayez; si le problème persiste, donnez la référence {ref} au
   soutien. » / en "Unexpected error. Try again; if it persists, give reference {ref} to support." (`ref` from
   `details.reference`; without it the sentence ends after « Réessayez. » / "Try again."); « Opération non permise. » /
   "Operation not allowed."; « Format de réponse non pris en charge. » / "Response format not supported.".
5. `T/support/LoggingHygieneTests`: source scan of `src/main/java` that fails on a logger call whose last argument is
   an exception variable (`log\.(error|warn|info)\(.*,\s*(e|ex|exception|t)\)\s*;`) and on `getMessage()` inside a
   logger call, with file:line in the failure.

## Acceptance tests
1. `T/Exceptions/UnexpectedErrorTests` (standalone `MockMvc` with test-only `T/support/BoomController` and
   `setControllerAdvice(new GlobalExceptionHandler())`, `OutputCaptureExtension`): a thrown
   `IllegalStateException("ZZ-MARKER TREM68541212 zz@example.com")` → 500, `error = INTERNAL_ERROR`,
   `details.reference` 8 hex chars, body without the marker; captured output contains `IllegalStateException` and
   the same `ref=` and does **not** contain `ZZ-MARKER`, `TREM68541212` or `zz@example.com`.
2. The marker only in a nested cause → same assertions; `causes=` lists the cause class.
3. Mapping `/boom/q/{code}` called with `dev-marie-checkin-code-00000000000000000000` → the log has `{code}`, not the code.
4. Unknown path → 404 `NOT_FOUND` `ApiError`; wrong method → 405 with `Allow`; no ERROR line.
5. A controller throwing `AccessDeniedException` → not a 500 (rethrown).
6. Filter: a `MockFilterChain` whose filter throws `RuntimeException("ZZ-MARKER")` wrapped by
   `UnhandledExceptionFilter` → 500 body, log without the marker; a committed response is not rewritten.
7. `LoggingHygieneTests` green on the tree; a temp source with `log.error("x", e);` is reported (scanner tested on a
   `@TempDir`).
8. Existing `GlobalExceptionHandler` users and 1B's `ApiErrorDetailsTests` stay green; full `mvn test` green.
9. Karma `api-errors.spec.ts`: `INTERNAL_ERROR` with and without `details.reference` in fr and en.

## Files likely touched
`M/Exceptions/GlobalExceptionHandler.java`, `M/config/UnhandledExceptionFilter.java` (new),
`M/config/ErrorHandlingConfig.java` (new, registration), `R/application.yml`, `T/Exceptions/UnexpectedErrorTests.java`,
`T/support/BoomController.java`, `T/support/LoggingHygieneTests.java` (new); web `W/app/i18n/api-errors.ts` (+ spec),
core dictionaries.
**1B overlap: yes** — `GlobalExceptionHandler.java`, `ApiError.java` (P1B-BE-0), `R/application.yml` (P1B-BE-A);
web `api-errors.ts`, core dictionaries (P1B-FE-0). Build after the 1B merge.

## Out of scope / open questions
- Log shipping, retention and access of production logs: ops (A-08 runbook, A-27 alerting).
- A correlation id on every request (MDC) is a nice later addition; not required here.

## Lead review fixes (2026-11-27)
- N3: `ServerErrorPinsTests` binds `ServerProperties` from the MAIN application.yml (the test yml shadows it) and asserts
  `include-message`, `include-stacktrace`, `include-binding-errors` = never and `include-exception` = false.
