# Enrichment of the ten curated villages

For the separate ten Nablus localities and their explicit import command, see
[Nablus enrichment](nablus-village-data.md). The previous dataset below is unchanged.

## Authoritative files and import

`docs/meera-public-village-data.json` is the authoritative **additive enrichment
input** for the ten villages. It retains the earlier public export's records and
adds researched material on 2026-12-05. Its numeric IDs are file-local references,
not IDs to write into another database. `exportedAt` describes the original export;
`enrichedOn` describes the additions. Historical APPROVED snapshots in the file do
not transfer approval: the importer whitelists business fields and POSTs new claims
through the existing API, which creates them PENDING.

`src/main/resources/starter/palestinian-villages-v1.json` remains the unchanged,
minimal bootstrap dataset. Its receipt/hash contract is preserved. Run its existing
explicit command first only when initializing a database; do not edit its key/hash
to force an update. See [starter-data.md](starter-data.md).

Once the intended local application/database is confirmed, use an existing
ADMINISTRATOR account at the local credential prompt:

```powershell
./scripts/village-data.ps1 -Mode Import -BaseUrl http://localhost:8080/api/v1
```

No credentials belong in Git or chat. No account is provisioned by this command.
Do not pass `-ReplaceDescriptions` for a preservation import. The default fills
only missing village fields; existing descriptions, citations, sources, content,
actors and review states remain intact. Existing matching sources/records are reused.
Names, directed neighbors and evidence links are added only when absent. Reverse
neighbors and settlements outside the ten villages are not created automatically;
other surrounding places remain in the sourced location descriptions.

For village geography, the importer fills a latitude or longitude only while the
current API value is missing. Existing valid or manually reviewed coordinates are
preserved. Coordinate provenance remains an API/audit concern; the enrichment JSON
is a reviewable input and must not be used to relabel or replace that provenance.

The source URL identifies a source; a matching title with the same organization
but a different URL stops for reconciliation. Different organizations may legitimately
publish documents with the same title. Ambiguous village/governorate/record matches
stop rather than choose one. Source, village and claim mutations use existing APIs,
CSRF, permissions, validation and audit. There are no direct business-table writes.
Only known 429 denials are retried with Retry-After; uncertain failed POSTs are not
retried automatically. API writes commit separately: a failure can leave a partial
import; resolve the error and rerun. This is not a cross-request transaction and
must not be run concurrently by multiple importers.

`-DataFile` can select a checked copy; `-Credential` accepts an in-memory PSCredential
for automation/testing. Export mode still writes the selected file: export to a
**different path**, for example `-DataFile target/local-village-export.json`, to avoid
replacing the curated enrichment input with a database snapshot.

## Coverage

Numbers below are **new records added to the existing shared file**, not promises
about how many rows any local database will insert. Existing source-backed records
are preserved. Each village now has population records for both 2007 and 2017.

| Village | Population | History | Heritage | Economy | Facilities | Names | Directed neighbors |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| بتير | 1 | 1 | 1 | 1 | 2 | 0 | 2 |
| أرطاس | 0 | 1 | 1 | 1 | 2 | 1 | 0 |
| نحالين | 2 | 1 | 1 | 1 | 2 | 0 | 1 |
| حوسان | 1 | 1 | 1 | 1 | 2 | 0 | 3 |
| وادي فوكين | 2 | 1 | 1 | 1 | 2 | 0 | 2 |
| الولجة | 1 | 1 | 1 | 1 | 2 | 1 | 2 |
| عين قينيا | 2 | 1 | 1 | 1 | 2 | 2 | 0 |
| عابود | 2 | 1 | 1 | 1 | 2 | 1 | 0 |
| دورا القرع | 1 | 1 | 1 | 1 | 2 | 1 | 0 |
| رأس كركر | 2 | 1 | 1 | 1 | 2 | 0 | 0 |
| Total new | 14 | 10 | 10 | 10 | 20 | 6 | 10 |

The resulting file contains 13 sources, 10 village profiles, 20 population claims,
13 history entries, 14 heritage items, 15 economic activities and 22 facilities.
There are ten village evidence specifications. Eight ARIJ source records were
added to the previous file. Database source counts can differ because the starter
also contains other references, which are never removed.

## Sources and interpretation

All ten ARIJ PDFs were downloaded and read, including location/history, population,
education/health and economic/agricultural sections. ARIJ is the author; Palestine
Remembered hosts the consulted copies. The misleading Jerusalem mirror directory
for Battir/Al Walaja does not change their governorate: the report body identifies
Bethlehem. Source records contain URLs and citations; researchEvidence stores PDF
SHA-256 fingerprints, access date and publication year. Raw copyrighted PDFs stay
in ignored research output, not Git.

- [Battir, ARIJ 2010](https://www.palestineremembered.com/images/V2/Books/Arij/Jerusalem/Battir/en/Battir-vp-en.pdf)
- [Artas, ARIJ 2010](https://www.palestineremembered.com/images/V2/Books/Arij/Bethlehem/Artas/en/Artas-vp-en.pdf)
- [Nahhalin, ARIJ 2010](https://www.palestineremembered.com/images/V2/Books/Arij/Bethlehem/Nahhalin/en/Nahhalin-vp-en.pdf)
- [Husan, ARIJ 2010](https://www.palestineremembered.com/images/V2/Books/Arij/Bethlehem/Husan/en/Husan-vp-en.pdf)
- [Wadi Fukin, ARIJ 2010](https://www.palestineremembered.com/images/V2/Books/Arij/Bethlehem/Wadi-Fukin/en/Wadi-Fukin-vp-en.pdf)
- [Al Walaja, ARIJ 2010](https://www.palestineremembered.com/images/V2/Books/Arij/Jerusalem/al-Walaja-al-Jadeida/en/al-Walaja-al-Jadeida-vp-en.pdf)
- [Ein Qiniya, ARIJ 2012](https://www.palestineremembered.com/images/V2/Books/Arij/Ramallah/Ayn-Kinya/en/Ayn-Kinya-vpen.pdf)
- [Aboud, ARIJ 2012](https://www.palestineremembered.com/images/V2/Books/Arij/Ramallah/Abud/en/Abud_vp_en.pdf)
- [Dura Al-Qari, ARIJ 2012](https://www.palestineremembered.com/images/V2/Books/Arij/Ramallah/Dura-al-Qari/en/Dura-al-Qari-vp-en.pdf)
- [Ras Karkar, ARIJ 2012](https://www.palestineremembered.com/images/V2/Books/Arij/Ramallah/Ras-Karkar/en/Ras-Karkar-vp-en.pdf)
- [PCBS, PHC 2017 main indicators](https://www.pcbs.gov.ps/Downloads/book2498.pdf), tables 8/11, printed/PDF pp.47–49 and 53–54. Totals include actually counted residents and estimated undercount; locality codes identify geographic units. Table columns were checked against rendered pages.
- [UNESCO Battir](https://whc.unesco.org/en/list/1492/), description, Outstanding Universal Value and inscription date; used for the 2014 event and traditional terrace agriculture.

Record descriptions/citations identify sections and PDF page positions (1-based,
which need not equal a report's printed pagination). Existing export records and
citations remain historical; they were not silently rewritten. Newly summarized
Arabic text is original paraphrasing. The 2007 figures are PCBS census figures as
reported by ARIJ; the primary 2007 tables were not independently retrieved.

## Gaps and differences retained

- Village-centre coordinates remain null. Map grid ticks, landmark coordinates and
  UNESCO property coordinates were not substituted. Facility/heritage points are
  also unknown. No zeros or invented coordinates were inserted.
- Elevations are reported ARIJ values, not modern survey measurements. Nine total
  village land areas are converted from dunums to km² (divide by 1000), not from
  built-up areas. For Battir, the area paragraph is followed by a table labelled
  Wadi Rahhal; the ambiguous value was withheld. Existing local area values survive.
- Administrative descriptions explicitly refer to the 2010/2012 reports; current
  municipal status was not established. Facilities reflect 2008/2009 or 2010/2011
  observations, not a guarantee that they operate today. No current opening hours,
  service availability or comprehensive inventory is claimed.
- Battir and Husan have competing name-origin narratives. Artas's report has an
  unclear language attribution. These are attributed accounts, not settled etymology.
- Al Walaja's post-1948 locality/land area is not its entire pre-1948 territory.
  The Badawi olive tree is documented without importing an unverified age or an
  assertion that it is the world's oldest tree.
- Ein Qiniya has 763 in the ARIJ-reported 2007 record and 721 in PCBS 2017. Both
  dated records remain; no demographic trend or unchanged-boundary assumption is
  inferred. None of the 2017 figures is a current 2026 population estimate.
- Additional historical events, reliable current administration/facilities,
  independent etymological studies and verified centre coordinates remain useful
  follow-up research. A module's presence does not imply complete local content.

## Reproducible isolated check

```powershell
./scripts/test-village-data.ps1
```

The check uses the existing application image and PostgreSQL 17 in uniquely named
isolated containers/network. PostgreSQL data uses tmpfs; no development volume is
removed or reset. It runs the actual starter command and API importer, introduces
an existing local field to protect, verifies every file record's village/source
binding and PENDING review state, and compares all business/audit tables after a
second import. Test credentials exist only for that disposable environment.

## Executed verification — 2026-12-05

- Strict UTF-8 decoding, Arabic text checks and JSON parsing passed. All original
  source objects and all 20 previously exported content records were retained.
- Source and neighbor references resolve within the file; no village-centre or
  landmark coordinates were fabricated. Historical and new review snapshots remain
  distinct from the API write payloads.
- The actual PowerShell importer was run on isolated PostgreSQL 17/application
  containers, then rerun. All 84 file content records were matched to the correct
  village/source; evidence links, six names and ten directed neighbors were checked.
  An existing local village value survived. All reviewed-content records remained
  PENDING with no reviewer attribution.
- The rerun created zero sources/records, updated zero villages and left hashes of
  all checked business/audit tables unchanged. The same full check passed with the
  default 60-write/minute limit; 46 observed rate-limit waits respected Retry-After.
- Both PowerShell files parsed without syntax errors; git diff --check passed.
  No Java production code, migrations or application test sources were changed;
  no application-wide test-suite run is claimed.

The initial isolated attempt stopped safely on two different organizations using
“Battir Village Profile” as a title. Matching was corrected to distinguish the
organization before the successful runs. An attempted hidden local credential
prompt failed before importing; the operator was given the explicit local command.
The completed local results are recorded separately below.

## Local development import — 2026-12-05

The operator confirmed `localhost:8080` and `qaryati-db` / database `qaryati`
(host PostgreSQL port 5433) as the intended development environment. Public API
village IDs were compared with the database before importing. The operator then
ran the importer locally with an existing administrator account and reported
`Import completed successfully`; credentials were not supplied in chat.

Read-only post-import checks confirmed:

- 62 new content rows: 12 population, 10 history, 10 heritage, 10 economic activity
  and 20 facility records. All are PENDING, without reviewer/time, and each has
  its own CREATE audit event. No review operation was performed.
- Three new sources, three village-source links, six names and ten directed
  neighbors; eight existing village profiles have UPDATE audit events.
- 92 new audit events. The 145 previously existing rows checked across sources,
  links, names/neighbors, content and audit retained identical hashes; none was
  changed/deleted. All eleven pre-existing village identities, including the
  unrelated synthetic village, remained present with the same names and IDs.
- All 84 file content records, ten evidence specifications, six names and ten
  directed neighbor links resolve to the intended local villages and sources.
- Local totals are 18 sources, 24 population, 13 history, 14 heritage, 15 economy,
  22 facilities and 181 audit rows. Counts include preserved unrelated local data.

New population rows per village: Battir 1, Artas 0, Nahhalin 1, Husan 1,
Wadi Fukin 2, Al Walaja 1, Ein Qiniya 2, Aboud 1, Dura Al-Qari 1, Ras Karkar 2.
Every village gained one history, one heritage, one economy and two facility rows.
The smaller local population/source increments reflect already existing matches,
not omitted import content. Local approvals were retained, not copied from Git.

The local database was imported once by the operator and verified read-only.
Rerun idempotency was exercised on the isolated database, not claimed as a second
local import. No development account was provisioned and no development container,
volume or schema was reset. No commit, push or branch switch was performed.

