# CLI tools

Familiar Swingbench names; Couchbase implementations.

| Tool | Role |
|------|------|
| `charbench` | Non-interactive load generator |
| `coordinator` | Multi-host orchestration of `charbench` workers |
| `oewizard` | SOE schema + data generation |
| `tpccwizard` | TPC-C schema + data generation |
| `shwizard` | Sales History schema + data generation |
| `tpcdswizard` | TPC-DS Like schema + data generation |
| `tpchwizard` | TPC-H Like schema + data generation |
| `sbutil` | Validate / repair indexes / scale helpers |
| results tools | Emit/convert **JSON** results (text/PDF optional later) |

Not included: `swingbench`, `minibench` (GUI).

## Invoking from Gradle / bin

Gradle reserves `-p` for `--project-dir`, so prefer one of:

```bash
./bin/charbench -c configs/soe-client.yaml -cs couchbase://localhost -u Administrator -p password -uc 8 -rt 0:1:0
./gradlew charbench --args="-c configs/soe-client.yaml -cs couchbase://localhost -u Administrator -p password -uc 8 -rt 0:1:0"
./gradlew charbench --config=configs/soe-client.yaml --cs=couchbase://localhost --user=Administrator --password=password --uc=8 --rt=0:1:0
```

All Swingbench JavaExec tasks stream stdout/stderr to the console (`--console=plain` recommended).

## Config: YAML

Configs replace Swingbench XML. Example layout:

```yaml
name: Order Entry (SQL++)
comment: SOE client-side on Couchbase
connection:
  connectionString: couchbase://localhost
  username: Administrator
  password: password
  bucket: swingbench
  tls: false
  createBucketIfMissing: false
load:
  users: 48
  interMinDelayMs: 5
  interMaxDelayMs: 50
  runTime: "0:10:0"
  transactions:
    - id: Customer Registration
      shortName: NCR
      className: com.codelry.util.database.swingbench.benchmarks.soe.NewCustomerProcess
      weight: 15
      enabled: true
    # ...
```

Full examples: [`../../configs/`](../../configs/).

## Results: JSON

`charbench` writes JSON results (see [../metrics/README.md](../metrics/README.md)). Default output file configurable (e.g. `results.json`).

## Coordinator

Optional multi-host mode:

- Coordinator process distributes start/stop and aggregates metrics
- Workers run `charbench` with the same YAML workload definition
- Network/auth details for workers live in coordinator YAML

## Command parity

CLI flags aim for familiarity with Swingbench (`-c`, `-uc`, `-rt`, `-v`, …) mapped onto YAML overrides. Exact flag matrix will be listed here as commands are implemented.
