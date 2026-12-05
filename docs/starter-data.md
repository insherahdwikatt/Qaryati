# Curated Palestinian village starter data

This is real, source-backed starter content, **not** the SEED-prefixed synthetic
performance fixture. GitHub distributes the UTF-8
[curated JSON](../src/main/resources/starter/palestinian-villages-v1.json) and import
tooling; each local PostgreSQL database keeps its own subsequent edits/reviews.
No shared online database is synchronized or replaced. The facts were researched
on **2026-11-29** and are bundled locally: import never downloads/crawls their URLs.
Original instructor-specification compliance is not claimed.

For the later, richer ten-village dataset and additive API import, see
[village enrichment](village-enrichment.md). The versioned starter JSON remains
unchanged; `docs/meera-public-village-data.json` is the authoritative enrichment
input. Neither file transfers local review approvals through Git.

## Included content and references

Fresh-database result: **2 governorates, 10 villages, 12 sources, 15 village-source
associations, 4 pending population claims and 1 pending heritage item**. Governorate
and source IDs are resolved at runtime, not fixed. Existing unambiguous matches are
reused, including manually entered Bethlehem and Ramallah and Al-Bireh.

| Village (Arabic / English) | Governorate | Location evidence / imported population |
| --- | --- | --- |
| بتير / Battir | Bethlehem | [Bethlehem Gate village profile](https://www.bethlehem.ps/en/Article/75/Battir-Village-Profile), opening location paragraph; only proximity/governorate imported because municipal directions disagree |
| أرطاس / Artas | Bethlehem | [ARIJ profile](https://www.palestineremembered.com/images/V2/Books/Arij/Bethlehem/Artas/en/Artas-vp-en.pdf), printed p.4 location, p.7 population: **3,663 in 2007** |
| نحالين / Nahhalin | Bethlehem | [ARIJ profile](https://www.palestineremembered.com/images/V2/Books/Arij/Bethlehem/Nahhalin/en/Nahhalin-vp-en.pdf), p.4 location, p.7 population: **6,827 in 2007** |
| حوسان / Husan | Bethlehem | [ARIJ profile](https://www.palestineremembered.com/images/V2/Books/Arij/Bethlehem/Husan/en/Husan-vp-en.pdf), p.4 location, p.7 population: **5,551 in 2007** |
| وادي فوكين / Wadi Fukin | Bethlehem | [ARIJ/POICA report](https://poica.org/2005/05/settlement-expansion-and-loss-of-wadi-fukins-land/), Background first paragraph; west of Bethlehem, no count imported |
| الولجة / Al-Walaja | Bethlehem | [Bethlehem Municipality archive](https://bethlehem-city.org/ar/archive-content-1475), Al-Walaja section; northwest of Bethlehem, no count imported |
| عين قينيا / Ein Qiniya | Ramallah and Al-Bireh | [ARIJ profile](https://www.palestineremembered.com/images/V2/Books/Arij/Ramallah/Ayn-Kinya/en/Ayn-Kinya-vpen.pdf), printed p.4; west of Ramallah |
| عابود / Aboud | Ramallah and Al-Bireh | [ARIJ profile](https://www.palestineremembered.com/images/V2/Books/Arij/Ramallah/Abud/en/Abud_vp_en.pdf), printed p.5 location, p.7 population: **1,959 in 2007** |
| دورا القرع / Dura Al-Qari’ | Ramallah and Al-Bireh | [ARIJ profile](https://www.palestineremembered.com/images/V2/Books/Arij/Ramallah/Dura-al-Qari/en/Dura-al-Qari-vp-en.pdf), printed p.4; northeast of Ramallah |
| رأس كركر / Ras Karkar | Ramallah and Al-Bireh | [ARIJ profile](https://www.palestineremembered.com/images/V2/Books/Arij/Ramallah/Ras-Karkar/en/Ras-Karkar-vp-en.pdf), printed p.4; west of Ramallah |

ARIJ is the authoring research institution; the linked PDFs are hosted copies at
Palestine Remembered, not independently authored population estimates by that host.
The four counts are **historical PCBS 2007 census values as reported by ARIJ**, not
2026/current populations or projections. The primary PCBS census table was not
independently retrieved in this research. The original ARIJ host timed out, while
the mirrors allowed checking report covers, location and population paragraphs.
The Bethlehem covers state 2010; Ramallah covers state 2012. Exact publication days
are unknown and remain null, with the known year retained in curated metadata/citation.

The [CEC 2021 local-authority table](https://www.elections.ps/tabid/1253/language/en-US/Default.aspx)
corroborates the full Ramallah & Al-Bireh affiliation for its four localities
(checked through indexed named rows when direct retrieval was denied). It is not
used to import its population column. Preferred display spellings follow the
requested conventional names; documented aliases handle common variants.

Battir's one heritage entry is a concise paraphrase of the
[UNESCO property description and Outstanding Universal Value](https://whc.unesco.org/en/list/1492/):
stone agricultural terraces, spring-fed channels and traditional water sharing.
It refers to the landscape **near the village**, not a precise village-centre point.
It starts PENDING through HeritageItemService, not automatically verified.

Each source includes title, organization, consulted URL, access date, section,
publication date when actually known, and any known publication year/retrieval note.
The municipality archive displays 2015-03-30. Source citation_details preserve the
access/section metadata for newly created sources; village-source citations identify
fields/sections; population citations identify their printed page/year. Reused user
citations are deliberately retained rather than overwritten. Original references
remain in the bundled JSON even when user metadata differs locally.

### Gaps and conflicting references

- **All village coordinates are null.** No independently verified village-centre
  point was established from these references. Map grid ticks, archaeological-site
  points and UNESCO property coordinates are not substituted. Existing user-entered
  coordinates are retained on adopted/rerun records.
- No area, elevation, naming origin or local affiliation is selected. Historical
  land-use totals, different distance measures and competing etymologies are not
  collapsed into unsupported optional values. No facility counts are treated as current.
- Municipality Husan text gives both 7 and 9 km; ARIJ gives 6.5 km straight-line.
  Its description therefore uses west only. Wadi Fukin distances also vary, so only
  west is imported. Battir has northwest versus southwest descriptions: no direction
  or distance is imported for Battir. Aboud road/straight-line distances are not mixed.
- Undated municipal populations and differing Battir population figures are omitted.
  The Ramallah tourism starting page was not directly retrievable (403/cache miss);
  its undated Aboud figure is not substituted for the explicitly dated ARIJ count.
- POICA's Wadi Fukin URL says May 2005 while the displayed heading says 9 March 2017;
  publicationDate stays null. Its dated/approximate population and facility tables
  are not imported. Several Ramallah PDF metadata titles say Al Khadr; actual cover/
  body village titles were checked instead. Covers identify the author/year correctly.
- No primary census table, contemporary 2026 count, village boundary geometry or new
  current field survey is claimed. See the JSON gaps list and per-claim evidence.

## Import safety and implementation

The separate [StarterDataCommand](../src/main/java/com/qaryati/starter/StarterDataCommand.java)
is a one-shot Java entry point, **not an ApplicationRunner and not an HTTP endpoint**.
Normal app startup never invokes it, even if the enabled flag is accidentally left
set. Its own main requires QARYATI_STARTER_ENABLED=true and local dev profile plus
existing administrator credentials. It refuses prod/mixed profiles and command-line
arguments. No accounts are created/promoted/reset by the importer.

It uses the existing DAO UserDetailsService/BCrypt encoder and persisted account ID;
disabled accounts, wrong/missing credentials or non-admin roles fail with safe errors.
The command authenticates locally, sets a temporary trusted security context, calls
the method-secured importer and restores the context. It does not create a web
session or bypass any HTTP CSRF filter: **normal API writes still require cookies
and CSRF**. The temporary app binds port0, exposes no import route, then closes.
Synthetic seeding, provisioning and external geocoding are forcibly disabled for
this invocation, regardless of unrelated local startup flags.

[StarterImportService](../src/main/java/com/qaryati/starter/StarterImportService.java)
uses existing VillageService, SourceService, VillageSourceService, PopulationService
and HeritageItemService. Their validation/ownership/review/audit rules remain active.
New claims are attributed to the real importing administrator and start PENDING;
reviewer/time/reason are set only by a real subsequent review. Governorates have no
write API/service: this guarded adapter alone inserts missing reference names using
parameterized SQL/RETURNING id and records a real GOVERNORATE CREATE audit event.
Read-only SQL performs conservative initial matching without cross-module mutation.

All content writes and a real **STARTER_DATASET CREATE receipt** share one transaction.
The receipt stores dataset key/semantic hash and actual generated/adopted IDs, never credentials
or invented review metadata. It uses nullable entityId because the offline dataset
has a string key rather than a database entity. Existing audit schema supports it;
only target vocabulary/filtering is extended. **No schema migration is added.**

Initial matching is deliberately conservative:

- Governorates/villages match explicit Arabic/English names/aliases, case/spacing/
  punctuation/Arabic diacritic variants. Matching villages must have the expected
  resolved governorate. Two candidates, or a different/missing affiliation, stop.
- Sources match their URL, or exact title+organization with the same URL. Multiple
  candidates or conflicting URLs stop. All existing source fields are retained.
- Existing village fields and association citations are retained with notices; the
  importer does not fill nulls or replace edited descriptions behind the user's back.
- Existing annual population observations for the same village/source/year must be
  unambiguous managed records with the same count/context. Different counts, legacy
  attribution or multiple candidates stop. Existing citation/ownership/review state
  is preserved. Reviewed evidence is never reopened or replaced. Same-named heritage
  matches must be unambiguous and cite the same source; their state/content is retained.

On repeat runs the receipt's IDs are used, so even renaming a village/source, editing
a pending count or reviewing a claim does not cause new matches/overwrites. No new
audit event is emitted. Missing tracked IDs/links, an ambiguous/malformed receipt or
a changed content hash under the same dataset key halt; no automatic recreation or
history deletion is attempted. Do not edit v1 and expect it to reapply: a future
curation revision needs deliberate review/versioning rather than forced overwrites.
Hashing normalizes JSON formatting/key order and Windows CRLF versus Linux LF, so
an unchanged dataset does not fail merely because it was checked out on another OS.

Brief table write locks prevent concurrent import/API match-create races across the
affected tables, with a 5-second lock timeout. Reads remain available, but writes may
wait briefly. An error (including required audit failure at deferred commit) rolls
back the **entire dataset**. Sequence gaps are normal. Correct the reported ambiguity
using approved APIs/team review, then rerun; do not reset data. App startup/Flyway
and any prior account provisioning are separate setup operations, not rolled back
with content. Existing applied migrations are never edited.

Because each app process has its own Caffeine cache, recreate/restart the normal app
after import (or let its governorate cache expire) before checking new reference data.
Restart loses sessions, so log in again. Do not run the synthetic load seed with this
workflow; its existing behavior/fixtures are unchanged and not real evidence.

## Exact local PowerShell / Docker workflow (not executed on development here)

Run from the repository root. Docker Desktop must be running. Use the **existing**
local DB password on an existing volume; changing .env does not change it. Passwords
belong only in private prompts/environment, never this guide, commands pasted into
chat, exported API collections, logs or Git.

```powershell
Set-Location 'C:\Users\DELL\IdeaProjects\Qaryati'
$dbCredential = Get-Credential -UserName 'qaryati' -Message 'Existing local PostgreSQL credential'
$env:QARYATI_DB_PASSWORD = $dbCredential.GetNetworkCredential().Password
$dbCredential = $null
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:QARYATI_SEED_ENABLED = 'false'
$env:QARYATI_PROVISION_ENABLED = 'false'
docker compose up -d --build
```

If necessary, use existing safe opt-in provisioning for **two new unused local
usernames**, one importing administrator and a different reviewing administrator.
Both roles are explicit: population allows V/A review but heritage review currently
requires A. A verifier account may review population only. Existing usernames are
never modified or promoted, even if a different provisioning role is requested.
Skip provisioning for an already suitable account; do not change its password/roles.

Run the following once **per new account**, using a different private credential
prompt each time. The example username is a placeholder for a new unused local name:

```powershell
$account = Get-Credential -UserName 'new-unused-local-admin' -Message 'New local administrator account'
$env:QARYATI_PROVISION_USERNAME = $account.UserName
$env:QARYATI_PROVISION_PASSWORD = $account.GetNetworkCredential().Password
$env:QARYATI_PROVISION_ROLE = 'ADMINISTRATOR'
$env:QARYATI_PROVISION_ENABLED = 'true'
docker compose up -d --force-recreate app
# Wait for successful authentication/role verification, not merely "container running":
$deadline = [DateTime]::UtcNow.AddMinutes(2)
$ready = $false
while ([DateTime]::UtcNow -lt $deadline -and -not $ready) {
    try {
        $jar = New-Object Microsoft.PowerShell.Commands.WebRequestSession
        $token = Invoke-RestMethod 'http://localhost:8080/api/v1/auth/csrf' -WebSession $jar
        $header = @{}; $header[$token.headerName] = $token.token
        $profile = Invoke-RestMethod 'http://localhost:8080/api/v1/auth/login' -Method Post -WebSession $jar -Headers $header -ContentType 'application/x-www-form-urlencoded' -Body @{username=$account.UserName; password=$account.GetNetworkCredential().Password}
        $ready = $profile.roles -contains 'ADMINISTRATOR'
    } catch { }
    if (-not $ready) { Start-Sleep -Seconds 10 }
}
# Always remove the one-time secret and recreate with provisioning disabled:
Remove-Item Env:QARYATI_PROVISION_PASSWORD
$env:QARYATI_PROVISION_ENABLED = 'false'
$account = $null
docker compose up -d --force-recreate app
if (-not $ready) { throw 'Account was not verified as an administrator. Inspect local logs; existing usernames are not reset/promoted. Choose a new unused username or use a suitable existing account.' }
```

This uses the unchanged provisioning implementation, not the importer. Passwords
must meet its existing 1..72 UTF-8-byte rule. Provision both accounts before obtaining
sessions, since recreating the app invalidates sessions. Do not enable provisioning
with an existing username as a way to grant privileges.

Invoke the importer using the importing account's private credentials:

```powershell
$importCredential = Get-Credential -Message 'Existing local importing administrator'
$env:QARYATI_STARTER_USERNAME = $importCredential.UserName
$env:QARYATI_STARTER_PASSWORD = $importCredential.GetNetworkCredential().Password
try {
    docker compose -f compose.yaml -f compose.starter.yaml --profile starter run --build --rm starter
    if ($LASTEXITCODE -ne 0) { throw 'Starter import failed; inspect the safe message and resolve the conflict before retrying.' }
    # Copy the printed public dataset keys/generated IDs into private local test variables.
} finally {
    Remove-Item Env:QARYATI_STARTER_PASSWORD -ErrorAction SilentlyContinue
    Remove-Item Env:QARYATI_STARTER_USERNAME -ErrorAction SilentlyContinue
    $importCredential = $null
}
docker compose up -d --force-recreate app
```

The separate Compose service has no published port and is removed on exit. It starts
with provisioning/seed/geocoding disabled and existing DB credentials. No secret is
passed as a Java command-line argument. Do not run `docker compose config` into a
shared report: resolved environment output may contain secrets. Startup uses normal
Flyway migration/validation; fresh DBs reach V8. This task does not execute these
commands against your development database or silently import there.

### Inspect and review through the existing API

App HTTP: http://localhost:8080. Host DB is localhost:5433; Docker DB is postgres:5432.
For Windows PowerShell HTTP writes use UTF-8 bytes for JSON bodies. Each account
needs its own WebRequestSession. Helper functions below preserve the existing form
login/CSRF flow without logging credentials:

```powershell
function Open-QaryatiSession {
    $credential = Get-Credential -Message 'Existing local Qaryati account'
    $cookieJar = New-Object Microsoft.PowerShell.Commands.WebRequestSession
    $csrf = Invoke-RestMethod 'http://localhost:8080/api/v1/auth/csrf' -WebSession $cookieJar
    $headers = @{}; $headers[$csrf.headerName] = $csrf.token
    $null = Invoke-RestMethod 'http://localhost:8080/api/v1/auth/login' -Method Post -WebSession $cookieJar -Headers $headers -ContentType 'application/x-www-form-urlencoded' -Body @{username=$credential.UserName; password=$credential.GetNetworkCredential().Password}
    $credential = $null
    $csrf = Invoke-RestMethod 'http://localhost:8080/api/v1/auth/csrf' -WebSession $cookieJar
    $headers = @{}; $headers[$csrf.headerName] = $csrf.token
    return @{Cookie=$cookieJar; Headers=$headers}
}
function Send-QaryatiJson($session, $url, $method, $value) {
    $bytes = [System.Text.Encoding]::UTF8.GetBytes(($value | ConvertTo-Json -Depth 8))
    Invoke-RestMethod $url -Method $method -WebSession $session.Cookie -Headers $session.Headers -ContentType 'application/json; charset=utf-8' -Body $bytes
}
$importerSession = Open-QaryatiSession
$reviewerSession = Open-QaryatiSession # DIFFERENT reviewing administrator
```

Substitute actual printed IDs (never assume the sample DB IDs from any guide):

```powershell
$villageId = Read-Host 'Printed village:artas ID'
$recordId = Read-Host 'Printed population:artas-2007 ID'
$base = "http://localhost:8080/api/v1/villages/$villageId/population-records"
Invoke-RestMethod "http://localhost:8080/api/v1/villages/$villageId"
Invoke-RestMethod 'http://localhost:8080/api/v1/villages/search?q=Artas'
Invoke-RestMethod 'http://localhost:8080/api/v1/governorates'
Invoke-RestMethod 'http://localhost:8080/api/v1/sources?page=0&size=100' -WebSession $importerSession.Cookie
Invoke-RestMethod $base # anonymous: new pending records absent
$claim = Invoke-RestMethod "$base/$recordId" -WebSession $reviewerSession.Cookie
Send-QaryatiJson $reviewerSession "$base/$recordId/review" 'Post' @{expectedVersion=$claim.version; decision='APPROVE'; reason='Checked ARIJ printed p.7 and its explicit PCBS 2007 attribution'}
Invoke-RestMethod $base # approved historical claim now visible publicly
```

Review the other three claims analogously after reading their own cited pages. Do
not blindly approve to make a demo work. Approving as the importing account returns
403 (self-review); rejection needs a meaningful reason. Stale versions return409.
Population's [existing workflow](population.md) governs editable pending claims and
corrections; reviewed originals cannot be silently edited or deleted.

For Battir heritage use the printed village:battir and heritage:battir-terraces IDs:

```powershell
$battirId = Read-Host 'Printed village:battir ID'
$heritageId = Read-Host 'Printed heritage:battir-terraces ID'
$heritageUrl = "http://localhost:8080/api/v1/villages/$battirId/heritage-items/$heritageId"
$item = Invoke-RestMethod $heritageUrl -WebSession $reviewerSession.Cookie
Send-QaryatiJson $reviewerSession "$heritageUrl/review" 'Post' @{expectedVersion=$item.version; decision='APPROVE'; reason='Checked UNESCO description; no village-centre coordinate inferred'}
Invoke-RestMethod "http://localhost:8080/api/v1/villages/$battirId/heritage-items"
Invoke-RestMethod 'http://localhost:8080/api/v1/audit-logs?entityType=STARTER_DATASET' -WebSession $reviewerSession.Cookie
Invoke-RestMethod "http://localhost:8080/api/v1/audit-logs?entityType=POPULATION_RECORD&entityId=$recordId" -WebSession $reviewerSession.Cookie
```

To rerun safely, repeat the private import credential prompt and exact Compose run
command above. Expect "already imported" with the same IDs, retained edits/reviews
and no extra events. Do not remove the receipt, delete evidence/volumes or force a
new key merely to bypass a conflict. If an imported link/resource was deliberately
deleted, reconcile the reported receipt/resource mismatch through team review.
Logout each HTTP session using its current CSRF headers. There is no population
DELETE cleanup API; this is persistent real starter evidence, not disposable load data.

## Verification and boundaries

Tests use only PostgreSQL17 Testcontainers, never development. Existing test typo
correction (`PopulationWorkflowTest.java` ending with `}` rather than `}git status`)
was present on inspection and left unchanged. The baseline passed 365 tests on Java21.
The new tests cover blank migrated DB, repeat counts/events, non-default governorate
IDs, existing sources/citations, conflicts/ambiguity, credentials/roles, renamed
records, API edits, separate-account review/public visibility, UTF-8 Arabic, deferred
audit failure rollback, retry and concurrent invocations. An actual child JVM runs
the one-shot main twice against a disposable DB and verifies both unrelated startup
flags remain disabled. No development importer or manual PowerShell demo was executed.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21' # adjust locally
.\mvnw.cmd '-Dtest=StarterImportTest,StarterImportAtomicityTest,StarterCommandLaunchTest' test
.\mvnw.cmd package
```

The documented Docker/PowerShell development steps are instructions, not successful
manual checks claimed here. Research URLs may change or become unavailable; imported
facts come from the reviewed bundled version. A runtime fact refresh, external fetch,
automatic verification, privileged account creation or destructive reconciliation is
not implemented. Source data remains editable under the existing APIs after import;
its independent local changes are not overwritten on a normal rerun.


## Changed files

Added:
- `compose.starter.yaml`
- `docs/starter-data.md`
- `src/main/java/com/qaryati/starter/StarterDataCommand.java`
- `src/main/java/com/qaryati/starter/StarterDataset.java`
- `src/main/java/com/qaryati/starter/StarterDatasetLoader.java`
- `src/main/java/com/qaryati/starter/StarterImportCommand.java`
- `src/main/java/com/qaryati/starter/StarterImportException.java`
- `src/main/java/com/qaryati/starter/StarterImportService.java`
- `src/main/resources/starter/palestinian-villages-v1.json`
- `src/test/java/com/qaryati/starter/StarterCommandLaunchTest.java`
- `src/test/java/com/qaryati/starter/StarterImportAtomicityTest.java`
- `src/test/java/com/qaryati/starter/StarterImportTest.java`

Modified:
- `README.md`
- `src/main/java/com/qaryati/audit/AuditLog.java`
- `src/main/java/com/qaryati/audit/AuditSearch.java`


## Executed verification — 2026-11-29

Java 21.0.6, Maven Wrapper and running Docker Desktop were used. Persistence checks
used only disposable PostgreSQL17 containers. These were actually executed:

| Command/check | Actual result |
| --- | --- |
| `.\mvnw.cmd -o test` before changes | **365 passed**, zero failures/errors/skips |
| `.\mvnw.cmd -o compile` | Passed |
| `.\mvnw.cmd -o '-Dtest=StarterImportTest,StarterImportAtomicityTest,StarterCommandLaunchTest' test` at the initial verified checkpoint | **11 passed**, zero failures/errors/skips |
| `.\mvnw.cmd -o package` expanded checkpoint | **377 tests passed**; packaging then blocked by uncached Maven packaging-plugin dependencies |
| `.\mvnw.cmd package` final implementation | **379 passed**, zero failures/errors/skips; executable JAR built successfully |
| `.\mvnw.cmd -o '-Dtest=StarterCommandLaunchTest' '-Dstarter.jar=target/qaryati-0.0.1-SNAPSHOT.jar' test` | **1 passed**; exact packaged PropertiesLauncher executed twice against a fresh disposable DB |
| Compose config with `--no-interpolate` | Valid; starter publishes no port; no resolved secrets printed |
| PowerShell documentation syntax and local links | Valid syntax; local link targets exist |
| `git diff --check` | Passed |

The offline packaging blocker was resolved by the normal online Maven package run,
without dependency upgrades or POM changes. Early test-development runs exposed test
fixture issues (a stale JPA view after a JDBC account-state change, an incorrect
heritage path, and the expected unauthenticated exception type); those fixtures were
corrected, retaining the real-role/authentication checks. Final results above are
not skipped/disabled tests. The 14 new cases include 12 importer cases, one deferred
commit/concurrent retry case and one actual-command lifecycle case. The packaged
launcher case was additionally rerun against the built artifact.

The packaged JAR retains Main-Class=JarLauncher and
Start-Class=com.qaryati.QaryatiApplication for normal startup. It contains the separate
StarterDataCommand, PropertiesLauncher and UTF-8 dataset. The actual command test
asserts first import and second-run stability: 2 governorates, 10 villages, 12 sources,
15 links, 4 claims, 1 heritage entry, 45 actual audit events, no extra users or synthetic
seed rows. Integration tests use generated governorate IDs above the initial sequence
range, real account provisioning/DAO authentication, real CSRF/session reviews and
API edits. Deferred receipt failure leaves no imported rows/events; concurrent retry
creates one dataset and one receipt. CRLF/LF normalization, ambiguous cross-language
identities and damaged receipts are covered.

Logs and build artifacts are ignored under target/starter-*.log and target/. No
credential values or generated artifacts are added to Git. Your development importer,
PowerShell account-provisioning/demo, and Docker image build/development deployment
were **not executed**. No development data/accounts/roles were read or changed.
Existing migrations, synthetic seed runner, normal compose.yaml, POM, security/CSRF
configuration and the corrected PopulationWorkflowTest.java were left unchanged.
Branch remains Raya. No commit, push, merge, branch switch or deployment occurred.

Suggested commit message: `feat: add curated Palestinian village starter dataset and safe local importer`
