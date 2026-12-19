param(
  [string]$BaseUrl = "http://localhost:8080",
  [string]$Username = "viewer",
  [string]$Password = "ViewerDemo123!",
  [int]$Warmups = 5,
  [int]$Runs = 60
)

$ErrorActionPreference = 'Stop'
$login = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/auth/login" -ContentType 'application/json' -Body (@{ username = $Username; password = $Password } | ConvertTo-Json)
$headers = @{ Authorization = "Bearer $($login.accessToken)" }
$uri = "$BaseUrl/api/products/search?page=0&size=20"

for ($i = 0; $i -lt $Warmups; $i++) {
  $null = Invoke-RestMethod -Method Get -Uri $uri -Headers $headers
}

$durations = [System.Collections.Generic.List[double]]::new()
$totalMatches = $null
for ($i = 0; $i -lt $Runs; $i++) {
  $timer = [System.Diagnostics.Stopwatch]::StartNew()
  $response = Invoke-RestMethod -Method Get -Uri $uri -Headers $headers
  $timer.Stop()
  $durations.Add($timer.Elapsed.TotalMilliseconds)
  $totalMatches = $response.total
}

$sorted = @($durations | Sort-Object)
function Get-NearestRankPercentile([double[]]$Values, [double]$Percentile) {
  $index = [Math]::Max(0, [Math]::Ceiling($Values.Count * $Percentile) - 1)
  return [Math]::Round($Values[$index], 2)
}

$processor = Get-CimInstance Win32_Processor | Select-Object -First 1
$computer = Get-CimInstance Win32_ComputerSystem
$mongoUri = if ($env:MONGODB_URI) { $env:MONGODB_URI } else { 'mongodb://localhost:27017/searchhub_catalog' }
$seedCount = 'unknown (mongosh unavailable)'
if (Get-Command mongosh -ErrorAction SilentlyContinue) {
  $countOutput = & mongosh $mongoUri --quiet --eval 'db.products.countDocuments({})' 2>$null
  if ($LASTEXITCODE -eq 0 -and $countOutput) { $seedCount = [string]$countOutput }
}

[pscustomobject]@{
  baseUrl = $BaseUrl
  query = 'q empty, category empty, page 0, size 20 (broad active search)'
  seedDocuments = $seedCount
  exactActiveTotal = $totalMatches
  warmupRuns = $Warmups
  measuredRuns = $Runs
  p50Ms = Get-NearestRankPercentile $sorted 0.50
  p95Ms = Get-NearestRankPercentile $sorted 0.95
  maxMs = [Math]::Round($sorted[-1], 2)
  cpu = $processor.Name
  logicalProcessors = $processor.NumberOfLogicalProcessors
  memoryGiB = [Math]::Round($computer.TotalPhysicalMemory / 1GB, 1)
  operatingSystem = (Get-CimInstance Win32_OperatingSystem).Caption
  measuredAtUtc = [DateTime]::UtcNow.ToString('o')
} | ConvertTo-Json -Depth 4
