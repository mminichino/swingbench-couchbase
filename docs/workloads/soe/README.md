# Order Entry (SOE) port

## Scope

- Schema version **2.0** (Swingbench default in current wizards).
- Client-side transaction set matching `SOE_Client_Side` style workloads.
- Server-side PL/SQL package path is **not** reproduced as a UDF package by default; logic is expressed as **client SQL++ / KV / transactions**. UDFs only if a specific operation cannot be expressed naturally (see [../../udf/README.md](../../udf/README.md)).
- Oracle-sharded SOE variants: **out of scope**.

## Layout in this repo

| Area | Location |
|------|----------|
| Collections / GSI | scope `soe`; indexes via wizard |
| Workload config | `configs/soe-client.yaml` |
| Transactions | `benchmarks.soe` |
| Wizard | CLI `oewizard` |

## Transactions (weighted mix)

Aligned with Swingbench SOE client config:

| Id | Short | Notes |
|----|-------|-------|
| Customer Registration | NCR | Multi-doc → SDK transaction |
| Update Customer Details | UCD | KV+CAS and/or SQL++ |
| Browse Products | BP | SQL++ / KV reads |
| Order Products | OP | Multi-doc → SDK transaction |
| Process Orders | PO | Multi-doc → SDK transaction |
| Browse Orders | BO | SQL++ + conditional updates |
| Sales Rep Query | SQ | SQL++ (often disabled by default weight) |
| Warehouse Query | WQ | SQL++ |
| Warehouse Activity Query | WA | SQL++ |

## Consistency rules

- Inventory decrement and order insert succeed or fail together via **SDK transaction**.
- Single-customer profile updates use **KV + CAS/retry**.
- Durability `NONE` unless a run config overrides.

## Wizard

`oewizard` CLI:

- Scale factor and thread count defaults aligned with Swingbench `oewizard` where possible.
- Magma bucket when creating.
- Data generation → indexes → validation (`sbutil`-compatible checks).
