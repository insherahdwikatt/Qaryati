# Nablus locality enrichment

## Files and import

[nablus-village-data.json](nablus-village-data.json) is the authoritative additive
input for the ten Nablus localities below. It is independent of
[meera-public-village-data.json](meera-public-village-data.json), which remains the
authoritative enrichment for the previous ten Bethlehem/Ramallah villages. Import
both when both sets are needed; neither file replaces the other. The unchanged
[starter-v1](../src/main/resources/starter/palestinian-villages-v1.json) is a minimal
bootstrap with a separate receipt/hash contract, not an enrichment update mechanism.

Confirm the destination, then run from the repository root with an existing
ADMINISTRATOR account. Enter credentials locally; do not put them in chat or Git.

```powershell
./scripts/village-data.ps1 -Mode Import -DataFile ./docs/nablus-village-data.json -BaseUrl http://localhost:8080/api/v1
```

The importer now creates missing governorates and villages through the API. IDs
in the file are local references and are mapped to destination IDs. Matching uses
names within the intended governorate; ambiguous or cross-governorate matches stop
for reconciliation. It never creates neighbors outside this file. Do not run
multiple importers concurrently. Repeated runs reuse matching sources, claims,
names, directed neighbors and evidence links. Existing nonempty village fields
and review states are preserved; do not use `-ReplaceDescriptions` for this import.
Each API write commits separately, so a failed run may be partial and can be rerun.
Export to a different path to preserve the curated input.

New reviewable content starts PENDING. No reviewer identity, approval or historical
exported review state is applied by the import. Village base fields, names and
neighbors follow their existing administrator-only write policy; they do not gain
a separate review workflow. Existing sessions, CSRF, validation and audit apply.

## Coverage

Counts describe file records, not guaranteed new rows in an existing database.

| Locality | Population | History | Heritage | Economy | Facilities | Names | Directed neighbors |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| سبسطية / Sabastiya | 1 | 1 | 1 | 1 | 2 | 1 | 0 |
| عصيرة الشمالية / Asira ash Shamaliya | 2 | 1 | 1 | 1 | 2 | 1 | 1 |
| بيت فوريك / Beit Furik | 2 | 1 | 1 | 1 | 2 | 1 | 2 |
| بيت دجن / Beit Dajan | 2 | 1 | 1 | 1 | 2 | 1 | 1 |
| بورين / Burin | 2 | 1 | 1 | 1 | 2 | 0 | 1 |
| عورتا / Awarta | 2 | 1 | 1 | 1 | 2 | 1 | 3 |
| عقربا / Aqraba | 1 | 1 | 1 | 1 | 2 | 0 | 0 |
| قريوت / Qaryut | 1 | 1 | 1 | 1 | 2 | 0 | 0 |
| قصرة / Qusra | 2 | 1 | 1 | 1 | 2 | 0 | 0 |
| طلوزة / Talluza | 2 | 1 | 1 | 1 | 2 | 1 | 1 |
| Total | 17 | 10 | 10 | 10 | 20 | 6 | 9 |

The file has one governorate specification, ten village profiles, 14 sources and
23 village-source evidence links. Seven profiles have reported elevations and total
land areas; all village/facility/heritage coordinates are null. Source URLs can
reuse references already present in the destination.

## Sources and scope

Sources were opened and read on **2026-12-05**. The JSON records URLs, source
organizations, relevant years, PDF page positions/sections and access dates. For
reviewed-content DTOs without a citation field, the description carries the citation.
`researchEvidence` retains SHA-256 fingerprints for the nine ARIJ PDFs; downloaded
third-party documents remain in ignored research output. Publication dates stay null
where an exact date was not established; a report year is not an invented January 1.

- [PCBS 2017 main indicators](https://www.pcbs.gov.ps/Downloads/book2498.pdf),
  table 5, printed/PDF pp.41–43: all ten are independent Nablus localities. Counts
  include estimated undercount according to the table footnote. Urban/rural is a
  statistical classification and does not establish current municipal legal status.
- ARIJ's original **2014** profiles, consulted in hosted copies:
  [Asira ash Shamaliya](https://www.palestineremembered.com/images/V2/Books/Arij/Nablus/Asira-al-Shamaliya/en/Asira%20ash%20Shamaliya_vp_en.pdf),
  [Beit Furik](https://www.palestineremembered.com/images/V2/Books/Arij/Nablus/Bayt-Furik/en/Bayt-Furik-vp-en.pdf),
  [Beit Dajan](https://www.palestineremembered.com/images/V2/Books/Arij/Nablus/Bayt-Dajan/en/Bayt-Dajan-vp-en.pdf),
  [Burin](https://www.palestineremembered.com/images/V2/Books/Arij/Nablus/Burin/en/Burin-vp-en.pdf),
  [Awarta](https://www.palestineremembered.com/images/V2/Books/Arij/Nablus/Awarta/en/Awarta-vp-en.pdf),
  [Aqraba including Yanun](https://www.palestineremembered.com/images/V2/Books/Arij/Nablus/Aqraba-Yanun/en/Aqraba-vp-en.pdf),
  [Qaryut including Jalud](https://www.palestineremembered.com/images/V2/Books/Arij/Nablus/Qaryut/en/Qaryut-vp-en.pdf),
  [Qusra](https://www.palestineremembered.com/images/V2/Books/Arij/Nablus/Qusra/en/Qusra-vp-en.pdf),
  [Talluza](https://www.palestineremembered.com/images/V2/Books/Arij/Nablus/Talluza/en/Talluza-vp-en.pdf).
  Council information generally dates to 2013; schools to 2011/2012. Population
  figures for 2007 are PCBS figures reported by ARIJ, not independently retrieved
  primary 2007 tables. Selected numeric values were checked on rendered pages:
  text extraction corrupts digits in several PDFs. PDF position is one-based and
  can differ from the printed page number.
- [WAFA on Sebastia, 2022-05-20](https://www.wafa.ps/pages/details/48277):
  location, agriculture, tourism and the museum's reopening in August 2021.
- [PalVision Sebastia needs report](https://palvision.ps/wp-content/uploads/2025/06/Sebastia-Report.pdf),
  pp.11 and 20–23: municipal context and services, including Ibn Sina medical
  centre. The download path indicates 2025/06; precise publication/interview dates
  were not established. It cites the municipality's 2023–2026 plan.
- [UNESCO Sebastia](https://whc.unesco.org/en/list/1809/): archaeological description
  and inscription record; [decision 48 COM 8B.3](https://whc.unesco.org/en/decisions/9154/).
  Property area, buffer zone and coordinates describe the heritage site, not the town.
- [WAFA, Nablus settlement overview](https://info.wafa.ps/pages/details/32462),
  section on Shilo: independent attribution of Khirbet Seilun to Qaryut; no landmark
  coordinates or aggregate boundary were substituted for a village centre.

## Limits and conflicting evidence

- All centre coordinates remain unknown. No geocoder was called to guess them.
- Aqraba/Yanun and Qaryut/Jalud are combined ARIJ study areas. Their 2007 totals,
  aggregate areas, elevation ranges and boundaries were withheld from individual
  locality fields. Only standalone 2017 PCBS totals were imported. Their economic
  summaries explicitly retain the report's combined scope. No Yanun/Jalud village
  was created. A self-neighbor in the Qaryut report was not imported.
- Sebastia has only the independently verified 2017 population record in this file.
  Its sources give different approximate distances and elevation descriptions;
  both distance accounts are retained, while elevation/total area remain null.
- Total areas in seven ARIJ profiles were converted from dunums to km², dividing
  by 1000. These are study areas under 2011 local-body boundaries, not built-up
  footprints, cadastral ownership totals or new measurements.
- Name-origin narratives are attributed, not presented as established etymology.
  Sebastia and Burin remain null where no reliable interpretation was established.
  Qusra's paragraph cites Yasid's council, a possible copy error; it was withheld.
- Administrative labels describe the dated source. Current municipal status was
  not independently verified. Qaryut's report uses inconsistent council/municipal
  terminology; that inconsistency is disclosed rather than silently resolved.
- Facilities are dated observations, not a current operational directory. Some
  names are descriptive Arabic translations rather than verified official signage.
  Historic mosques listed as heritage do not acquire a proven construction date.

## Verification

For an isolated PostgreSQL/application import and rerun, using a locally built
image containing the governorate operation:

```powershell
./scripts/test-village-data.ps1 -Image qaryati-nablus-check -DataFile ./docs/nablus-village-data.json
```

The test bootstraps starter-v1 and imports the previous enrichment first. It then
checks every pre-existing row by hash, verifies new record village/source bindings,
names, evidence, directed neighbors and PENDING review state, and compares whole
business/audit table hashes after a second import. PostgreSQL storage is temporary
tmpfs; cleanup removes only the test's own containers/network, never local volumes.

Executed on **2026-12-05**:

- The focused Maven package run passed 84 tests with no failures/errors/skips:
  `GovernorateCreationTest`, `CachingTest`, `VillageManagementTest`, `StarterImportTest`.
  The six governorate cases cover real-role sessions, CSRF, validation, identity
  conflicts, concurrent requests, cache eviction and rollback on audit failure.
- The isolated API import and rerun passed: all 67 content bindings, evidence,
  names and directed neighbors were checked; previous rows survived and the rerun
  created zero records/sources and changed no business/audit rows.
- Strict JSON/UTF-8/Arabic checks, in-file source/neighbor references, PowerShell
  syntax and local Markdown links/anchors passed. The starter and previous dataset,
  plus the six pre-existing card-related files, retained their original SHA-256 hashes.
- `npm run build` passed. Source HTML, built HTML and the local Vite response use
  `قريتي | Qaryati`. The existing print-card title override is unchanged.

These are focused checks, not a new application-wide test or performance run.
The isolated import/rerun also passed again against the final file after citation
corrections, with zero new sources/records and zero village updates on the rerun.

## Local development import — 2026-12-05

The operator used an existing administrator account locally and reported
`Import completed successfully`. The confirmed destination was `localhost:8080`
with `qaryati-db` / database `qaryati`, PostgreSQL host port 5433. The tested JAR
was installed into the existing local application container and the application
restarted, retaining its configuration and database. Seed/provision flags were
false; no development account was provisioned. A prior JAR copy and verification
artifacts remain in ignored `target/nablus/`.

Read-only checks after import confirmed:

- One new governorate and ten new village profiles. All ten belong to Nablus,
  have null centre coordinates, and appear in public
  `GET /api/v1/villages/search?governorateId=3&size=100` on this database. ID 3 is
  local to this database, not a portable identifier. The public governorate GET
  cache now includes Nablus.
- 67 new content rows: 17 population, ten history, ten heritage, ten economic
  activity and 20 facility records. Each has the intended village/source binding,
  PENDING status, no reviewer/time and one CREATE audit event.
- 13 new sources; the existing PCBS source was reused by URL. All 23 evidence
  links, six alternative names and nine directed neighbors resolve correctly.
- 129 new audit events: 97 CREATE events and 32 LINK events. No existing village
  UPDATE event was created. No review operation was performed.
- All **341 previously existing rows checked** across governorates, village
  profiles, sources, names, neighbors, evidence, content, audit, users and roles
  retained identical hashes. All eleven previous village identities survived,
  including the unrelated synthetic profile. No new users or roles were created.

The development import was executed once by the operator; rerun stability was
tested in isolation. No local data, Docker volume or schema was reset. The
previous ten-village enrichment, starter-v1 and existing village-card feature
remain unchanged. No commit or push was performed.

## Governorate creation API

`POST /api/v1/governorates` accepts `{ "nameAr": "نابلس", "nameEn": "Nablus" }`.
An authenticated ADMINISTRATOR session and CSRF token are required. Arabic name is
required; English is optional. Unsupported fields are rejected. A new row returns
201 with `id`, `nameAr`, `nameEn`; an unambiguous matching row returns 200 without
rewriting it or recording another CREATE event. Conflicting/ambiguous names return
409. Names are normalized for matching; stored display names are preserved.

Creation and its audit event share a transaction. Since the existing schema has no
unique governorate-name constraint, a short PostgreSQL table lock coordinates
matching/insertion with other writers; lock waiting is bounded to five seconds.
Business insertion uses JPA. The public governorate cache is evicted after commit.
The public GET array contract is unchanged. No new review or instructor requirement
is implied by this team import support operation.
