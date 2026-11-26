$ErrorActionPreference = 'Stop'

$envPath = Join-Path $PSScriptRoot '.env'
if (Test-Path -LiteralPath $envPath) {
    throw 'A .env file already exists at the repository root. It was not changed.'
}

$git = Get-Command git -ErrorAction SilentlyContinue
if (-not $git) {
    throw 'Git is required to verify that .env is ignored.'
}

& $git.Source -C $PSScriptRoot check-ignore -q -- .env
if ($LASTEXITCODE -ne 0) {
    throw '.env is not ignored by Git. Refusing to write credentials.'
}

function Read-SecretText([string]$Prompt) {
    $secureValue = Read-Host $Prompt -AsSecureString
    if ($secureValue.Length -eq 0) {
        $secureValue.Dispose()
        throw 'A required password cannot be empty.'
    }

    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureValue)
    try {
        return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    }
    finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
        $secureValue.Dispose()
    }
}

$dbPassword = $null
$adminPassword = $null
$adminPasswordConfirmation = $null
$jwtBytes = New-Object byte[] 32
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
$createdEnvFile = $false

try {
    $dbPassword = Read-SecretText 'Enter the existing PostgreSQL employeehub role password'
    $adminEmail = (Read-Host 'Enter the initial administrator email').Trim()
    $adminPassword = Read-SecretText 'Choose the initial administrator password (at least 12 characters)'
    $adminPasswordConfirmation = Read-SecretText 'Confirm the initial administrator password'

    if ($adminEmail -notmatch '^[^@\s]+@[^@\s]+\.[^@\s]+$') {
        throw 'Enter a valid administrator email address.'
    }
    if ($adminPassword.Length -lt 12) {
        throw 'The administrator password must contain at least 12 characters.'
    }
    if ($adminPassword -cne $adminPasswordConfirmation) {
        throw 'The administrator passwords did not match.'
    }
    if ($dbPassword.Contains("`r") -or $dbPassword.Contains("`n") -or
        $adminPassword.Contains("`r") -or $adminPassword.Contains("`n")) {
        throw 'Passwords must not contain newline characters.'
    }

    $rng.GetBytes($jwtBytes)
    $jwtSecret = [Convert]::ToBase64String($jwtBytes)

    $fileStream = [IO.File]::Open(
        $envPath,
        [IO.FileMode]::CreateNew,
        [IO.FileAccess]::Write,
        [IO.FileShare]::None
    )
    $createdEnvFile = $true
    $writer = $null
    try {
        $writer = [IO.StreamWriter]::new($fileStream, [Text.UTF8Encoding]::new($false))
        try {
            $writer.WriteLine('DATABASE_URL=jdbc:postgresql://localhost:5432/employeehub')
            $writer.WriteLine('DATABASE_USER=employeehub')
            $writer.WriteLine("DATABASE_PASSWORD=$dbPassword")
            $writer.WriteLine("JWT_SECRET=$jwtSecret")
            $writer.WriteLine("BOOTSTRAP_ADMIN_EMAIL=$adminEmail")
            $writer.WriteLine("BOOTSTRAP_ADMIN_PASSWORD=$adminPassword")
            $writer.WriteLine('BOOTSTRAP_ADMIN_NAME=System Administrator')
            $writer.WriteLine('CORS_ALLOWED_ORIGIN=http://localhost:5173')
            $writer.Flush()
        }
        finally {
            if ($writer) {
                $writer.Dispose()
            }
            else {
                $fileStream.Dispose()
            }
        }
    }
    catch {
        if ($createdEnvFile -and (Test-Path -LiteralPath $envPath)) {
            Remove-Item -LiteralPath $envPath -Force
        }
        throw
    }

    & $git.Source -C $PSScriptRoot check-ignore -q -- .env
    if ($LASTEXITCODE -ne 0) {
        Remove-Item -LiteralPath $envPath -Force
        throw '.env was created but Git ignore verification failed; the new file was removed.'
    }

    Write-Output 'Created .env at the repository root; Git confirms it is ignored. Secret values were not displayed.'
}
finally {
    $rng.Dispose()
    [Array]::Clear($jwtBytes, 0, $jwtBytes.Length)
    Remove-Variable dbPassword, adminEmail, adminPassword, adminPasswordConfirmation, jwtSecret -ErrorAction SilentlyContinue
}
