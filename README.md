# StockLedger

A lightweight, offline command-line inventory and gross-profit tracker for small resellers, students, and independent shops. Track individual items from purchase to sale without an account, subscription, or database server.

## Features

- Add stock by unique ID and purchase cost.
- Record sales and calculate realized gross profit or loss.
- Search inventory by ID or name and view stock value and revenue.
- Save data locally between runs and export a CSV report.
- Exact decimal arithmetic for monetary amounts; no external dependencies.

## Getting started

Requires Java 17 or later. From the repository root:

```sh
javac -d out src/StockLedger.java
java -cp out StockLedger help
java -cp out StockLedger add P001 "Used smartphone" 150000
java -cp out StockLedger add A001 "Charging cable" 1000
java -cp out StockLedger sell P001 170000
java -cp out StockLedger search phone
java -cp out StockLedger summary
java -cp out StockLedger export report.csv
```

Example summary:

```text
In stock: 1
Sold: 1
Inventory at cost: 1000.00
Revenue: 170000.00
Realized gross profit: 20000.00
```

Use the same currency throughout (e.g. PKR). By default the program writes to `ledger.properties` in the working directory; use the `STOCKLEDGER_FILE` environment variable to select another location. Back up the file regularly. It is not encrypted. Do not commit private inventory records to GitHub. The exporter refuses to overwrite an existing report.

## Running the tests

```sh
javac -d out src/StockLedger.java tests/StockLedgerTest.java
java -cp out StockLedgerTest
```

The tests check validation, duplicate IDs, sale handling, profit and loss, search, persistence and CSV export. GitHub Actions runs them on pushes and pull requests.

## Scope and roadmap

This is an early-stage single-user CLI. It does not support concurrent writers, returns, stock quantities, taxes, transaction fees, authentication or cloud sync. Gross profit here means sale price minus purchase cost, not net business profit. Planned areas for improvement include returns, expense tracking, a graphical interface and improved recovery from malformed data files. These are not implemented yet.

Contributions and bug reports are welcome. Please include reproduction steps for issues and tests for behavior changes. Do not include personal or customer information in issues or sample data.

## License

MIT. See `LICENSE`.
