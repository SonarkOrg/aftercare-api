# Access logs must not contain patient link codes (PRIV-A-06)

A patient link is `/q/{code}` in the browser and `/api/public/q/{code}` on the API. The code is a 43-character
base64url bearer secret: whoever can read it can open the questionnaire and the message thread until the link is
revoked or expires. A web server or proxy log that records the request path therefore stores a working credential.
Rule: **no log written by us, the reverse proxy, a CDN or a load balancer may contain the path of a `/q/` request.**
(To be folded into the A-08 deployment baseline.)

## What the API does

- The API never logs a code or a request path under `/api/public/q/` (`LoggingHygieneTests`).
- Tomcat's access log is **off by default**. `AccessLogStartupCheck` warns once at startup when
  `server.tomcat.accesslog.enabled=true` and the pattern contains `%r`, `%U`, `%q` (or is empty, `common` or
  `combined`, which contain `%r`). In `dev`, `qa`, `staging` and `prod` it refuses to start in that case unless
  `aftercare.security.allow-path-access-log=true` (say so only when the file is redacted as below). `local` and `test`
  only warn.
- Staff can kill a leaked link at once, without sending a new one: `POST /api/follow-ups/{id}/access-code/revoke`,
  `POST /api/appointments/{id}/access-code/revoke`, `POST /api/patients/{id}/access-links/revoke` (all links of the
  patient). A revoked code answers the same 404 as an unknown one.

## nginx

Do not log `$request`, `$request_uri`, `$uri` or `$http_referer` directly. Log a redacted variable:

```nginx
# http { ... }
map $request_uri $log_uri {
    ~^/(?:api/public/)?q/[A-Za-z0-9_-]{43}(?<rest>[/?].*)?$   "/q/[redacted]$rest";
    default                                                    $request_uri;
}
log_format redacted '$remote_addr - [$time_local] "$request_method $log_uri $server_protocol" '
                    '$status $body_bytes_sent';
access_log /var/log/nginx/access.log redacted;
error_log  /var/log/nginx/error.log warn;   # the error log can also quote the request line: keep it at warn or above
```

Query strings after the code are kept (`/q/[redacted]?tab=messages`); the app puts nothing sensitive there.

## CDN / load balancer

- CloudFront: turn off standard logging of the URI, or use real-time logs with a field list that has no `cs-uri-stem`
  and no `cs-uri-query`.
- AWS ALB / other: disable access logs for the public listener, or ship them through a filter that applies the
  expression below before they are stored.
- Any other proxy (Caddy, HAProxy, Traefik, WAF): same rule, same expression.

## Check

The expression that rewrites a path (use it in a log shipper or to scrub an existing file):
`s#/(api/public/)?q/[A-Za-z0-9_-]{43}#/q/[redacted]#g`

Test it on a sample line (prints `/q/[redacted]` twice, then the leak check prints nothing):

```sh
code=$(head -c 32 /dev/urandom | base64 | tr '+/' '-_' | tr -d '=\n')
printf '%s\n' \
  "1.2.3.4 - [27/Nov/2026:10:00:00 -0500] \"GET /q/$code?tab=messages HTTP/1.1\" 200 512" \
  "1.2.3.4 - [27/Nov/2026:10:00:01 -0500] \"GET /api/public/q/$code/messages HTTP/1.1\" 200 99" > /tmp/sample.log
sed -E 's#/(api/public/)?q/[A-Za-z0-9_-]{43}#/q/[redacted]#g' /tmp/sample.log | grep -o '/q/\[redacted\]'
sed -E 's#/(api/public/)?q/[A-Za-z0-9_-]{43}#/q/[redacted]#g' /tmp/sample.log | grep -E '/q/[A-Za-z0-9_-]{43}'   # must print nothing
```

On the real log, the acceptance check is: `grep -E '/q/[A-Za-z0-9_-]{43}' <log>` must print nothing.
A log that already contains codes must be rotated away and destroyed; revoke the links it names if there is doubt.
