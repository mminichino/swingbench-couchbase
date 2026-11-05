# Architecture

## Goals

- Remain behaviorally faithful to Swingbench OLTP/OLAP scenarios on Couchbase.
- Prefer Couchbase-native access paths (KV, SQL++, CBAS) over emulating Oracle internals.
- Keep durability minimal (`NONE`) without sacrificing operation success semantics.
- Ship CLI parity first; GUI later.

## Component map

```mermaid
flowchart TB
  subgraph clients [CLI clients]
    charbench[charbench]
    coordinator[coordinator]
    wizards[oewizard / tpccwizard / shwizard / tpcdswizard / tpchwizard]
    sbutil[sbutil]
  end

  subgraph framework [Framework]
    runner[Load runner and metrics]
    txapi[Transaction API]
    cfg[YAML config]
    results[JSON results]
  end

  subgraph couchbase [Couchbase EE 8 plus]
    kv[Data Service Magma]
    query[Query Service SQL plus plus]
    cbas[Analytics CBAS]
  end

  charbench --> runner
  coordinator --> charbench
  wizards --> kv
  wizards --> query
  wizards --> cbas
  sbutil --> kv
  sbutil --> query
  runner --> txapi
  txapi --> kv
  txapi --> query
  runner --> cbas
  runner --> cfg
  runner --> results
```

## Access path rules

| Operation type | Mechanism |
|----------------|-----------|
| PK / known-key read-write | KV (+ CAS/retry) |
| Ad hoc / secondary predicates / joins | Query SQL++ (reactive result consumption) |
| Multi-collection atomic unit of work | SDK transactions |
| OLAP / complex analytic SQL | CBAS Analytics SQL++ on co-located Analytics nodes |
| Irreducible procedural server logic | JS UDF (rare; see [../udf/README.md](../udf/README.md)) |

## Framework responsibilities

Reimplemented (not copied) from Swingbench harness concepts:

- Weighted transaction scheduling, think time, user/session workers
- Connection/cluster lifecycle and pooling analogs via SDK
- Per-transaction latency histograms / percentiles, TPS/TPM, error counts
- Coordinator fan-out for multi-host runs
- Wizard pipeline: create scope/collections, then indexes when a workload still has SQL++ predicates, then load data, then validate

## Explicit non-goals

- Swing / JavaFX GUI (`swingbench`, `minibench`)
- Oracle sharding SOE variants
- Standalone Capella Columnar product integration
- Bit-for-bit Oracle SQL or PL/SQL reuse
