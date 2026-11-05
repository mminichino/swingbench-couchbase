# Couchbase Swingbench Port 0.2.0

A from-scratch port of [Swingbench](https://www.dominicgiles.com/swingbench/) to Couchbase Enterprise 8+.

Oracle SQL / JDBC / PL/SQL workloads are reimplemented against Couchbase using SQL++, the Java SDK, KV+CAS, multi-document transactions, and (only when necessary) JavaScript UDFs. Behavior and metrics aim to stay faithful to Swingbench while using Couchbase-native data access.

## Download

```bash
curl -OLs https://github.com/mminichino/swingbench-couchbase/releases/download/v0.2.0/swingbench-couchbase-0.2.0.zip
unzip swingbench-couchbase-0.2.0.zip
cd swingbench-couchbase-0.2.0
bin/charbench -h
```

Requires JDK 21+.

## Scope (CLI)

| Area | Included |
|------|----------|
| Load generator | `charbench` |
| Multi-host control | `coordinator` |
| Schema/data wizards | `oewizard`, `tpccwizard`, `shwizard`, `tpcdswizard`, `tpchwizard` |
| Utilities | `sbutil`, results export (`results2text` / JSON-native equivalents) |
| OLTP workloads | SOE (Order Entry 2.0), TPC-C |
| OLAP workloads | Sales History, TPC-DS Like, TPC-H Like via **co-located CBAS** |
| GUI | **Not included** (`swingbench`, `minibench`) |

## Decision summary

| Topic | Decision |
|-------|----------|
| Target platform | Couchbase Enterprise **8+**, Magma by default when creating buckets |
| Topology | Single bucket, scopes/collections; self-managed style connection; TLS optional; create bucket **or** use existing (Capella-compatible with existing bucket + TLS) |
| OLTP storage | Data Service / Magma |
| OLAP access | **CBAS / Analytics SQL++**, co-located Analytics nodes (same cluster connection; not Capella Columnar standalone) |
| Query API | SQL++ via Java SDK **reactive** interfaces |
| Single-doc writes | KV + CAS/retry |
| Multi-doc writes | Couchbase SDK transactions |
| Durability | Lowest practical (`NONE`) while ensuring the Swingbench operation succeeds |
| Data model | OLTP documents follow the transaction access path. OLAP stays one document per source row. See [docs/differences/README.md](docs/differences/README.md) |
| Defaults | Bucket `swingbench`; scopes `soe`, `tpcc`, `sh`, `tpcds`, `tpch` |
| SOE schema | Version **2.0** |
| Server logic | Prefer **client SQL++**; JS UDFs **only** when logic is not natural in SQL++ |
| Config format | **YAML** |
| Results format | **JSON** (same metric set as Swingbench) |
| Java / SDK | Java **21**, Couchbase Java SDK **3.13.0** |
| Auth | Username/password |
| Out of scope | GUI, Oracle-sharded SOE variants, Capella Columnar-as-separate-product |

## Porting notes (high level)

- **SQL → SQL++** for client-side transactions and reporting queries.
- **PL/SQL → client SQL++** whenever equivalent; UDF only for irreducible procedural logic.
- **Sequences** → Couchbase counters / deterministic document keys (documented per workload).
- **Indexes** → GSI (Query) and Analytics indexes as required; optimized for Couchbase, not 1:1 Oracle index clones.
- **Wizards** → CLI scale/generation with Swingbench defaults where possible.
- **SOE Order Products** reads its 1–24 category browses together. Each browse still takes at most three stocked products, and the last browse supplies the order.

## Documentation map

| Path | Contents |
|------|----------|
| [docs/architecture/README.md](docs/architecture/README.md) | Components, data flow, scope boundaries |
| [docs/connection/README.md](docs/connection/README.md) | Cluster connect, TLS, bucket create vs existing, Magma |
| [docs/schema/README.md](docs/schema/README.md) | Bucket/scope/collection mapping, keys, counters |
| [docs/differences/README.md](docs/differences/README.md) | Oracle tables versus the Couchbase documents used by each workload |
| [docs/workloads/soe/README.md](docs/workloads/soe/README.md) | Order Entry port decisions |
| [docs/workloads/tpcc/README.md](docs/workloads/tpcc/README.md) | TPC-C port decisions |
| [docs/workloads/analytics/README.md](docs/workloads/analytics/README.md) | SH / TPC-DS / TPC-H on CBAS |
| [docs/udf/README.md](docs/udf/README.md) | When UDFs are used (and when not) |
| [docs/cli/README.md](docs/cli/README.md) | CLI tools and YAML/JSON contracts |
| [docs/metrics/README.md](docs/metrics/README.md) | Metrics parity and results JSON |
| [configs/README.md](configs/README.md) | Example workload configs |
| [sql/README.md](sql/README.md) | SQL++ / Analytics DDL & statements |
| [udf/README.md](udf/README.md) | Deployed JS UDF sources (if any) |

## Build

```bash
./gradlew build
make dist          # build/distributions/swingbench-couchbase-0.2.0.zip
make release       # manual tag + GitHub release via JReleaser (needs git + GH token)
make publish       # manual publish to Maven Central
```

A push to `main` creates the GitHub release when `version` in `build.gradle` is a higher `major.minor.patch` than the latest release. That workflow runs `test`, `distZip`, and `jreleaserRelease`. `make release` stays available and does not consult the latest release, so it can retry or cut a release from a machine. `make publish` stays the manual Maven Central path.

## Quick start (CLI)

Args can be passed three ways (task output always streams to the console):

```bash
# 1) Recommended for short flags like -p (Gradle reserves -p as --project-dir)
./bin/charbench -c configs/soe-client.yaml -cs couchbase://localhost -u Administrator -p password -uc 8 -rt 0:1:0

# 2) Gradle --args (short flags inside the quoted string)
./gradlew charbench --args="-c configs/soe-client.yaml -cs couchbase://localhost -u Administrator -p password -uc 8 -rt 0:1:0"

# 3) Gradle task options (long form; use --password not -p)
./gradlew charbench --config=configs/soe-client.yaml --cs=couchbase://localhost --user=Administrator --password=password --uc=8 --rt=0:1:0
```

### Workloads

```bash
# SOE
./bin/oewizard -cs couchbase://localhost -u Administrator -p password -scale 1 -tc 8
./bin/charbench -c configs/soe-client.yaml -cs couchbase://localhost -u Administrator -p password -uc 8 -rt 0:1:0

# TPC-C
./bin/tpccwizard -cs couchbase://localhost -u Administrator -p password -w 1
./bin/charbench -c configs/tpcc.yaml -cs couchbase://localhost -u Administrator -p password -uc 4 -rt 0:1:0

# Sales History (CBAS) — default scale 0.1
./bin/shwizard -cs couchbase://localhost -u Administrator -p password -scale 0.1
./bin/charbench -c configs/sales-history.yaml -cs couchbase://localhost -u Administrator -p password -uc 4 -rt 0:5:0

# TPC-DS Like (CBAS)
./bin/tpcdswizard -cs couchbase://localhost -u Administrator -p password -scale 0.1
./bin/charbench -c configs/tpcds.yaml -cs couchbase://localhost -u Administrator -p password -rt 0:10:0

# TPC-H Like (CBAS) — SF default 0.01
./bin/tpchwizard -cs couchbase://localhost -u Administrator -p password -scale 0.01
./bin/charbench -c configs/tpch.yaml -cs couchbase://localhost -u Administrator -p password -rt 0:10:0

# Validate / coordinator
./bin/sbutil -cs couchbase://localhost -u Administrator -p password --workload soe --rebuild-indexes
./bin/coordinator -c configs/soe-client.yaml --workers 2 -cs couchbase://localhost -u Administrator -p password
```

## Status

Couchbase Swingbench Port CLI is implemented:

- Connection bootstrap (Magma create or existing bucket), scopes/collections
- `charbench` + JSON results with console streaming
- SOE / TPC-C wizards + transactions
- SH / TPC-DS / TPC-H scale data generation + CBAS query sets
- `coordinator`, `sbutil`, and `bin/*` short-flag wrappers
