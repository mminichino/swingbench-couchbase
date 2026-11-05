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
| Customer Registration | NCR | One customer document insert (address and card embedded) |
| Update Customer Details | UCD | Name lookup, then KV+CAS on the customer document |
| Browse Products | BP | KV get by product id |
| Order Products | OP | 1–24 category browses issued together. Each browse reads at most three stocked products; the last browse supplies the order. Then an SDK transaction for the order document and inventory |
| Process Orders | PO | KV+CAS on one open order in the loaded id range |
| Browse Orders | BO | Orders-by-customer lookup, then KV+CAS on the order document |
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
- Collections, then secondary indexes, then data load, then validation (`sbutil`-compatible checks).
- Document layout: [differences](../../differences/README.md).
