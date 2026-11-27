# FoodFlow ERP — packaging and verification report

## What is included

This archive contains a structured React/Vite frontend, Java 21/Spring Boot backend, PostgreSQL schema and seed data, Docker Compose configuration, Postman collection, Windows setup instructions, requirement checklist, design note, demo script and benchmark runner.

The code covers the internship brief's Must-have and Should-have functional workflows as a learning prototype. It also implements a selected set of optional stretch goals: offline order queue/sync, batch and expiry tracking with FEFO, reorder alerts, production planning, GPS visit logging, sample Tally XML, and mock e-invoice/e-way-bill payloads. The Tamil toggle currently translates navigation labels; it does not translate every form and report.

## Checks performed in the packaging environment

| Check | Result |
|---|---|
| Frontend JavaScript/JSX parsing | Passed: all 14 JS/JSX files parsed with zero syntax diagnostics |
| `package.json`, web manifest and Postman collection JSON | Passed: parsed successfully |
| Docker Compose YAML | Passed: parsed successfully |
| Dependency-free Java utility (`Values.java`) | Passed: compiled with Java 21 |
| Backend source syntax scan | No Java syntax diagnostics were found by `javac`; external framework/library references could not be resolved without Maven dependencies |
| ZIP integrity | Checked separately after archive creation |

## Checks not possible in this environment

- Maven is not installed, so the complete Spring Boot build and JUnit suite were not run.
- Docker and PostgreSQL clients/server are not installed, so the schema could not be applied to a live PostgreSQL instance and the end-to-end benchmark could not be executed here.
- The npm registry could not be reached from this environment (`EAI_AGAIN`), so `npm install` and `vite build` could not be completed here.

Therefore, this report does **not** claim a fully runtime-tested build. Run the included checks on a machine with Docker Desktop and internet access before submission.

## Local verification steps

1. Extract the ZIP and open PowerShell in the project root.
2. Run `docker compose up --build` and wait for `http://localhost:8080/api/health` to return `UP`.
3. Open `http://localhost:5173` and sign in with the demo accounts in `RUN_WINDOWS.txt`.
4. For a fresh benchmark, stop the app and run `docker compose down -v`, then `docker compose up --build -d`.
5. After the backend health endpoint returns `UP`, run `powershell -ExecutionPolicy Bypass -File .\scripts\run-benchmark.ps1` from the project root. The script posts transactions and asserts the expected stock, invoice, variance, shortage, cost and receivable values. Reset the database volume before rerunning it.
6. Run `cd backend; mvn test` to execute the Java arithmetic tests.

## Benchmark numbers encoded in the implementation

- Flour closing: 120 kg; oil: 19.5 L; spice: 3.8 kg; pouches: 306; cartons: 21.
- Finished Murukku after production: 238 packets; after Retailer A dispatch: 88 packets.
- Yield variance: -6%; oil usage variance: +5%.
- Retailer A invoice: taxable ₹7,500 + CGST ₹187.50 + SGST ₹187.50 = ₹7,875.
- Retailer A outstanding after ₹4,000 collection: ₹3,875.
- Distributor B shortage: 32 packets.
- Weighted-average costing example: flour ₹43.125/kg; run material cost ₹4,055; labour and power ₹1,800; total run cost ₹5,855; unit cost ₹31.1436 per good packet.

The initial finished-goods stock of 50 packets has no valuation in the problem statement; the seed uses zero opening valuation and documents that assumption in `DESIGN-NOTE.md`.

## Boundaries

Demo users are in-memory. GSTINs/HSNs and tax assumptions are illustrative. The Tally XML is a sample export; the e-invoice/e-way-bill endpoints generate local mock payloads only. Offline capture queues orders in the browser, not a full offline database. Audit logging is application-level and not tamper-proof. Tamil translation is partial. Review the README and requirement checklist before using the project beyond a local demo.

The applicant must still create the required public Git repository with meaningful commits, record the demo video, and personally verify and explain the project.
