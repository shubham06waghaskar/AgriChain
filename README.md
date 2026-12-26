# AgriChain · Stage 2

**Blockchain-Based Agricultural Supply Chain Traceability**

BE Computer Engineering · Group 17 · JSPM Narhe Technical Campus, Pune · 2026–27

AgriChain follows a harvest from its farm of origin through transportation, handoffs and retail delivery. Each batch has a printable QR label. Anyone with the label or batch ID can inspect the journey and the result of a fresh SHA-256 integrity check.

![AgriChain farm landscape](src/main/resources/static/assets/valley.webp)

[Live website](https://agrichain-jspm17.onrender.com/) · [View the live sugarcane ledger](https://agrichain-jspm17.onrender.com/trace/AC-FAB0000001) · [Stage 2 viva guide](docs/STAGE2.md) · [Builds](https://github.com/shubham06waghaskar/AgriChain/actions)

## Stage 2 · Hyperledger Fabric

[Open main in Codespaces](https://codespaces.new/shubham06waghaskar/AgriChain?ref=main) · [Setup and viva guide · English + मराठी](docs/STAGE2.md) · [Test results and receipts](docs/STAGE2-RESULTS.md)

On the public **Render demo**, open **View ledger demo** on the home page. The fictional sugarcane shipment has nine steps. After a cold start, the network commits them again. Wait for **Ledger · Confirmed** to inspect the transaction IDs. Create separate farmer, distributor and retailer accounts to try your own handoffs. Use fictional data and a unique test password. The free instance loses its database, credentials and ledger on sleep, restart or redeployment. Save evidence for your viva while the session is active.

Run `bash fabric/start.sh` in Linux, WSL2 or Codespaces for three Fabric peers, Java chaincode and Spring Boot. **No Docker Desktop required.** Create a new batch for real Fabric receipts. The AC-1001 sample remains local and read-only.

For Windows-only practice, use `Start-Stage2-Windows.cmd`. It uses a separate local H2 database and two-step handoffs without a Fabric network. The original launcher below keeps the one-step demo.

## Project team

| Team member | GitHub |
| --- | --- |
| Rohit Waikar | [@rohitwaikar](https://github.com/rohitwaikar) |
| Yash Shahane | [@yashshahane364-prog](https://github.com/yashshahane364-prog) |
| Shubham Waghaskar | [@shubham06waghaskar](https://github.com/shubham06waghaskar) |
| Shubham Raje | [@shubh-raje-01](https://github.com/shubh-raje-01) |

## Original local mode on Windows

1. Install a [Java 17 JDK](https://adoptium.net/temurin/releases/?version=17) and check `java -version`. Use a folder where you have write access.
2. Extract the entire project ZIP. Double-click **Start-AgriChain.cmd**. If the packaged JAR is present, the server starts directly. A source-only checkout runs the Maven Wrapper first and needs an internet connection.
3. Open [localhost on port 8080](http://localhost:8080). Try **AC-1001**. Keep the terminal open and press Ctrl+C to stop.
4. For an interactive demo, create separate farmer, distributor and retailer accounts. The sample records are intentionally read-only. [Follow the English and Marathi walkthrough](docs/DEMO.md).

From PowerShell in the project folder, rebuild after editing the source.

```powershell
.\mvnw.cmd -B clean verify
java -jar target\AgriChain.jar
```

On Linux, macOS or GitHub Codespaces, run `bash scripts/start.sh`. To rebuild from source, run `bash mvnw clean verify`. Maven is supplied through the wrapper. No external database, Node.js installation or API key is required to run the app.

## Roles and custody

| Role | Actions |
| --- | --- |
| Farmer | Register crops and record transport or handoffs while in custody |
| Distributor | Receive a batch, add transport updates and transfer to another eligible handler |
| Retailer | Receive, update, transfer or close a batch as delivered |
| Consumer or guest | Look up a batch, read a QR photo, inspect hashes, download or print a label |
| Administrator | View all batches, handlers and verification results in a read-only audit dashboard |

A handoff uses the next handler’s registered email. The public history only shows display names. Previous handlers retain their history but lose write access. Registration, transport and handoff records cannot be edited through the web interface. Crop quantities use kilograms and dates use Indian Standard Time.

## Architecture

Java 17, Spring Boot, Spring MVC, Thymeleaf, Spring Security, Spring Data JPA, H2, ZXing, HTML, CSS and JavaScript. [Design, routes, data model and test notes](docs/DESIGN.md) explain the implementation.

```mermaid
flowchart TD
  Member[Farmer or supply chain partner] --> Auth[Spring Security]
  Auth --> MVC[Spring MVC and Thymeleaf]
  Guest[Consumer] --> Trace[Public trace and QR controller]
  MVC --> Write[Batch and event services]
  Trace --> Check[Verification service]
  Trace --> QR[ZXing QR service]
  Write --> Check
  Check --> Hash[SHA-256]
  Write --> Hash
  Write --> JPA[Spring Data JPA and H2]
  JPA --> Outbox[Pending ledger events]
  Outbox --> Gateway[Fabric Gateway]
  Gateway --> Fabric[Three peers and one orderer]
  Check --> Gateway
  Check --> JPA
```

The original local mode keeps one hash chain per batch in a central database. A successful check establishes consistency with the recorded hashes. It cannot validate a real-world harvest or protect against a complete database rewrite by a privileged operator. In Stage 2 Fabric mode a separate ledger also records custody decisions and hash commitments. See the [Stage 2 guide](docs/STAGE2.md) for trust assumptions. Roles are self-declared and emails are not verified. Use demonstration data. Do not rely on this prototype for certification or production custody decisions.

## Options and persistence

Use environment variables in the terminal that starts the server. Never commit secrets, database files or private reports.

| Variable | Effect |
| --- | --- |
| `PORT` | HTTP port, default 8080 |
| `AGRICHAIN_BASE_URL` | Absolute HTTP(S) address embedded in QR labels. Defaults to localhost and the chosen port. |
| `AGRICHAIN_DB_URL` | Defaults to file-backed H2 under `./data/agrichain`. Use a separate database for tests. |
| `AGRICHAIN_DB_PASSWORD` | Optional H2 password. Select it before the first run and keep it unchanged for that file. |
| `AGRICHAIN_SAMPLES` | Set to `false` to skip inserting new sample records. Existing examples stay in the database. |
| `AGRICHAIN_ADMIN_EMAIL`, `AGRICHAIN_ADMIN_PASSWORD` | Set both before startup to create an audit account. Use a unique email and a strong 12–72 byte password. No default admin login exists. Remove both after creation. Existing passwords are never reset on startup. |

For a phone demo, connect the laptop and phone to the same trusted Wi-Fi. Find the laptop's IPv4 address with `ipconfig`. Replace the example address below, start the server and check the URL from the phone before printing. A localhost QR only works on the computer running the server. The web scanner can also read a saved label PNG directly.

```powershell
$env:AGRICHAIN_BASE_URL="http://192.168.1.20:8080"
.\Start-AgriChain.cmd
```

The file database survives restarts in the same working directory. Stop the application before backing up the entire `data` directory. Use one process per database. For port conflicts, set `$env:PORT="8081"` and update the QR base URL if configured. A database authentication error usually means the data file was created with another password.

## GitHub and deployment

Clone main to work on Stage 2.

```sh
git clone --branch main https://github.com/shubham06waghaskar/AgriChain.git
cd AgriChain
```

### Full application

- **Render** uses the Dockerfile at the root of main. The container starts the three-peer demo when Render environment variables are present. It builds and checks both Java projects and downloads the pinned Fabric binaries during the image build. Only the web application listens on the public interface. [Deployment notes](docs/STAGE2.md#public-render-demo) explain what resets.

- **GitHub Actions** builds and tests Java 17 on pushes and pull requests, then uploads the JAR as the *AgriChain-Java17* artifact.
- **GitHub Codespaces** can run the full server for development. Open a codespace, wait for setup, run `bash fabric/start.sh` and open forwarded port 8080. Access depends on the codespace session and port visibility. Keep it private when using personal data. Codespaces usage may count against the account’s allowance.
- **Docker** can run the full app with `docker compose up --build`. The named volume stores H2 data. Use `docker compose down` to stop. For a persistent server use one Java instance, a writable persistent volume mounted at `/app/data`, HTTPS at the proxy, a fixed public base URL and proper production identity controls. A temporary filesystem loses records on redeploy.

### Read-only website

[GitHub Pages](https://docs.github.com/en/pages/getting-started-with-github-pages/what-is-github-pages) serves static files. To publish the sample trace viewer manually, choose **Settings → Pages → Source → GitHub Actions**, then **Actions → Publish sample journeys → Run workflow** on main. Open the deployment URL shown by the workflow. Rerun after changing the sample data or interface.

The export starts a fresh in-memory application, verifies all three sample chains and writes only their public HTML, styles, scripts, art and QR images. Sample search, printable labels and QR links work on Pages. Account creation, live writes, photo uploads and on-demand verification require the running Java server. The Pages demo reports the check at export time.

## Test

Run `bash mvnw clean verify` or `.\mvnw.cmd clean verify`. The tests use a fresh in-memory database. Reports and logs stay under `target/surefire-reports` as XML and text.

For optional browser automation, install Python 3, run `python -m pip install playwright`, then `python -m playwright install chromium`. Start a disposable server with `java -jar target/AgriChain.jar --spring.datasource.url=jdbc:h2:mem:demo` and run `python scripts/smoke.py` in a second terminal. It creates temporary accounts and exercises a full delivery. Set `TEST_URL` for a non-default port.

The DM Sans and Fraunces fonts ship with their SIL Open Font License files under `src/main/resources/static/assets`. The farm banner is an original AI-generated illustration. Sample identities and events are fictional.
