# Schema mapping

## Layout

One bucket (default `swingbench`), one scope per benchmark. OLTP collections follow the transaction access path. OLAP collections stay one document per source row. The table-by-table comparison is in [differences](../differences/README.md).

| Benchmark | Scope | Collections |
|-----------|-------|-------------|
| SOE 2.0 | `soe` | `customers` (addresses and cards embedded), `orders` (line items embedded), `inventories`, `product_information`, `product_descriptions`, `categories`, `warehouses`, `logon`, `orderentry_metadata`, `counters` |
| TPC-C | `tpcc` | `warehouse`, `district`, `customer`, `customer_by_name`, `history`, `orders` (lines embedded), `new_order` (one head document per district), `item`, `stock`, `metadata` |
| Sales History | `sh` | One collection per SH table |
| TPC-DS | `tpcds` | One collection per TPC-DS-like table |
| TPC-H | `tpch` | One collection per TPC-H-like table |

## Document shape

- OLTP: embed data that a transaction reads and writes together. Keep a separate document when many transactions update the same row, or when the child set is unbounded.
- OLAP: one document per source row so analytics statements return the same rows.
- Field names: snake_case aligned with Oracle column names where practical.
- Types: numbers/strings/booleans; dates as ISO-8601 strings.

## Document keys

Prefer deterministic keys from natural/primary keys so KV paths work without a query:

| Example | Key pattern |
|---------|-------------|
| SOE customer | `customer::{customer_id}` |
| SOE order | `order::{order_id}` |
| SOE inventory | `inventory::{product_id}::{warehouse_id}` |
| SOE category | `category::{category_id}` |
| TPC-C warehouse | `wh::{w_id}` |
| TPC-C district | `d::{w_id}::{d_id}` |
| TPC-C customer | `c::{w_id}::{d_id}::{c_id}` |
| TPC-C order | `o::{w_id}::{d_id}::{o_id}` |
| TPC-C new-order head | `noh::{w_id}::{d_id}` |

Composite Oracle PKs become composite key segments.

## Sequences / identity

Oracle `SEQUENCE` objects map to:

- Sharded counter documents for SOE customer, address, card, and order ids. Loaded ids stay dense. Ids created during a run start after the loaded maximum.
- Client-generated ids for SOE logons written by a transaction and for TPC-C history rows.
- Pre-assigned id ranges during data generation.

## Indexes

- **Query GSI**: created for predicates/joins used by client SQL++ transactions; not a blind clone of every Oracle index.
- **Primary/KV**: natural keys cover PK lookups—no GSI required for pure KV paths.
- **Analytics**: CBAS secondary indexes where OLAP queries benefit.
- Wizard indexing modes analogous to Swingbench (`none` / `pk-only` / `all`) where applicable; “all” means Couchbase-optimized covering set.

## Constraints

Oracle FK/CHECK constraints are **not** enforced by the engine. Integrity is application-enforced (transactions + wizard validation), same practical expectation as many NoSQL ports of OLTP benchmarks.
