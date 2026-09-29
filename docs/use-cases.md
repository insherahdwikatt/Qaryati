
# Qaryati — Use Cases

**Project:** Qaryati — Palestinian Villages Knowledge Platform  
**Status:** Initial draft for team review  
**Basis:** `docs/requirements.md`

## 1. Purpose

This document describes the main interactions between users and the Qaryati backend. It translates the approved requirements baseline into use cases that will guide API design, database modeling, authorization, and testing.

Qaryati is API-centric. A frontend is not required, so the interactions below may be performed through documented REST API endpoints.

## 2. Actors

The following roles are proposed for discussion. Their exact permissions and verification workflow must be finalized by the team.

| Actor | Description |
| --- | --- |
| Visitor | An unauthenticated user who reads publicly available village information. |
| Contributor | An authenticated user who submits or edits information according to assigned permissions. |
| Verifier | An authorized user who reviews and verifies submitted information. |
| Administrator | An authorized user who manages permissions and performs restricted administrative actions. |
| External Geo Provider | A third-party mapping or geocoding API used by Qaryati. |

**Open decision:** The team must confirm whether Contributor, Verifier, and Administrator will be separate roles and define which operations each role may perform.

## 3. Use Cases

### UC-01 — Search and browse villages

**Primary actor:** Visitor  
**Related requirements:** FR-01, API-01

**Preconditions:**
- The API is available.
- Village records exist in the database.

**Main flow:**
1. The visitor submits a village search request.
2. The visitor may provide a name, filter criteria, sorting options, and pagination parameters.
3. The system validates the request parameters.
4. The system searches the stored village records.
5. The system returns the matching villages and pagination information.

**Alternative and failure flows:**
- If no villages match, the system returns an empty result set.
- If a filter, sort option, or pagination parameter is invalid, the system returns a structured validation error.

**Postconditions:** No village data is changed.

### UC-02 — View village details

**Primary actor:** Visitor  
**Related requirements:** FR-01, FR-02, FR-03, FR-04, FR-05, FR-07

**Preconditions:** The requested village exists.

**Main flow:**
1. The visitor requests a village by its identifier.
2. The system retrieves the village's identity and administrative information.
3. The system provides available geographic, population, historical, heritage, agricultural, economic, and facility information.
4. The system includes relevant source information where applicable.
5. The system returns the village details.

**Alternative and failure flows:**
- If the village does not exist, the system returns a structured not-found error.
- If some information is unavailable, the system represents it as missing rather than inventing a value.

**Postconditions:** No village data is changed.

**Design note:** The team will decide whether the details API returns all related information in one response or uses separate endpoints for large collections such as population history.

### UC-03 — Create a village record

**Primary actor:** Authorized Contributor or Administrator  
**Related requirements:** FR-01, FR-02, FR-07, API-01

**Preconditions:**
- The actor is authenticated.
- The actor has permission to create village records.

**Main flow:**
1. The actor submits a new village record with the required identity and administrative fields.
2. The system authenticates the actor and checks authorization.
3. The system validates the submitted data.
4. The system checks the applicable duplicate-record rules.
5. The system stores the village record.
6. The system records the important change in the audit history.
7. The system returns the created record and its identifier.

**Alternative and failure flows:**
- Missing or invalid required fields produce structured validation errors.
- Insufficient permissions produce an authorization error.
- A suspected duplicate is handled according to the team's duplicate-record policy.

**Postconditions:** A valid village record is stored, and its creation is auditable.

**Open decision:** Required fields, duplicate matching rules, and whether new records require verification.

### UC-04 — Update village information

**Primary actor:** Authorized Contributor, Verifier, or Administrator  
**Related requirements:** FR-01, FR-02, FR-05, FR-07, API-01

**Preconditions:**
- The actor is authenticated and authorized for the requested change.
- The village exists.

**Main flow:**
1. The actor retrieves the village record.
2. The actor submits changes to permitted fields.
3. The system validates the request and checks permissions.
4. The system applies the team's rules for incomplete or conflicting information.
5. The system saves the accepted changes.
6. The system records the actor, timestamp, and important modification in the audit history.
7. The system returns the updated record or its current review status.

**Alternative and failure flows:**
- Invalid fields produce validation errors.
- Unauthorized changes are rejected.
- Conflicting information is handled through the documented conflict policy and is not silently overwritten.

**Postconditions:** The accepted change is persisted and auditable.

**Open decision:** Whether edits become visible immediately or require verification.

### UC-05 — Add or update a population record

**Primary actor:** Authorized Contributor or Verifier  
**Related requirements:** FR-03, FR-07, DATA-01

**Preconditions:**
- The actor is authenticated and authorized.
- The related village exists.
- The actor has a source or reference for the population figure.

**Main flow:**
1. The actor selects a village.
2. The actor submits a population value, reference year or date, and source.
3. The system checks permissions and validates the submitted fields.
4. The system applies the defined consistency rules for dated population records.
5. The system stores the record without replacing unrelated historical records.
6. The system records the important change in the audit history.
7. The system returns the saved record or its review status.

**Alternative and failure flows:**
- Missing source, invalid date, or invalid population value produces a validation error.
- A conflicting figure for the same period is handled according to the documented conflict policy.
- An unauthorized request is rejected.

**Postconditions:** The population history contains the accepted dated record and its source.

**Open decision:** Whether multiple sourced population figures may coexist for the same reference year and how verified figures are identified.

### UC-06 — View population history

**Primary actor:** Visitor  
**Related requirements:** FR-03, API-01

**Preconditions:** The requested village exists.

**Main flow:**
1. The visitor requests the population history of a village.
2. The system retrieves the village's dated population records.
3. The system returns the values, reference dates or years, and source information.
4. The records are presented in a documented order.

**Alternative and failure flows:**
- If the village does not exist, the system returns a not-found error.
- If no population records exist, the system returns an empty collection.

**Postconditions:** No data is changed.

### UC-07 — Manage history, heritage, and landmarks

**Primary actor:** Authorized Contributor or Verifier  
**Related requirements:** FR-04, FR-07

**Preconditions:**
- The actor is authenticated and authorized.
- The related village exists.

**Main flow:**
1. The actor selects a village.
2. The actor submits or updates a historical overview, timeline entry, heritage item, cultural characteristic, or landmark.
3. The actor provides source metadata where applicable.
4. The system validates the information and checks permissions.
5. The system applies the defined verification and conflict rules.
6. The system saves the accepted information.
7. The system audits important modifications.

**Alternative and failure flows:**
- Invalid information produces a structured validation error.
- Conflicting historical claims follow the documented conflict policy.
- Unauthorized requests are rejected.

**Postconditions:** Accepted information is linked to the village, with applicable source and audit metadata.

### UC-08 — Manage agriculture, economy, and public facilities

**Primary actor:** Authorized Contributor or Administrator  
**Related requirements:** FR-05, FR-07

**Preconditions:**
- The actor is authenticated and authorized.
- The related village exists.

**Main flow:**
1. The actor selects a village.
2. The actor submits or updates information about crops, agricultural products, crafts, industries, economic characteristics, or selected public facilities.
3. The system validates the submitted information.
4. The system checks the actor's permissions.
5. The system stores the accepted changes.
6. The system audits important modifications.

**Alternative and failure flows:**
- Invalid input produces a validation error.
- Unauthorized requests are rejected.

**Postconditions:** The village's community-context information is updated.

**Scope note:** Public facilities are informational records. Managing municipal complaints or service requests is outside the project scope.

### UC-09 — Retrieve geographic information through an external API

**Primary actor:** Authorized user or internal system operation, depending on the final API design  
**Supporting actor:** External Geo Provider  
**Related requirements:** FR-02, FR-06

**Preconditions:**
- A provider has been configured.
- The system has sufficient location information to make a request.

**Main flow:**
1. A permitted operation requests geographic information for a village.
2. The system checks whether suitable information is already available or cached.
3. If needed, the system calls the configured provider through its integration interface.
4. The system processes the provider response and validates relevant data.
5. The system returns the geographic result or makes it available for an authorized update.

**Alternative and failure flows:**
- A provider timeout or failure is handled without crashing the application.
- The system follows its documented retry and rate-limit policies.
- An unusable provider response produces a controlled error or documented fallback.

**Postconditions:** The system has handled the external request safely; persistence of returned data depends on the final integration workflow.

**Open decision:** Provider selection, caching, retry settings, and whether returned coordinates require review before being stored.

### UC-10 — Verify or reject submitted information

**Primary actor:** Verifier or Administrator, subject to the final role model  
**Related requirements:** FR-07

**Preconditions:**
- The actor is authenticated and authorized.
- Information requiring review exists.

**Main flow:**
1. The actor retrieves information awaiting review.
2. The actor examines the submitted value and its source information.
3. The actor chooses an allowed verification outcome.
4. The system checks permissions and validates the requested transition.
5. The system records the outcome, actor, and timestamp.
6. The system updates the information's review status according to the approved workflow.

**Alternative and failure flows:**
- Unauthorized review actions are rejected.
- Invalid status transitions are rejected.
- Conflicting evidence follows the documented conflict policy.

**Postconditions:** The review outcome is recorded and auditable.

**Open decision:** Exact review statuses, rejection reasons, and whether a contributor may verify their own submission.

### UC-11 — Manage user permissions

**Primary actor:** Administrator  
**Related requirements:** FR-07, NFR-02

**Preconditions:**
- The administrator is authenticated.
- The administrator has permission to manage user access.

**Main flow:**
1. The administrator selects a user.
2. The administrator requests an allowed permission or role change.
3. The system validates the request and checks authorization.
4. The system saves the change.
5. The system audits the important permission modification.

**Alternative and failure flows:**
- Unauthorized changes are rejected.
- Invalid roles or permission assignments produce a structured error.

**Postconditions:** The user's effective permissions reflect the accepted change.

**Open decision:** Exact roles, role-assignment restrictions, and account-management endpoints.

## 4. Cross-cutting rules

The following rules apply to relevant use cases:

- Public read operations and protected write operations must follow the finalized authorization policy.
- Requests must be validated, and failures must use a consistent structured error format.
- Important changes must be auditable with an actor and timestamp.
- Population and applicable historical information must retain source metadata.
- Missing information must not be presented as verified fact.
- Conflicting evidence must follow a documented policy rather than being silently overwritten.
- External provider failures must not crash the application.
- Related multi-step database updates must use appropriate transaction boundaries.

## 5. Traceability

| Requirement | Main use cases |
| --- | --- |
| FR-01 — Village identity and administration | UC-01, UC-02, UC-03, UC-04 |
| FR-02 — Geography and location | UC-02, UC-03, UC-04, UC-09 |
| FR-03 — Population history | UC-02, UC-05, UC-06 |
| FR-04 — History, heritage, and landmarks | UC-02, UC-07 |
| FR-05 — Agriculture, economy, and community | UC-02, UC-08 |
| FR-06 — External API integration | UC-09 |
| FR-07 — Provenance, permissions, and audit | UC-03, UC-04, UC-05, UC-07, UC-08, UC-10, UC-11 |
| API-01 — REST interface | All API-facing use cases |
| DATA-01 — Relational data | All use cases that read or modify persisted data |

## 6. Decisions required before implementation

The team must confirm:

1. The exact roles and permissions for create, edit, verify, and remove operations.
2. The verification workflow and allowed status transitions.
3. The strategy for incomplete, duplicate, and conflicting records.
4. Required fields and validation rules for each resource.
5. The authentication mechanism and session or token lifecycle.
6. The external geo provider and its timeout, retry, caching, and rate-limit policies.
7. The final REST endpoints, request/response DTOs, and error contracts.
8. The transaction boundaries for multi-step changes.

These are open design decisions, not finalized behavior.
