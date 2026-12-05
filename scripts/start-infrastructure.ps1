param([string]$ProjectName = '')

$ErrorActionPreference = 'Stop'
$workspacePath = Split-Path $PSScriptRoot -Parent
$envPath = Join-Path $workspacePath '.env'
if (-not (Test-Path -LiteralPath $envPath)) {
    throw 'Создайте .env по образцу .env.example и заполните ключи провайдера и Telegram.'
}
$dockerCommand = Get-Command docker -ErrorAction SilentlyContinue
$dockerExe = if ($dockerCommand) { $dockerCommand.Source } else {
    Join-Path $env:LOCALAPPDATA 'Programs\DockerDesktop\resources\bin\docker.exe'
}
if (-not (Test-Path -LiteralPath $dockerExe)) { throw 'Не найден Docker CLI.' }

$envContent = [System.IO.File]::ReadAllText($envPath)
$gatewaySecrets = @('LITELLM_API_KEY', 'LITELLM_SALT_KEY', 'LITELLM_UI_PASSWORD')
foreach ($secretName in $gatewaySecrets) {
    $pattern = '(?m)^' + [regex]::Escape($secretName) + '=([^\r\n]*)'
    $entry = [regex]::Match($envContent, $pattern)
    if ($entry.Success -and -not [string]::IsNullOrWhiteSpace($entry.Groups[1].Value)) { continue }
    $secretValue = [Convert]::ToHexString([System.Security.Cryptography.RandomNumberGenerator]::GetBytes(32)).ToLowerInvariant()
    if ($secretName -eq 'LITELLM_API_KEY') { $secretValue = 'sk-' + $secretValue }
    $line = $secretName + '=' + $secretValue
    if ($entry.Success) { $envContent = [regex]::Replace($envContent, $pattern, $line) }
    else { $envContent = $envContent.TrimEnd() + "`r`n" + $line + "`r`n" }
}
[System.IO.File]::WriteAllText($envPath, $envContent, [System.Text.UTF8Encoding]::new($false))

if (-not $ProjectName) {
    $existingProject = & $dockerExe ps -a --filter 'label=com.docker.compose.service=litellm' --format '{{.Label "com.docker.compose.project"}}'
    if ($LASTEXITCODE -ne 0) { throw 'Docker недоступен. Запустите Docker Desktop.' }
    $projects = @($existingProject | Where-Object { $_ } | Select-Object -Unique)
    if ($projects.Count -gt 1) { throw 'Найдено несколько Compose-проектов. Укажите -ProjectName.' }
    $ProjectName = if ($projects.Count -eq 1) { $projects[0] } else { 'ai-helper-infra' }
}

$composeArgs = @('compose', '--env-file', $envPath, '-f', (Join-Path $workspacePath 'docker/docker-compose.yml'), '-p', $ProjectName)
& $dockerExe @composeArgs up -d --wait --wait-timeout 240 postgres phoenix sandbox mcp-demo
if ($LASTEXITCODE -ne 0) { throw 'Не удалось запустить инфраструктуру. Проверьте логи Compose.' }
& $dockerExe @composeArgs run --rm --no-deps gateway-db
if ($LASTEXITCODE -ne 0) { throw 'Не удалось подготовить базу шлюза.' }
& $dockerExe @composeArgs up -d --no-deps --force-recreate --wait --wait-timeout 240 media-adapter litellm
if ($LASTEXITCODE -ne 0) { throw 'Не удалось запустить шлюз и медиапровайдер.' }
& $dockerExe @composeArgs exec -T phoenix python /opt/ai-helper/configure-retention.py
if ($LASTEXITCODE -ne 0) { throw 'Не удалось настроить срок хранения трасс Phoenix.' }

$gatewayKey = [regex]::Match($envContent, '(?m)^LITELLM_API_KEY=([^\r\n]+)').Groups[1].Value
$bootstrapCode = @'
import hashlib, json, os, sys, urllib.request, urllib.error
key = sys.stdin.read().strip()
base = 'http://127.0.0.1:4000'
headers = {'Authorization': 'Bearer ' + os.environ['LITELLM_MASTER_KEY'], 'Content-Type': 'application/json'}
def request(path, payload=None):
    req = urllib.request.Request(base + path, data=json.dumps(payload).encode() if payload is not None else None, headers=headers)
    with urllib.request.urlopen(req, timeout=30) as reply:
        return json.load(reply)
try:
    info = request('/key/info?key=' + hashlib.sha256(key.encode()).hexdigest())
except urllib.error.HTTPError as error:
    if error.code not in (400, 404):
        print('Gateway key lookup failed: HTTP', error.code)
        sys.exit(1)
    request('/key/generate', {'key': key, 'key_alias': 'ai-helper', 'models': [], 'metadata': {'application': 'ai-helper'}})
    print('Application key created. Set its budget and reset period in Virtual Keys.')
else:
    print('Application key exists. Its budget settings were preserved.')
'@
$gatewayKey | & $dockerExe @composeArgs exec -T litellm python -c $bootstrapCode
if ($LASTEXITCODE -ne 0) { throw 'Не удалось настроить ключ приложения.' }
Write-Output 'LiteLLM: http://127.0.0.1:4000/ui/ (admin, пароль LITELLM_UI_PASSWORD из .env)'
Write-Output 'Phoenix: http://127.0.0.1:6006/'
