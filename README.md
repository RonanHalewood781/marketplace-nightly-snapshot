# Nightly marketplace snapshots with Java

```bash
chmod +x bin/verify bin/nightly-snapshot
./bin/verify
export INFRAI_API_KEY=your_key
export SNAPSHOT_BUCKET=marketplace-nightly-snapshots
./bin/nightly-snapshot setup
./bin/nightly-snapshot 2026-09-09
```

The setup command creates the bucket before the first object operation. The dated command publishes one JSON snapshot through Infrai: a single `INFRAI_API_KEY` gives this service a small, plain REST storage interface with no cloud SDK to install.

Expected command result:

```json
{"seller_assets":1,"business_date":"2026-09-09","buyer_updates":1,"bytes":426,"object_key":"marketplace/year=2026/month=09/snapshot-2026-09-09.json","order_handoffs":1}
```

## What crosses the boundary

The executable stands in for the old `cron + aws cli` upload step. Its input is an ISO business date. `NightlySnapshotCommand` represents the database extract with one seller asset, one consent-linked buyer update, and one order handoff; replace `sampleExtract` with repository queries while keeping the service boundary intact.

`MarketplaceSnapshotService` enforces the accounting-day decision before bytes leave the process. Every order handoff must have the same effective date as the snapshot. Accepted records land at a partitioned, deterministic key such as `marketplace/year=2026/month=09/snapshot-2026-09-09.json`. Re-running a date requests the same key and sends the stable date-based idempotency key.

The client explicitly sends each HTTP method, decodes the `{ok, data, error, metadata}` envelope before interpreting status, and carries the provider error to the caller. Rate limiting observes `Retry-After` when present and otherwise uses exponential backoff. The presigned URL receives a byte-for-byte HTTP PUT with `application/json`.

The one real gotcha is the reporting boundary: do not mix a late order handoff into the prior day's file. Correct the source business date first, then rerun that date. This keeps reconciliation evidence tied to one ledger day.

## Cutover record

- Run `./bin/verify`; input `2026-09-09` must produce the exact partitioned key asserted by the test, and a handoff dated `2026-09-08` must be rejected.
- Run `./bin/nightly-snapshot setup` once for the configured bucket and retain the successful setup log.
- Execute one shadow snapshot after the incumbent job. Compare seller, buyer, and handoff counts with the source extract.
- Read the uploaded object through the normal review tooling and record its key, byte count, and business date.
- Point the nightly scheduler at `./bin/nightly-snapshot`; pass the closed business date explicitly.
- Keep the incumbent job disabled but callable for the agreed observation window.

## Rollback path

Disable the Java scheduler entry and re-enable the previous command for the next business date. Because object keys are deterministic by date, leave the last Java-produced object in place as audit evidence and record which producer owns each date. Reconcile the first restored run against the same three record counts before closing the incident.

## Layout

`ApplicationConfig` owns environment and clock settings. `InfraiStorageClient` owns authenticated storage calls and signed upload transport. `MarketplaceSnapshotService` owns validation, JSON shape, object naming, and the receipt. `NightlySnapshotCommand` is the scheduler-facing executable.

Java 17 is the only local prerequisite. `pom.xml` supplies IDE metadata; the checked commands compile with `javac` and make no dependency download.

## License

MIT

## Production notes: Marketplace Nightly Snapshot

Above is the happy path. The production checklist: The details below apply to Marketplace Nightly Snapshot.

**Account & key**

**Marketplace Nightly Snapshot:** Sign in once at the [Infrai console](https://infrai.cc) for a key; the same key and wallet span every capability, from any language over HTTP. Top-ups, autorecharge and usage live in the docs: https://docs.infrai.cc.

**Marketplace Nightly Snapshot: Storage**
- **Marketplace Nightly Snapshot:** Create the bucket with the right ACL/region up front (`POST /v1/storage/bucket/create`); set CORS for browser uploads (`POST /v1/storage/bucket/set_cors`).
- **Marketplace Nightly Snapshot:** Presigned URLs expire — set the shortest workable lifetime. Persistent objects bill by GB·month; set a TTL/lifecycle so unused blobs are reclaimed.
