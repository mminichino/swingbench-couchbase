# JavaScript UDFs

## Policy

**Prefer client-side SQL++ / KV / SDK transactions** over server-side procedural code.

Oracle Swingbench PL/SQL (e.g. `ORDERENTRY` package) exists mainly to reduce network round-trips by bundling statements. On Couchbase that goal is met by:

1. Multi-statement SDK transactions from the client, and/or
2. Richer single SQL++ statements, and/or
3. KV batching where appropriate.

**Use a JS UDF only when** transaction or helper logic is not natural in SQL++ (for example, non-declarative branching that would otherwise force many brittle client round-trips *and* cannot be expressed cleanly as an SDK transaction script).

## Non-goals

- Do not port the entire `soedgpackage2` PL/SQL package as UDFs by default.
- Do not use UDFs to fake Oracle transactional semantics; multi-doc atomicity stays with the **Java SDK transactions API**.

## Runtime

- Language: JavaScript UDFs on Query Service (Enterprise 8+).
- Deployment: wizard/`sbutil` installs only the UDF set required by enabled workloads.
- Sources live under [`../../udf/`](../../udf/) with a local README listing each function and why it exists.

## Review bar for adding a UDF

Before adding one, document in the UDF’s README entry:

1. Which Swingbench PL/SQL/Java behavior it replaces
2. Why SQL++ + client transaction is insufficient
3. Inputs/outputs and idempotency/retry expectations
