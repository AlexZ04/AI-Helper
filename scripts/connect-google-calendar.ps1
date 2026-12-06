param([Parameter(Mandatory)][string]$CredentialsPath)

$ErrorActionPreference = 'Stop'
$workspacePath = Split-Path $PSScriptRoot -Parent
$envPath = Join-Path $workspacePath '.env'
if (-not (Test-Path -LiteralPath $envPath)) { throw 'Сначала создайте .env из .env.example.' }
$credentials = Get-Content -LiteralPath $CredentialsPath -Raw | ConvertFrom-Json
if (-not $credentials.web) { throw 'Нужен JSON OAuth-клиента типа Web application из Google Cloud. Desktop app больше не используется.' }
$clientId = [string]$credentials.web.client_id
$clientSecret = [string]$credentials.web.client_secret
if ($clientId -notmatch '^[A-Za-z0-9._-]+\.apps\.googleusercontent\.com$' -or -not $clientSecret) {
    throw 'В JSON отсутствуют корректные OAuth client ID и secret.'
}
$envContent = [System.IO.File]::ReadAllText($envPath)
$encryptionKey = [regex]::Match($envContent, '(?m)^GOOGLE_CALENDAR_ENCRYPTION_KEY=([^\r\n]*)').Groups[1].Value
if (-not $encryptionKey) {
    $encryptionKey = [Convert]::ToBase64String([System.Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
    $encryptionKey = $encryptionKey.TrimEnd('=').Replace('+', '-').Replace('/', '_')
}
try {
    $keyBytes = [Convert]::FromBase64String($encryptionKey.Replace('-', '+').Replace('_', '/') + ('=' * ((4 - $encryptionKey.Length % 4) % 4)))
    if ($keyBytes.Length -ne 32) { throw 'Invalid key length' }
} catch {
    throw 'Существующий GOOGLE_CALENDAR_ENCRYPTION_KEY некорректен. Не заменяйте его без резервной копии: подключения в БД зашифрованы этим ключом.'
}
$values = [ordered]@{
    GOOGLE_CALENDAR_CLIENT_ID=$clientId
    GOOGLE_CALENDAR_CLIENT_SECRET=$clientSecret
    GOOGLE_CALENDAR_ENCRYPTION_KEY=$encryptionKey
}
foreach ($entry in $values.GetEnumerator()) {
    $value = [string]$entry.Value
    if ($value -match '[\s$\\]') { throw 'Учётные данные несовместимы с форматом .env.' }
    $pattern = '(?m)^' + [regex]::Escape($entry.Key) + '=[^\r\n]*'
    $replacement = $entry.Key + '=' + $value
    if ([regex]::IsMatch($envContent, $pattern)) {
        $envContent = [regex]::Replace($envContent, $pattern, [System.Text.RegularExpressions.MatchEvaluator]{param($match) $replacement})
    } else {
        $envContent = $envContent.TrimEnd() + "`r`n" + $replacement + "`r`n"
    }
}
[System.IO.File]::WriteAllText($envPath, $envContent, [System.Text.UTF8Encoding]::new($false))
Write-Output 'OAuth-приложение Google Calendar настроено. Ключ шифрования сохранён в .env.'
Write-Output 'Настройте redirect-uri в application.yaml и Google Cloud, затем перезапустите Java.'
Write-Output 'Каждый пользователь подключает свой Google-аккаунт командой /calendar_connect в своём чате.'
