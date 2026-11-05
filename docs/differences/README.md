# Oracle and Couchbase data models

Swingbench defines each workload as Oracle tables, keys, and sequences. This port keeps the business outcome of each transaction and query: the same customers, orders, stock changes, balances, statuses, and result rows. The Couchbase document layout follows the access pattern of those operations.

OLTP workloads (SOE and TPC-C) are stored for key-value reads and for documents that change together. OLAP workloads (Sales History, TPC-DS Like, TPC-H Like) stay one document per source row so the analytics statements still return the same rows.

## SOE 2.0

Oracle Order Entry is a set of related tables. The hot path reads a customer with one address and one card, then reads a small set of products in a category and their stock at one warehouse, then writes one order with a handful of lines.

| Oracle | Couchbase |
|--------|-----------|
| `CUSTOMERS` | `customers` document, key `customer::{customer_id}` |
| `ADDRESSES` | `addresses` array on the customer. `preferred_address` is still an address id |
| `CARD_DETAILS` | `cards` array on the customer. `preferred_card` is still a card id |
| `ORDERS` | `orders` document, key `order::{order_id}`, including `cust_first_name` and `cust_last_name` as they were when the order was placed |
| `ORDER_ITEMS` | `items` array on the order. Line fields (`line_item_id`, `product_id`, `unit_price`, `quantity`) are unchanged |
| `INVENTORIES` | Separate `inventories` document, key `inventory::{product_id}::{warehouse_id}`. Stock is shared by many orders |
| `PRODUCT_INFORMATION` | Separate `product_information` document, key `product::{product_id}`, for browse-by-id |
| Product category lookup | `categories` document, key `category::{category_id}`, listing `product_id` and `list_price`. This table does not exist in Oracle |
| `PRODUCT_DESCRIPTIONS`, `WAREHOUSES`, `LOGON` | Same one-document-per-row collections |
| `ORDERENTRY_METADATA` | Same metadata documents, plus warehouse id bounds |
| Sequences `CUSTOMER_SEQ`, `ADDRESS_SEQ`, `CARD_DETAILS_SEQ`, `ORDERS_SEQ` | 32 counter documents per sequence. Loaded ids stay `1..N`. Ids created during a run start at `N+1` and do not collide |
| `LOGON_SEQ` | Loaded logons keep sequential ids. A logon written by a transaction uses `logon::{uuid}` |

Registration writes one customer document. Update Customer Details appends an address on that document and moves `preferred_address`. Order Products browses 1–24 categories and issues those key-value reads together. Each browse reads the category document and at most three in-stock inventory documents. The last browse supplies the order lines. The transaction then inserts one order document and decrements those inventory documents. Process Orders advances one order whose status is still awaiting processing, chosen from the loaded id range. Browse Orders updates the embedded line and `order_total` on that order document.

Name search uses stored lowercase fields `cust_first_name_lc` and `cust_last_name_lc`. There is no primary index. Secondary indexes cover customer name, orders by customer, and the sales-rep and warehouse queries.

## TPC-C

TPC-C tables that many transactions update stay one document per row. Order lines are written and read only with their order. The new-order table exists in Oracle so delivery can find the oldest undelivered order in a district; that is one value per district, not one row per order.

| Oracle | Couchbase |
|--------|-----------|
| `WAREHOUSE`, `DISTRICT`, `CUSTOMER`, `ITEM`, `STOCK` | One document per row. Keys: `wh::{w}`, `d::{w}::{d}`, `c::{w}::{d}::{c}`, `item::{i}`, `stock::{w}::{i}` |
| `ORDERS` | `orders` document, key `o::{w}::{d}::{o}` |
| `ORDER_LINE` | `o_lines` array on the order. Line amount, quantity, item, supply warehouse, and delivery date are the same fields |
| `NEW_ORDER` | One `new_order` document per district, key `noh::{w}::{d}`, with `oldest` and `next`. `district.d_next_o_id` is kept equal to `next` |
| `CUSTOMER` last-name lookup | `customer_by_name` document, key `cn::{w}::{d}::{c_last}`, customers sorted by `c_first`. Payment and Order Status still select the middle row |
| Latest order for a customer | `c_last_o_id` on the customer, set when the order is created |
| `HISTORY` | Separate history document, key `h::{uuid}` |
| Scale counts (`SELECT COUNT` / `MAX` at startup) | `metadata` document `meta::tpcc` with warehouse count, customers per district, and item count |

New Order still reserves the next district order id, updates stock, and writes the order. Delivery still delivers the oldest new order in each district, sets the carrier and line delivery dates, and adds the line-item sum to the customer balance. Stock Level counts recent order items under the threshold by reading those order keys and their stock documents. TPC-C transactions do not use secondary indexes.

## Sales History, TPC-DS Like, and TPC-H Like

These scenarios are the queries. Each statement's result rows are the business outcome, so the collections follow the source tables and the queries run on the Analytics service.

| Workload | Scope | Couchbase shape |
|----------|-------|-----------------|
| Sales History | `sh` | One document per row for channels, countries, customers, promotions, products, times, sales, and supplementary demographics |
| TPC-DS Like | `tpcds` | One document per TPC-DS-like table row |
| TPC-H Like | `tpch` | One document per TPC-H-like table row |

Analytics SQL++ is adapted where the language differs from Oracle SQL (`IN` lists, `LIMIT`, and scalar expressions). The selected columns and grouping are the same.
