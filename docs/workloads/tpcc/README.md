# TPC-C port

## Scope

- Classic TPC-C–like Swingbench workload (`configs/tpcc.yaml`, `benchmarks.tpcc`).
- Data Service / Magma; Query for non-KV predicates as needed.
- Normalized collections under scope `tpcc`.

## Transactions

| Id | Short | Access pattern |
|----|-------|----------------|
| New Order | NO | SDK transaction (multi-doc) |
| Payment | PY | SDK transaction |
| Order Status | OS | SQL++ / KV reads |
| Delivery | DL | SDK transaction |
| Stock Level | SL | SQL++ |

(Short names follow Swingbench conventions; Delivery is distinct from Order Status.)

## Keys and hot docs

Warehouse/district/stock rows are contention hotspots—CAS/transaction retry behavior must preserve success semantics under concurrency, matching Swingbench’s transactional expectations rather than silent lost updates.

## Wizard

`tpccwizard` CLI: warehouse scale and generation with Swingbench-compatible defaults.
