# TPC-C port

## Scope

- Classic TPC-C–like Swingbench workload (`configs/tpcc.yaml`, `benchmarks.tpcc`).
- Data Service / Magma. Transactions use key-value access under scope `tpcc`.
- Order lines are embedded on the order. The new-order collection holds one head document per district. See [differences](../../differences/README.md).

## Transactions

| Id | Short | Access pattern |
|----|-------|----------------|
| New Order | NO | SDK transaction: district next-id, stock, order document with lines |
| Payment | PY | KV last-name directory, then SDK transaction on warehouse, district, customer, and history |
| Order Status | OS | KV reads of the customer and that customer's latest order |
| Delivery | DL | SDK transaction from the district new-order head through the order and customer |
| Stock Level | SL | KV reads of the last 20 orders and their stock documents |

(Short names follow Swingbench conventions; Delivery is distinct from Order Status.)

## Keys and hot docs

Warehouse/district/stock rows are contention hotspots—CAS/transaction retry behavior must preserve success semantics under concurrency, matching Swingbench’s transactional expectations rather than silent lost updates.

## Wizard

`tpccwizard` CLI: warehouse scale and generation with Swingbench-compatible defaults.
