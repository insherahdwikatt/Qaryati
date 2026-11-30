
param(
    [Parameter(Mandatory = $true)]
    [ValidateSet('Export', 'Import')]
    [string]$Mode,

    [switch]$ReplaceDescriptions,

    [string]$BaseUrl = 'http://localhost:8080/api/v1'
)

$ErrorActionPreference = 'Stop'

$base = $BaseUrl.TrimEnd('/')

$file = Join-Path $PSScriptRoot '../docs/meera-public-village-data.json'

$utf8 = New-Object System.Text.UTF8Encoding($false)

$modules = @(
    'population-records',
    'history-entries',
    'heritage-items',
    'economic-activities',
    'facilities'
)

$jar = New-Object Microsoft.PowerShell.Commands.WebRequestSession

# ========================================
# API HELPERS
# ========================================

function Get-Q($path, $session = $null) {

    $options = @{
        Uri = "$base$path"
        UseBasicParsing = $true
        ErrorAction = 'Stop'
    }

    if ($null -ne $session) {
        $options.WebSession = $session
    }

    $response = Invoke-WebRequest @options

    $json = [System.Text.Encoding]::UTF8.GetString(
        $response.RawContentStream.ToArray()
    )

    $parsed = ConvertFrom-Json -InputObject $json

    foreach ($item in $parsed) {
        Write-Output $item
    }
}

function Get-Governorates {

    $items = @(Get-Q '/governorates')

    foreach ($item in $items) {

        if (
            $item.PSObject.Properties['value'] -and
            -not $item.PSObject.Properties['id']
        ) {
            foreach ($g in $item.value) {
                Write-Output $g
            }
        } else {
            Write-Output $item
        }
    }
}

function Get-All($path, $session = $null) {

    $page = 0

    do {

        $data = Get-Q "${path}?page=$page&size=100" $session

        foreach ($item in $data.content) {
            if ($null -ne $item) {
                Write-Output $item
            }
        }

        $page++

    } while ($page -lt $data.totalPages)
}

function Write-Q($path, $method, $body) {

    $csrf = Get-Q '/auth/csrf' $jar

    $headers = @{}
    $headers[$csrf.headerName] = $csrf.token

    $bytes = $utf8.GetBytes(
        ($body | ConvertTo-Json -Depth 30)
    )

    $response = Invoke-WebRequest `
        -Uri "$base$path" `
        -Method $method `
        -WebSession $jar `
        -Headers $headers `
        -ContentType 'application/json; charset=utf-8' `
        -Body $bytes `
        -UseBasicParsing

    if ($response.StatusCode -eq 204) {
        return
    }

    $json = $utf8.GetString(
        $response.RawContentStream.ToArray()
    )

    ConvertFrom-Json -InputObject $json
}

function Get-Fields($object, $fields) {

    $result = @{}

    foreach ($field in $fields) {
        $result[$field] = $object.$field
    }

    return $result
}

# ========================================
# ADMINISTRATOR LOGIN
# ========================================

$credential = Get-Credential `
    -Message 'Qaryati administrator account'

$csrf = Get-Q '/auth/csrf' $jar

$headers = @{}
$headers[$csrf.headerName] = $csrf.token

$loginBody = @{
    username = $credential.UserName
    password = $credential.GetNetworkCredential().Password
}

try {

    $profile = Invoke-RestMethod `
        "$base/auth/login" `
        -Method Post `
        -WebSession $jar `
        -Headers $headers `
        -ContentType 'application/x-www-form-urlencoded' `
        -Body $loginBody

} finally {

    $credential = $null
    $loginBody = $null
}

try {

    if ($profile.roles -notcontains 'ADMINISTRATOR') {
        throw 'Administrator privileges are required.'
    }

    # ========================================
    # EXPORT
    # ========================================

    if ($Mode -eq 'Export') {

        $villages = @(Get-All '/villages')
        $governorates = @(Get-Governorates)

        if ($governorates.Count -eq 0) {
            throw 'No governorates found.'
        }

        foreach ($g in $governorates) {

            if ($null -eq $g.id -or -not $g.nameAr) {
                throw 'Invalid governorate structure.'
            }
        }

        $sourceMap = @{}

        $villageData = @(

            foreach ($village in $villages) {

                $entry = @{
                    village = $village
                }

                foreach ($module in $modules) {

                    # Public approved records only.

                    $records = @(
                        Get-All "/villages/$($village.id)/$module"
                    )

                    $entry[$module] = $records

                    foreach ($record in $records) {

                        if ($null -ne $record.source.id) {

                            $key = [string]$record.source.id

                            if (-not $sourceMap.ContainsKey($key)) {

                                $sourceMap[$key] = Get-Q `
                                    "/sources/$key" $jar
                            }
                        }
                    }
                }

                $entry
            }
        )

        $sources = @(
            foreach ($key in $sourceMap.Keys) {
                $sourceMap[$key]
            }
        )

        $export = @{
            schemaVersion = 1
            exportedAt = (Get-Date -Format 'yyyy-MM-dd')
            governorates = $governorates
            sources = $sources
            villages = $villageData
        }

        $json = $export | ConvertTo-Json -Depth 30

        [System.IO.File]::WriteAllText(
            [System.IO.Path]::GetFullPath($file),
            $json,
            $utf8
        )

        Write-Host ''
        Write-Host 'Export completed successfully.' `
            -ForegroundColor Green

        Write-Host "Governorates: $($governorates.Count)"
        Write-Host "Villages: $($villages.Count)"
        Write-Host "Sources: $($sources.Count)"
        Write-Host "File: $file"

        return
    }

    # ========================================
    # IMPORT
    # ========================================

    if (-not (Test-Path $file)) {
        throw 'Dataset file not found.'
    }

    $data = Get-Content $file -Raw -Encoding UTF8 |
        ConvertFrom-Json

    if ($data.schemaVersion -ne 1) {
        throw 'Unsupported dataset format. Export again first.'
    }

    # Normalize governorate array.

    $datasetGovernorates = @(

        foreach ($g in $data.governorates) {

            if (
                $g.PSObject.Properties['value'] -and
                -not $g.PSObject.Properties['id']
            ) {

                foreach ($item in $g.value) {
                    Write-Output $item
                }

            } else {

                Write-Output $g
            }
        }
    )

    if ($datasetGovernorates.Count -eq 0) {
        throw 'Dataset has no governorates.'
    }

    # Validate unsupported population revisions.

    foreach ($entry in $data.villages) {

        foreach ($record in $entry.'population-records') {

            if ($record.revision -gt 0) {
                throw 'Population corrections require separate migration.'
            }
        }
    }

    $existingGovernorates = @(Get-Governorates)
    $existingVillages = @(Get-All '/villages' $jar)

    $governorateIds = @{}
    $villageIds = @{}
    $sourceIds = @{}

    $createdRecords = 0
    $updatedVillages = 0
    $createdSources = 0
    $skipped = 0

    # ========================================
    # MAP GOVERNORATES
    # ========================================

    foreach ($g in $datasetGovernorates) {

        if ($null -eq $g.id -or -not $g.nameAr) {
            throw 'Invalid governorate in dataset. Export again.'
        }

        $matches = @(

            $existingGovernorates | Where-Object {

                $_.nameAr -eq $g.nameAr -or
                (
                    $g.nameEn -and
                    $_.nameEn -eq $g.nameEn
                )
            }
        )

        if ($matches.Count -ne 1) {
            throw "Governorate missing or ambiguous: $($g.nameEn). Run starter import first."
        }

        $governorateIds[[string]$g.id] = $matches[0].id

        Write-Host "Governorate matched: $($g.nameEn)"
    }

    # ========================================
    # MAP VILLAGES
    # ========================================

    foreach ($entry in $data.villages) {

        $v = $entry.village

        $targetGovernorate = `
            $governorateIds[[string]$v.governorateId]

        if ($null -eq $targetGovernorate) {
            throw "Missing governorate mapping for $($v.nameEn)"
        }

        $matches = @(

            $existingVillages | Where-Object {

                $_.governorateId -eq $targetGovernorate -and

                (
                    $_.nameAr -eq $v.nameAr -or

                    (
                        $v.nameEn -and
                        $_.nameEn -eq $v.nameEn
                    )
                )
            }
        )

        if ($matches.Count -ne 1) {
            throw "Village missing or ambiguous: $($v.nameEn). Run starter import first."
        }

        $villageIds[[string]$v.id] = $matches[0].id

        Write-Host "Village matched: $($v.nameEn)"
    }

    # ========================================
    # IMPORT SOURCES
    # ========================================

    $existingSources = @(Get-All '/sources' $jar)

    $sourceFields = @(
        'title',
        'sourceType',
        'authorOrOrganization',
        'url',
        'publicationDate',
        'citationDetails'
    )

    foreach ($source in $data.sources) {

        $matches = @(

            $existingSources | Where-Object {

                if ($source.url -and $_.url) {

                    $_.url.TrimEnd('/') -ceq `
                        $source.url.TrimEnd('/')

                } elseif (
                    -not $source.url -and
                    -not $_.url
                ) {

                    $_.title -eq $source.title

                } else {

                    $false
                }
            }
        )

        if ($matches.Count -gt 1) {
            throw "Ambiguous source: $($source.title)"
        }

        if ($matches.Count -eq 1) {

            $sourceIds[[string]$source.id] = $matches[0].id

        } else {

            $sameTitle = @(

                $existingSources | Where-Object {
                    $_.title -eq $source.title
                }
            )

            if ($sameTitle.Count -gt 0) {
                throw "Source title conflict: $($source.title)"
            }

            $payload = Get-Fields $source $sourceFields

            $result = Write-Q '/sources' 'POST' $payload

            $sourceIds[[string]$source.id] = $result.id

            $existingSources += $result

            $createdSources++

            Write-Host "Source added: $($source.title)"
        }
    }

    # ========================================
    # FIELD DEFINITIONS
    # ========================================

    $villageFields = @(
        'nameAr',
        'nameEn',
        'governorateId',
        'nameOrigin',
        'localAffiliation',
        'locationDescription',
        'latitude',
        'longitude',
        'elevationM',
        'landAreaKm2'
    )

    $enrichmentFields = @(
        'nameOrigin',
        'localAffiliation',
        'locationDescription',
        'latitude',
        'longitude',
        'elevationM',
        'landAreaKm2'
    )

    $recordFields = @{

        'population-records' = @(
            'populationValue',
            'referenceYear',
            'referenceDate',
            'comparisonContext',
            'citationDetails'
        )

        'history-entries' = @(
            'entryType',
            'title',
            'description',
            'eventYear',
            'eventDate'
        )

        'heritage-items' = @(
            'name',
            'itemType',
            'description',
            'latitude',
            'longitude'
        )

        'economic-activities' = @(
            'name',
            'activityType',
            'description'
        )

        'facilities' = @(
            'name',
            'facilityType',
            'description',
            'latitude',
            'longitude'
        )
    }

    # ========================================
    # ENRICH VILLAGES
    # ========================================

    foreach ($entry in $data.villages) {

        $v = $entry.village

        $id = $villageIds[[string]$v.id]

        Write-Host ''
        Write-Host "Processing $($v.nameEn)" `
            -ForegroundColor Cyan

        $current = Get-Q "/villages/$id" $jar

        $payload = Get-Fields $current $villageFields

        $changed = $false

        foreach ($field in $enrichmentFields) {

            if (
                [string]::IsNullOrWhiteSpace(
                    [string]$v.$field
                )
            ) {
                continue
            }

            $missing = [string]::IsNullOrWhiteSpace(
                [string]$current.$field
            )

            $replace = (
                $ReplaceDescriptions -and
                $field -eq 'locationDescription'
            )

            if ($missing -or $replace) {

                if (
                    [string]$payload[$field] -cne
                    [string]$v.$field
                ) {

                    $payload[$field] = $v.$field

                    $changed = $true
                }

            } elseif (
                [string]$current.$field -cne
                [string]$v.$field
            ) {

                Write-Warning `
                    "Preserving existing $field for $($v.nameEn)"
            }
        }

        if ($changed) {

            $null = Write-Q "/villages/$id" 'PUT' $payload

            $updatedVillages++

            Write-Host 'Village details updated.'
        }

        # ========================================
        # IMPORT VILLAGE RECORDS
        # ========================================

        foreach ($module in $modules) {

            $path = "/villages/$id/$module"

            $existingRecords = @(Get-All $path $jar)

            foreach ($record in $entry.$module) {

                $sourceId = $sourceIds[[string]$record.source.id]

                if ($null -eq $sourceId) {
                    throw "Missing source for record in $module"
                }

                $body = Get-Fields $record ($recordFields[$module])

                $body.sourceId = $sourceId

                # Find existing record.

                switch ($module) {

                    'population-records' {

                        $matches = @(

                            $existingRecords | Where-Object {

                                $_.source.id -eq $sourceId -and

                                $_.referenceYear -eq
                                    $record.referenceYear -and

                                $_.referenceDate -eq
                                    $record.referenceDate -and

                                $_.comparisonContext -ceq
                                    $record.comparisonContext
                            }
                        )

                        if (
                            $matches.Count -gt 0 -and

                            $matches[0].populationValue -ne
                                $record.populationValue
                        ) {

                            throw "Population conflict in $($v.nameEn)"
                        }
                    }

                    'history-entries' {

                        $matches = @(

                            $existingRecords | Where-Object {

                                $_.source.id -eq $sourceId -and
                                $_.title -eq $record.title
                            }
                        )
                    }

                    default {

                        $matches = @(

                            $existingRecords | Where-Object {

                                $_.source.id -eq $sourceId -and
                                $_.name -eq $record.name
                            }
                        )
                    }
                }

                if ($matches.Count -gt 1) {

                    throw "Ambiguous record in $module for $($v.nameEn)"
                }

                if ($matches.Count -eq 1) {

                    $skipped++

                    if (
                        $module -ne 'population-records' -and

                        $matches[0].description -cne
                            $record.description
                    ) {

                        Write-Warning 'Existing record differs; preserved.'
                    }

                    continue
                }

                # Create new record through the API.
                # New records remain pending review.

                $result = Write-Q $path 'POST' $body

                $existingRecords += $result

                $createdRecords++

                Write-Host "Imported: $module"
            }
        }
    }

    # ========================================
    # RESULTS
    # ========================================

    Write-Host ''

    Write-Host 'Import completed successfully.' `
        -ForegroundColor Green

    Write-Host "Updated villages: $updatedVillages"
    Write-Host "Created sources: $createdSources"
    Write-Host "Created records: $createdRecords"
    Write-Host "Skipped existing records: $skipped"

    Write-Host ''
    Write-Host 'New evidence requires independent review.'

} finally {

    # ========================================
    # LOGOUT
    # ========================================

    try {

        $csrf = Get-Q '/auth/csrf' $jar

        $headers = @{}
        $headers[$csrf.headerName] = $csrf.token

        $null = Invoke-WebRequest `
            "$base/auth/logout" `
            -Method Post `
            -WebSession $jar `
            -Headers $headers `
            -UseBasicParsing

    } catch {

        Write-Warning 'Could not close the session.'
    }
}
