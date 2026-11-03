# Schema mapping

## Layout

One bucket (default `swingbench`), one scope per benchmark, one collection per Swingbench table.

| Benchmark | Scope | Collections |
|-----------|-------|-------------|
| SOE 2.0 | `soe` | `customers`, `addresses`, `card_details`, `orders`, `order_items`, `inventories`, `product_information`, `product_descriptions`, `warehouses`, `orderentry_metadata`, … |
| TPC-C | `tpcc` | `warehouse`, `district`, `customer`, `history`, `orders`, `new_order`, `order_line`, `item`, `stock`, … |
| Sales History | `sh` | Mirror SH tables |
| TPC-DS | `tpcds` | Mirror TPC-DS like tables |
| TPC-H | `tpch` | Mirror TPC-H like tables |

Exact collection lists mirror the Swingbench table sets for each benchmark (see workload docs under `docs/workloads/`).

## Document shape

- Normalized: one document ≈ one row.
- Field names: snake_case aligned with Oracle column names where practical (SQL++ friendliness).
- Types: numbers/strings/booleans; dates as ISO-8601 strings or epoch as chosen consistently per workload (documented in workload READMEs).

## Document keys

Prefer deterministic keys from natural/primary keys so KV paths work without a query:

| Example | Key pattern |
|---------|-------------|
| SOE customer | `customer::{customer_id}` |
| SOE order | `order::{order_id}` |
| TPC-C warehouse | `warehouse::{w_id}` |
| TPC-C district | `district::{w_id}::{d_id}` |
| TPC-C customer | `customer::{w_id}::{d_id}::{c_id}` |

Composite Oracle PKs become composite key segments.

## Sequences / identity

Oracle `SEQUENCE` objects map to:

- Couchbase **binary counters** (or counter documents) for monotonic IDs used by wizards and transactions, or
- Pre-assigned ID ranges during parallel data generation (wizard threads), matching Swingbench scale generation patterns.

## Indexes

- **Query GSI**: created for predicates/joins used by client SQL++ transactions; not a blind clone of every Oracle index.
- **Primary/KV**: natural keys cover PK lookups—no GSI required for pure KV paths.
- **Analytics**: CBAS secondary indexes where OLAP queries benefit.
- Wizard indexing modes analogous to Swingbench (`none` / `pk-only` / `all`) where applicable; “all” means Couchbase-optimized covering set.

## Constraints

Oracle FK/CHECK constraints are **not** enforced by the engine. Integrity is application-enforced (transactions + wizard validation), same practical expectation as many NoSQL ports of OLTP benchmarks.
