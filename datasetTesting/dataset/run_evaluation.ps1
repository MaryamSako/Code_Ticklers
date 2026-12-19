$ErrorActionPreference = "Stop"

$projectDir = "C:\Users\maria\Downloads\comp3110project"
$samplesDir = "C:\Users\maria\Downloads\comp3110samples"
$providedDir = Join-Path $samplesDir "EvaluationDataset"
$newDir = Join-Path $samplesDir "dataset"
$combinedReportPath = Join-Path $samplesDir "evaluation-results-combined.txt"

Set-Location $projectDir
javac *.java
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

function Get-Locations([string]$xmlPath, [int]$versionNumber) {
    $text = Get-Content -LiteralPath $xmlPath -Raw
    $blockPattern = '<VERSION\s+NUMBER="\s*' + $versionNumber + '\s*"[^>]*>(.*?)</VERSION>'
    $block = [regex]::Match($text, $blockPattern, [System.Text.RegularExpressions.RegexOptions]::Singleline)
    if (-not $block.Success) { throw "Could not find version $versionNumber in $xmlPath" }

    $locPattern = '<LOCATION\s+ORIG="\s*(-?\d+)\s*"\s+NEW="\s*(-?\d+)\s*"'
    $matches = [regex]::Matches($block.Groups[1].Value, $locPattern)
    $map = @{}
    foreach ($m in $matches) {
        $orig = [int]$m.Groups[1].Value
        $new = [int]$m.Groups[2].Value
        $map[$orig] = $new
    }
    return $map
}

function Invoke-DatasetEvaluation([string]$dir, [string]$label, [bool]$writeLineMappings) {
    $rows = @()

    $caseXmls = Get-ChildItem -LiteralPath $dir -File |
        Where-Object {
            $_.Extension -ieq '.xml' -and
            $_.Name -notmatch '^\d+_line_mapping_'
        } |
        Sort-Object Name

    foreach ($caseXml in $caseXmls) {
        if ($caseXml.Name -notmatch '^(\d+)_(.+)\.xml$') { throw "Unexpected case XML name: $($caseXml.Name)" }
        $caseNum = [int]$matches[1]
        $caseName = $matches[2]
        $escapedCaseName = [regex]::Escape($caseName)

        $text = Get-Content -LiteralPath $caseXml.FullName -Raw
        $versionBlocks = [regex]::Matches($text, '<VERSION\s+NUMBER="\s*(\d+)\s*"[^>]*>.*?</VERSION>', [System.Text.RegularExpressions.RegexOptions]::Singleline)
        $versionNumbers = @($versionBlocks | ForEach-Object { [int]$_.Groups[1].Value } | Sort-Object)

        $versionFiles = Get-ChildItem -LiteralPath $dir -File |
            Where-Object { $_.Name -match "^${caseNum}_\d+_${escapedCaseName}\." }

        $version2File = $versionFiles | Where-Object { $_.Name -match "^${caseNum}_2_${escapedCaseName}\." } | Select-Object -First 1
        if ($null -eq $version2File) { $version2File = $versionFiles | Sort-Object Name | Select-Object -First 1 }
        if ($null -eq $version2File) { throw "Missing version files for case $caseNum $caseName" }
        $fileExtension = $version2File.Extension

        $baselineFile = Join-Path $dir "${caseNum}_1_${caseName}${fileExtension}"
        if (-not (Test-Path -LiteralPath $baselineFile)) { throw "Missing baseline file: $baselineFile" }

        foreach ($versionNumber in $versionNumbers) {
            if ($versionNumber -lt 2) { continue }

            $newFile = Join-Path $dir "${caseNum}_${versionNumber}_${caseName}${fileExtension}"
            if (-not (Test-Path -LiteralPath $newFile)) { throw "Missing new file: $newFile" }

            if ($versionNumber -eq 2) {
                $lineMappingName = "${caseNum}_line_mapping_${caseName}.xml"
            } else {
                $lineMappingName = "${caseNum}_line_mapping_${caseName}_v${versionNumber}.xml"
            }
            $lineMappingFile = Join-Path $dir $lineMappingName

            if ($writeLineMappings) {
                java LineTracker $baselineFile $newFile $lineMappingFile "TEST${caseNum}" "${caseName}${fileExtension}"
                if ($LASTEXITCODE -ne 0) { throw "LineTracker failed for $baselineFile -> $newFile" }
            } elseif (-not (Test-Path -LiteralPath $lineMappingFile)) {
                throw "Missing line-mapping XML: $lineMappingFile"
            }

            # Our program writes the computed mapping into VERSION 2 of its output XML.
            $toolVersion = 2
            $toolMapping = Get-Locations $lineMappingFile $toolVersion
            $expected = Get-Locations $caseXml.FullName $versionNumber

            $correct = 0
            foreach ($orig in $expected.Keys) {
                if ($toolMapping.ContainsKey([int]$orig) -and [int]$toolMapping[[int]$orig] -eq [int]$expected[[int]$orig]) {
                    $correct++
                }
            }
            $total = $expected.Count
            $incorrect = $total - $correct
            $accuracy = if ($total -eq 0) { 0 } else { [math]::Round(($correct / $total) * 100, 2) }

            $rows += [pscustomobject]@{
                Dataset = $label
                Test = "${caseNum}_v$versionNumber"
                Total = $total
                Correct = $correct
                Incorrect = $incorrect
                Accuracy = $accuracy
            }
        }
    }
    return $rows
}

function Get-SummaryRow([string]$label, $rows) {
    $total = ($rows | Measure-Object -Property Total -Sum).Sum
    $correct = ($rows | Measure-Object -Property Correct -Sum).Sum
    $incorrect = $total - $correct
    $accuracy = if ($total -eq 0) { 0 } else { [math]::Round(($correct / $total) * 100, 2) }
    return [pscustomobject]@{
        Dataset = $label
        Total = $total
        Correct = $correct
        Incorrect = $incorrect
        Accuracy = $accuracy
    }
}

$providedRows = Invoke-DatasetEvaluation $providedDir "Provided dataset" $true
$newRows = Invoke-DatasetEvaluation $newDir "New dataset" $true

$providedSummary = Get-SummaryRow "Provided dataset" $providedRows
$newSummary = Get-SummaryRow "New dataset" $newRows
$combinedSummary = Get-SummaryRow "Combined dataset" (@($providedRows) + @($newRows))

$lines = @()
$lines += "Generated line-mapping XMLs are stored directly beside each dataset's case files."
$lines += ""
$lines += "Provided dataset per-test results"
$lines += ($providedRows | Format-Table -AutoSize | Out-String)
$lines += "New dataset per-test results"
$lines += ($newRows | Format-Table -AutoSize | Out-String)
$lines += "Summary"
$lines += (@($providedSummary, $newSummary, $combinedSummary) | Format-Table -AutoSize | Out-String)

$reportPaths = @(
    (Join-Path $providedDir "evaluation-results.txt"),
    (Join-Path $newDir "evaluation-results.txt"),
    $combinedReportPath
)
foreach ($path in $reportPaths) {
    [System.IO.File]::WriteAllLines($path, $lines)
}

$lines | ForEach-Object { Write-Output $_ }
