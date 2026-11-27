# 绔埌绔獙璇佽剼鏈紙浠呭紑鍙戞湡浣跨敤锛屼笉鍏ュ簱锛?$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

function Wait-App {
    for ($i = 0; $i -lt 40; $i++) {
        try { Invoke-WebRequest -UseBasicParsing http://localhost:8080/ -TimeoutSec 3 | Out-Null; return }
        catch { Start-Sleep -Seconds 2 }
    }
    throw 'app not up'
}

function Run-Check($url) {
    $body = @{ repoUrl = $url } | ConvertTo-Json
    $r = Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/analyze -ContentType 'application/json; charset=utf-8' -Body ([System.Text.Encoding]::UTF8.GetBytes($body))
    $tid = $r.taskId
    $t = $null
    for ($i = 0; $i -lt 80; $i++) {
        Start-Sleep -Seconds 3
        $t = Invoke-RestMethod -Uri "http://localhost:8080/api/tasks/$tid"
        if ($t.status -eq 'DONE' -or $t.status -eq 'FAILED') { break }
    }
    Write-Host "===== $url"
    Write-Host "status=$($t.status) err=$($t.error)"
    if (-not $t.report) { return }
    $rep = $t.report
    Write-Host "score=$($rep.score) grade=$($rep.grade) files=$($rep.fileCount) sha=$($rep.commitSha) branch=$($rep.branch)"
    foreach ($c in $rep.categories) { Write-Host ("  {0}: {1}/{2}" -f $c.category, $c.score, $c.weight) }
    Write-Host "ai.source=$($rep.ai.source)"
    Write-Host "findings($($rep.findings.Count)):"
    $rep.findings | Select-Object -First 12 | ForEach-Object {
        Write-Host ("  [{0}] {1} {2}:{3} {4}" -f $_.severity, $_.category, $_.filePath, $_.line, $_.message)
    }
    return $rep
}

Wait-App
$rep = Run-Check 'https://github.com/spring-projects/spring-petclinic'
Write-Host '----- AI advice (petclinic):'
Write-Host $rep.ai.content
$rep2 = Run-Check 'https://github.com/octocat/Hello-World'
Write-Host '----- AI advice (Hello-World):'
Write-Host $rep2.ai.content


