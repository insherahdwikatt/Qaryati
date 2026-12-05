param(
    [string]$Image = 'qaryati-app:latest',
    [string]$DataFile = (Join-Path $PSScriptRoot '../docs/meera-public-village-data.json')
)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$tag = 'qaryati-data-check-' + [Guid]::NewGuid().ToString('N').Substring(0,10)
$db = "$tag-db"
$app = "$tag-app"
$password = [Guid]::NewGuid().ToString('N')
$userName = 'isolated-import-admin'
$credential = [pscredential]::new($userName, (ConvertTo-SecureString $password -AsPlainText -Force))
function D([string[]]$Arguments) {
    $result = & docker @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Docker operation failed: $($Arguments[0])" }
    return $result
}
function Sql([string]$query) {
    return (D @('exec',$db,'psql','-U','qaryati','-d','qaryati','-At','-c',$query)) -join "`n"
}
function Assert($condition, [string]$message) { if (-not $condition) { throw $message } }
function Snapshot {
    $tables = @('governorates','villages','village_names','village_neighbors','sources','village_sources',
        'population_records','history_entries','heritage_items','economic_activities','facilities','audit_logs','users','roles','user_roles')
    $values = foreach ($table in $tables) {
        $value = Sql "SELECT md5(COALESCE(string_agg(row_to_json(t)::text, ',' ORDER BY row_to_json(t)::text),'')) FROM $table t"
        "$table=$value"
    }
    return $values -join ';'
}
try {
    $null = D @('network','create',$tag)
    $null = D @('run','-d','--name',$db,'--network',$tag,'--tmpfs','/var/lib/postgresql/data',
        '-e','POSTGRES_USER=qaryati','-e','POSTGRES_DB=qaryati','-e',"POSTGRES_PASSWORD=$password",'postgres:17')
    $ready = $false
    for ($i=0;$i -lt 60;$i++) {
        & docker exec $db pg_isready -U qaryati -d qaryati *> $null
        if ($LASTEXITCODE -eq 0) { $ready=$true; break }
        Start-Sleep -Seconds 1
    }
    Assert $ready 'Isolated PostgreSQL did not become ready.'
    $common = @('--network',$tag,'-e','SPRING_PROFILES_ACTIVE=dev',
        '-e',"SPRING_DATASOURCE_URL=jdbc:postgresql://${db}:5432/qaryati",'-e','SPRING_DATASOURCE_USERNAME=qaryati',
        '-e',"QARYATI_DB_PASSWORD=$password",'-e','QARYATI_GEOCODING_ENABLED=false','-e','QARYATI_SEED_ENABLED=false',
        '-e','QARYATI_CACHE_TYPE=none','-e','QARYATI_LOG_LEVEL=WARN')
    $null = D (@('run','-d','--name',$app,'-p','127.0.0.1::8080') + $common + @(
        '-e','QARYATI_PROVISION_ENABLED=true','-e',"QARYATI_PROVISION_USERNAME=$userName",'-e',"QARYATI_PROVISION_PASSWORD=$password",
        '-e','QARYATI_PROVISION_ROLE=ADMINISTRATOR','-e','QARYATI_RATE_LIMIT_WRITE_CAPACITY=60',$Image))
    $port = ((D @('port',$app,'8080/tcp')) -split ':')[-1]
    $base = "http://127.0.0.1:$port/api/v1"
    $ready = $false
    for ($i=0;$i -lt 90;$i++) {
        try { $null = Invoke-RestMethod "$base/auth/csrf" -TimeoutSec 2; $ready=$true;break } catch { Start-Sleep -Seconds 1 }
    }
    Assert $ready 'Isolated application did not become ready.'
    $null = D (@('run','--rm','--entrypoint','java') + $common + @('-e','QARYATI_PROVISION_ENABLED=false',
        '-e','QARYATI_STARTER_ENABLED=true','-e',"QARYATI_STARTER_USERNAME=$userName",'-e',"QARYATI_STARTER_PASSWORD=$password",
        $Image,'-Dloader.main=com.qaryati.starter.StarterDataCommand','-cp','/app/app.jar','org.springframework.boot.loader.launch.PropertiesLauncher'))
    Assert ((Sql 'SELECT count(*) FROM villages') -eq '10') 'Starter did not create ten villages.'
    # Make one existing value deliberately different using the real API.
    $jar = [Microsoft.PowerShell.Commands.WebRequestSession]::new()
    $csrf = Invoke-RestMethod "$base/auth/csrf" -WebSession $jar
    $null = Invoke-RestMethod "$base/auth/login" -Method Post -WebSession $jar -Headers @{'X-CSRF-TOKEN'=$csrf.token} -Body @{username=$userName;password=$password}
    $csrf = Invoke-RestMethod "$base/auth/csrf" -WebSession $jar
    $first = Invoke-RestMethod "$base/villages/1" -WebSession $jar
    $first.nameOrigin = 'Local value that must survive enrichment'
    $payload = @{}
    foreach($f in @('nameAr','nameEn','governorateId','nameOrigin','localAffiliation','locationDescription','latitude','longitude','elevationM','landAreaKm2')) {$payload[$f]=$first.$f}
    $null = Invoke-RestMethod "$base/villages/1" -Method Put -WebSession $jar -Headers @{'X-CSRF-TOKEN'=$csrf.token} -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes(($payload|ConvertTo-Json)))
    $originalData = Join-Path $root 'docs/meera-public-village-data.json'
    $preserved = @{}
    if ((Resolve-Path $DataFile).Path -ne (Resolve-Path $originalData).Path) {
        # First load the existing enrichment; the new file must preserve every row.
        & (Join-Path $PSScriptRoot 'village-data.ps1') -Mode Import -BaseUrl $base -Credential $credential -DataFile $originalData
        foreach ($table in @('governorates','villages','village_names','village_neighbors','sources','village_sources',
            'population_records','history_entries','heritage_items','economic_activities','facilities','audit_logs','users','roles')) {
            $ids = Sql "SELECT coalesce(string_agg(id::text, ',' ORDER BY id),'') FROM $table"
            if ($ids) {
                $query = "SELECT md5(string_agg(row_to_json(t)::text, ',' ORDER BY id)) FROM $table t WHERE id IN ($ids)"
                $preserved[$table] = @{Query=$query; Hash=(Sql $query)}
            }
        }
    }
    $beforeAudit = [int](Sql 'SELECT count(*) FROM audit_logs')
    & (Join-Path $PSScriptRoot 'village-data.ps1') -Mode Import -BaseUrl $base -Credential $credential -DataFile $DataFile
    Assert ((Sql 'SELECT name_origin FROM villages WHERE id=1') -eq 'Local value that must survive enrichment') 'Existing village field was overwritten.'
    foreach ($table in $preserved.Keys) {
        Assert ((Sql $preserved[$table].Query) -ceq $preserved[$table].Hash) "Existing rows changed in $table."
    }
    $data = Get-Content $DataFile -Raw -Encoding utf8 | ConvertFrom-Json
    $sourceIds = @{}
    foreach($s in $data.sources) {
        $url=$s.url.Replace("'","''")
        $mapped=Sql "SELECT id FROM sources WHERE rtrim(url,'/')=rtrim('$url','/')"
        Assert ($mapped -match '^\d+$') "Source missing or ambiguous: $($s.title)"
        $sourceIds[[string]$s.id]=$mapped
    }
    $modules=@{'population-records'='population_records';'history-entries'='history_entries';'heritage-items'='heritage_items';'economic-activities'='economic_activities';'facilities'='facilities'}
    $checked=0
    $villageIds = @{}
    foreach($entry in $data.villages) {
        $name=$entry.village.nameAr.Replace("'","''")
        $villageIds[[string]$entry.village.id] = Sql "SELECT id FROM villages WHERE name_ar='$name'"
    }
    foreach($entry in $data.villages) {
        $name=$entry.village.nameAr.Replace("'","''")
        $village=Sql "SELECT id FROM villages WHERE name_ar='$name'"
        Assert ($village -match '^\d+$') 'Village missing or ambiguous.'
        foreach($evidence in $entry.evidence) {
            $source=$sourceIds[[string]$evidence.sourceId]
            Assert ((Sql "SELECT count(*) FROM village_sources WHERE village_id=$village AND source_id=$source") -eq '1') 'Incorrect evidence link.'
        }
        foreach($alias in $entry.names) {
            $value=$alias.name.Replace("'","''")
            Assert ((Sql "SELECT count(*) FROM village_names WHERE village_id=$village AND name='$value'") -eq '1') 'Incorrect alternative name.'
        }
        foreach($neighbor in $entry.neighbors) {
            $neighborId=$villageIds[[string]$neighbor.villageId]
            Assert ((Sql "SELECT count(*) FROM village_neighbors WHERE village_id=$village AND neighbor_village_id=$neighborId") -eq '1') 'Incorrect directed neighbor.'
        }
        foreach($module in $modules.Keys) {
            foreach($record in $entry.$module) {
                $source=$sourceIds[[string]$record.source.id]
                if($module -eq 'population-records') {$where="reference_year=$($record.referenceYear) AND population_value=$($record.populationValue)"}
                elseif($module -eq 'history-entries') {$value=$record.title.Replace("'","''");$where="title='$value'"}
                else {$value=$record.name.Replace("'","''");$where="name='$value'"}
                Assert ((Sql "SELECT count(*) FROM $($modules[$module]) WHERE village_id=$village AND source_id=$source AND $where") -eq '1') "Incorrect village/source binding or duplicate: $module"
                $checked++
            }
        }
    }
    foreach($table in $modules.Values) {
        Assert ((Sql "SELECT count(*) FROM $table WHERE verification_status <> 'PENDING' OR reviewed_by IS NOT NULL OR reviewed_at IS NOT NULL") -eq '0') "Review bypass in $table"
    }
    Assert ([int](Sql 'SELECT count(*) FROM audit_logs') -gt $beforeAudit) 'No audit events were recorded.'
    $snapshot = Snapshot
    & (Join-Path $PSScriptRoot 'village-data.ps1') -Mode Import -BaseUrl $base -Credential $credential -DataFile $DataFile
    Assert ((Snapshot) -ceq $snapshot) 'Second import changed persisted rows or audit.'
    Write-Host "PASS: isolated import/rerun; $checked record bindings; PENDING review; audit; existing-field preservation; unchanged second-run database."
} finally {
    # Only this run's ephemeral containers; PostgreSQL storage is tmpfs, no volume removal.
    if ($app.StartsWith('qaryati-data-check-')) { & docker rm -f $app *> $null }
    if ($db.StartsWith('qaryati-data-check-')) { & docker rm -f $db *> $null }
    if ($tag.StartsWith('qaryati-data-check-')) { & docker network rm $tag *> $null }
}
