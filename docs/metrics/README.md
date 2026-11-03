# Metrics and results

## Parity target

Match Swingbench reporting concepts:

- Total completed / failed transactions
- Average TPS / TPM
- Maximum transaction rate
- Per-transaction counts and response-time percentiles
- Run overview (name, comment, wall times, user count)
- Optional verbose columns analogous to charbench `-v` (users, tpm, tps, errs, per-tx short names)

## Format

**JSON** (not XML). Illustrative shape:

```json
{
  "results": {
    "overview": {
      "benchmarkName": "Order Entry (SQL++)",
      "comment": "SOE client-side on Couchbase",
      "timeOfRun": "2026-11-03T20:00:00Z",
      "totalRunTime": "0:10:00",
      "totalCompletedTransactions": 145018,
      "totalFailedTransactions": 0,
      "averageTransactionsPerSecond": 241.7,
      "maximumTransactionRate": 3674
    },
    "transactions": [
      {
        "id": "Browse Products",
        "shortName": "BP",
        "count": 50000,
        "failed": 0,
        "avgResponseMs": 12.4,
        "percentilesMs": { "p50": 10, "p90": 20, "p99": 45 }
      }
    ]
  }
}
```

Field set may grow to mirror Swingbench result richness (DML stats, nested timings) without requiring XML compatibility.

## Collection window

Support stats collection start/end windows equivalent to Swingbench `-bs` / `-be` / config `StatsCollectionStart` / `StatsCollectionEnd`.
