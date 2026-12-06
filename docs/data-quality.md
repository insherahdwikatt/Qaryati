# Intelligent Village Data Quality Engine

## Overview

The Data Quality Engine provides automated and explainable analysis of the coverage of Palestinian village information.

It helps public users understand the availability of approved evidence and allows administrators to identify documentation gaps and prioritize further data collection and review.

## Coverage Algorithm

The engine evaluates six equally weighted dimensions:

- Geography
- Population
- History
- Heritage
- Economy
- Public Facilities

The geography dimension is covered when both coordinates are available.

Each remaining dimension is covered when at least one workflow-managed, approved evidence record exists.

Coverage percentage is calculated as:

Coverage = (Covered dimensions / Total dimensions) × 100

Individual village percentages are rounded to the nearest integer. The overall report calculates coverage from the unrounded dimension totals and rounds the result to one decimal place.

## REST API

| Endpoint | Access |
|---|---|
| GET /api/v1/villages/{id}/data-quality | Public |
| GET /api/v1/admin/data-quality/report | Administrator |

## Administrative Report

The report includes:

- Total number of visible villages.
- Overall average coverage.
- Villages with complete and incomplete coverage.
- Missing evidence categories.
- Village prioritization based on ascending coverage.

## Architecture

The feature is organized into an independent dataquality package containing controllers, services, response DTOs, a calculation component and a reporting repository.

The calculator is independent of persistence logic and can be tested without a database.

The individual analysis reuses existing JPA repositories. The administrative report uses a single SQL query with common table expressions and grouped aggregations to avoid per-village database queries.

No database schema changes are required.

## Security and Data Integrity

The individual analysis includes only publicly available evidence.

Pending, rejected and unmanaged legacy evidence is excluded. The synthetic demonstration village is excluded from both analysis endpoints.

The administrative report is protected by explicit HTTP authorization and method-level authorization.

The feature is read-only and does not modify village information or automatically approve records.

## Limitations

Coverage does not guarantee factual accuracy, completeness within a category, source reliability or data freshness.

Historical population records contribute to population evidence coverage and are not interpreted as current population estimates.

A missing dimension may indicate unavailable evidence or evidence that has not yet been approved.

Equal weights are a documented design choice and may be reconsidered as requirements evolve.

The administrative report currently covers the full visible village catalog without pagination.

## Testing

Testing includes independent calculator unit tests and PostgreSQL-backed integration tests for evidence visibility, coverage calculations, missing villages, demonstration village exclusion and access control.

## Creative Contribution

The feature transforms existing village records into actionable, explainable insights without relying on external AI services.

It combines cross-module analytics, automated data gap identification, prioritization and decision support while preserving the existing evidence review workflow.