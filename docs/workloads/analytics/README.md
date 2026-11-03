# Analytics workloads (CBAS)

## Workloads

| Benchmark | Scope | Wizard | Notes |
|-----------|-------|--------|-------|
| Sales History | `sh` | `shwizard` | Read-heavy analytic queries |
| TPC-DS Like | `tpcds` | `tpcdswizard` | Complex analytic + limited transactional pieces as in Swingbench |
| TPC-H Like | `tpch` | `tpchwizard` | Moderate-complexity analytic queries |

## Why CBAS

These scenarios target **Analytics SQL++** on **co-located** CBAS nodes (same cluster as Data/Query). This port does **not** integrate the standalone Capella Columnar offering.

## Data path

1. Wizard loads operational collections (Data Service / Magma).
2. Analytics datasets/shadows are created on those collections (local link).
3. `charbench` executes analytic statements against the Analytics endpoint exposed by the same cluster connection.

## Query porting

- Oracle SH / TPC-DS / TPC-H SQL → Analytics SQL++ dialect.
- Prefer CBAS features (windowing, joins, grouping) over pulling large scans through Query Service.
- Create Analytics indexes where they measurably help.

## Scale generation (implemented)

| Wizard | Default scale | What it loads |
|--------|---------------|---------------|
| `shwizard` | `0.1` | channels, countries, times (2020–2023), products, customers, promotions, sales + CBAS datasets |
| `tpcdswizard` | `0.1` | date/time dims, item, customer*, store, promotion, store_sales/returns, catalog/web sales sample, inventory + CBAS datasets |
| `tpchwizard` | `0.01` (SF) | nation/region/part/supplier/partsupp/customer/orders/lineitem + CBAS datasets |

## Query sets (implemented)

- **SH:** full Swingbench SH transaction set under `benchmarks.sh.ShQueries$*` (rollup/cube/moving average/period comparisons/top-n/lookup)
- **TPC-DS:** `AnalyticsStatementRunner` + `statements/tpcds_statements.xml` (serial_stepped)
- **TPC-H:** `AnalyticsStatementRunner` + `statements/tpch_queries.xml` (serial_once)

## Metrics

Same harness metrics as OLTP (latency, completion, errors). Throughput characteristics differ (fewer, heavier queries); configs mirror Swingbench think-time and user defaults where applicable.
