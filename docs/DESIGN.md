> For Fabric and recipient approval, use the [Stage 2 guide](STAGE2.md). The notes below describe the original local mode.

# Technical design and verification

## Scope

The Stage 1 report defines a central Spring Boot prototype with hash-linked records and QR access. The implementation adds current-handler authorization, an explicit retail delivery step, anonymous sample journeys and an optional read-only audit role. The farmer starts as the holder. Each transfer identifies an existing distributor or retailer. Only a retailer can close the chain. A consumer can view the public page without registering.

## Code map

| Path under src/main | Responsibility |
| --- | --- |
| java/in/agrichain/Account.java, CropBatch.java, SupplyEvent.java | Relational entities |
| java/in/agrichain/Accounts.java, Batches.java, Events.java | Spring Data repositories and row locking |
| java/in/agrichain/SecurityConfig.java, AccountService.java | Login, permissions, password encoding, account registration |
| java/in/agrichain/BatchService.java, EventService.java | Creation, custody, transactional appends and read views |
| java/in/agrichain/HashService.java, VerificationService.java | Canonical hash inputs and independent replay |
| java/in/agrichain/QrService.java | Label encoding and QR photo decoding |
| java/in/agrichain/InitialData.java | Disabled sample identities, example journeys and optional admin provisioning |
| resources/templates | Server-rendered Thymeleaf pages |
| resources/static/assets | Offline styles, fonts, artwork, icons and interaction helpers |

## Data model

```mermaid
erDiagram
    ACCOUNT ||--o{ CROP_BATCH : registers
    ACCOUNT ||--o{ CROP_BATCH : holds
    ACCOUNT ||--o{ SUPPLY_EVENT : records
    ACCOUNT o|--o{ SUPPLY_EVENT : receives
    CROP_BATCH ||--o{ SUPPLY_EVENT : contains
    ACCOUNT {
        long id PK
        string email UK
        string name
        string role
        string passwordHash
        boolean enabled
    }
    CROP_BATCH {
        string code PK
        string crop
        decimal quantity
        date harvest
        string origin
        long farmer FK
        long holder FK
        string batchHash
        string head
        int eventCount
        string status
        long version
    }
    SUPPLY_EVENT {
        long id PK
        string batchCode FK
        int stepNo
        long handler FK
        long recipient FK
        string type
        string location
        string note
        datetime occurredAt
        string previousHash
        string eventHash
    }
```

The creation timestamp, update timestamp and sample flag are also stored on the batch. Addresses and phone numbers are optional private account fields. A database constraint enforces a unique step number within a batch. H2 schema creation is automatic via Hibernate. A production migration plan would use versioned SQL migrations.

## Integrity algorithm

1. Assign a random 40-bit batch identifier, separate from the security decision. IDs identify public data. Treat them as public references.
2. Normalize quantity to two decimal places and truncate timestamps to milliseconds. Store local date-times in India time. Every hash input field is encoded in UTF-8, preceded by its byte length as a four-byte big-endian integer. SHA-256 outputs 64 lowercase hexadecimal characters.
3. Compute the original digest from the version tag, batch ID, crop, quantity, harvest date, origin, farmer identity, registration time, sample flag and a constant previous hash of 64 zeroes. Identity comprises the database ID, public name and role. The initial head equals the original hash.
4. Lock the batch row for a write and reload its history in one transaction. Reject stale forms by comparing their head with the current head. Require current custody, valid history and an open batch.
5. Hash the event version tag, batch ID, sequence number, handler identity, event type, location, time, note, optional recipient identity and previous hash. Save the event and advance the head, current holder, count, status and update timestamp atomically.
6. On read, recompute the original digest. Check step order, time order, custody, event validity, previous hash and event digest for each record. Compare the replayed summary and final digest with the stored batch summary. A mismatch flags the record and blocks new events.

Verification costs O(n) time for n events with bounded fields. Loading the complete timeline uses O(n) space. The application has no external signed checkpoint or decentralized consensus. Rewriting a whole database consistently or removing a complete batch is outside its detection guarantees. A real consortium deployment could independently commit heads to a permissioned ledger and require verified organizations and recipient acknowledgement.

## HTTP routes

| Method and route | Access | Result |
| --- | --- | --- |
| GET / | Anyone | ID search and examples |
| GET, POST /register | Public registration | Member account, admin registration blocked |
| GET, POST /login and POST /logout | Spring Security | Session lifecycle |
| GET /dashboard | Signed-in member | Role-specific overview |
| GET /batches/new and POST /batches | Farmer | Registration and QR link |
| POST /batches/{code}/events | Current holder | Transport, handoff or final retail delivery |
| GET /trace?code=… | Anyone | Normalize an ID or trace URL and redirect locally |
| GET /trace/{code} | Anyone | Public batch record, timeline and verification result |
| GET /trace/{code}/qr.png | Anyone | 480 by 480 PNG |
| GET, POST /scan | Anyone | Upload a JPG or PNG QR label and resolve a local batch |

State-changing forms use Spring Security CSRF tokens. Passwords are stored with BCrypt. Public display names, crop, place, event times and notes are intentionally visible. The scanner accepts bounded image uploads and extracts only a local batch code. It never fetches or follows a supplied external URL.

## Verification checklist

- **Identity**. Registration, hashing, login, weak credentials, admin-role injection, unauthenticated dashboard, CSRF and role restrictions.
- **Trace**. Public sample and Unicode origin, unknown IDs, privacy of contact details, QR encode and decode, handoffs, delivery and participant history.
- **Integrity**. Direct SQL changes to original quantity, event location, previous link and cached status, plus deletion of the final event. The tests use an isolated memory database.
- **Concurrency**. Two threads submit against one head. Exactly one append succeeds. The second user must review the updated record.
- **UI**. The optional browser script uses a working server. It covers responsive layouts, three roles, a full journey and a signed-out QR scan.

Spring integration tests live in `src/test/java/in/agrichain/AgriChainTests.java`. The browser script uses `scripts/smoke.py`. The optional export script in `scripts/export_pages.py` requires Python 3 and Beautiful Soup. It writes a static demo under `target/pages`.
