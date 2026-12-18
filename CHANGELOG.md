# Version history

Install the newest version from Maven Central:

```kotlin
implementation("io.github.farimarwat:saferequest:1.1.0")
```

## 1.1.0 (18 December 2026)

New features:

- **Downloads to a file**: big files stream straight to disk, with resume, progress, an optional
  SHA-256 check and CDN redirects (`allowDownloadRedirects`).
- **Big uploads**: files stream from disk with 64 KB of memory at any size, up to 1 TB
  (`maxRequestBytes`).
- **Timeout per request**: any request can set its own `timeout`.
- **Token refresh**: `onUnauthorized { }` gets a new login token after a 401 and sends the request
  again (`tokenRefresh = false` turns it off for one request, such as the login itself).
- **Retry**: `retry { }` sends a request again after network errors and 429/503 answers, and
  follows `Retry-After`. POST and PATCH are never sent twice.
- **Redirects**: `followRedirects()` follows 301/302/307/308 to the hosts you allow, and runs all
  security and certificate checks again on the new host.
- **HTTP/2** (opt-in, `http2 = true`): all requests share one connection.

Also:

- Supports Android 15+ phones with 16 KB memory pages (required by Google Play).
- Fixed: a long host name (over 55 characters) in a redirect or download rule was refused.
- `THIRD_PARTY_NOTICES.md` now includes nghttp2 (used for HTTP/2).

## 1.0.0 (23 November 2026)

First release.

- Native C++ HTTPS (BoringSSL) for GET, POST, PUT, PATCH, DELETE, forms and file uploads.
- Device and app checks before every request: Frida and other hooking tools, Xposed and LSPosed,
  debuggers, re-signed or changed apps, root (and optionally emulators).
- Blocks interception proxies and fake or user-installed certificates; optional certificate pinning.
- Three protection levels: LOW, MEDIUM and HIGH.
