# Connection and cluster setup

## Connection style

Self-managed style connection parameters in YAML:

- `connectionString` — e.g. `couchbases://node1,node2` or `couchbase://localhost`
- `username` / `password`
- `tls` — optional; implied by `couchbases://`, or explicit trust/cert settings
- `bucket` — target bucket name (default `swingbench`)
- `createBucketIfMissing` — when true, attempt bucket create (requires management privileges)
- `storageBackend` — default `magma` when creating buckets

Using an **existing** bucket (typical Capella path): set `createBucketIfMissing: false`, enable TLS, point at the Capella connection string.

## Services assumed

| Workload class | Required services |
|----------------|-------------------|
| SOE, TPC-C | Data, Query, Index |
| SH, TPC-DS, TPC-H | Data, Query, Index, **Analytics (CBAS)** |

Analytics uses the **same cluster connection** (co-located CBAS). No separate Columnar endpoint.

## Bucket create vs existing

When creating:

1. Create bucket with Magma storage backend.
2. Create scopes (`soe`, `tpcc`, `sh`, `tpcds`, `tpch` as needed).
3. Create collections per table.
4. Ensure Query and Analytics can see the collections (datasets/links as required for CBAS).

When using existing:

1. Validate bucket/scopes/collections (or create missing scopes/collections if permitted).
2. Do not alter bucket storage backend.

## Durability and consistency

- Default durability: **NONE** (eventual persistence/replication acknowledgements).
- Operation success is defined by SDK/operation outcome and Swingbench transaction success rules (including CAS retry and transaction commit), not by majority durability.
- Reads after writes within a successful SDK transaction see transactional consistency for that unit of work; cross-transaction visibility follows Couchbase defaults.

## Auth

Auth is username/password (RBAC). Roles needed depend on create vs use-existing (bucket admin vs data writer + query + analytics reader/writer as appropriate).
