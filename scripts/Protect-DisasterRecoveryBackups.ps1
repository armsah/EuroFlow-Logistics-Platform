param(
    [string]$BackupRoot = (
        Join-Path $env:LOCALAPPDATA "EuroFlow\disaster-recovery"
    )
)

$ErrorActionPreference = "Stop"

$Gpg = Get-Command gpg.exe -ErrorAction Stop

$Files = @(
    Get-ChildItem $BackupRoot -Recurse -File |
        Where-Object {
            $_.Name -match '\.(dump|tar\.gz)$'
        }
)

if ($Files.Count -lt 6) {
    throw "Expected at least six original backups."
}

function Invoke-Gpg {
    param([string[]]$Arguments)

    $Previous = $ErrorActionPreference

    try {
        $ErrorActionPreference = "Continue"

        $Output = $Password | & $Gpg.Source @Arguments 2>&1
        $Code = $LASTEXITCODE

        if ($Code -ne 0) {
            throw "GPG operation failed with exit code $Code."
        }
    }
    finally {
        $ErrorActionPreference = $Previous
    }
}

$Results = @()

try {
    $SecurePassword = Read-Host `
        "Enter portable backup encryption passphrase" `
        -AsSecureString

    $Password = [System.Net.NetworkCredential]::new(
        "", $SecurePassword
    ).Password

    if ($Password.Length -lt 24) {
        throw "Passphrase must contain at least 24 characters."
    }

    if ($Password -match '[^\x20-\x7E]') {
        throw "Use printable ASCII characters."
    }

    foreach ($File in $Files) {

        $Encrypted = $File.FullName + ".gpg"

        $Temporary = $Encrypted + "." +
            [guid]::NewGuid().ToString("N") + ".partial"

        $Restored = $File.FullName + "." +
            [guid]::NewGuid().ToString("N") + ".restore-test"

        $OriginalHash = (
            Get-FileHash $File.FullName -Algorithm SHA256
        ).Hash

        try {
            if (-not (Test-Path $Encrypted)) {

                Write-Host "Encrypting: $($File.Name)"

                Invoke-Gpg @(
                    "--batch",
                    "--no-tty",
                    "--no-symkey-cache",
                    "--pinentry-mode", "loopback",
                    "--passphrase-fd", "0",
                    "--cipher-algo", "AES256",
                    "--s2k-mode", "3",
                    "--s2k-digest-algo", "SHA512",
                    "--s2k-count", "65011712",
                    "--output", $Temporary,
                    "--symmetric", $File.FullName
                )

                $Candidate = $Temporary
                $Cipher = "AES256"
            }
            else {
                Write-Host "Verifying existing: $($File.Name)"

                $Candidate = $Encrypted
                $Cipher = "Existing cipher not independently verified"
            }

            Invoke-Gpg @(
                "--batch",
                "--no-tty",
                "--no-symkey-cache",
                "--pinentry-mode", "loopback",
                "--passphrase-fd", "0",
                "--output", $Restored,
                "--decrypt", $Candidate
            )

            $RestoredHash = (
                Get-FileHash $Restored -Algorithm SHA256
            ).Hash

            if ($OriginalHash -ne $RestoredHash) {
                throw "Restored backup integrity mismatch."
            }

            if ($Candidate -eq $Temporary) {
                Move-Item $Temporary $Encrypted
            }

            $Results += [pscustomobject]@{
                File = $File.Name
                RelativePath = $File.FullName.Substring(
                    $BackupRoot.TrimEnd('\').Length + 1
                )
                OriginalSHA256 = $OriginalHash
                EncryptedSHA256 = (
                    Get-FileHash $Encrypted -Algorithm SHA256
                ).Hash
                Encryption = $Cipher
                RestorationIntegrity = "PASS"
                VerifiedUtc = (
                    Get-Date
                ).ToUniversalTime().ToString("o")
            }

            Write-Host "PASS: $($File.Name)" `
                -ForegroundColor Green
        }
        finally {
            foreach ($Path in @($Restored, $Temporary)) {
                if (Test-Path $Path) {
                    Remove-Item $Path -Force
                }
            }
        }
    }

    $Report = Join-Path $BackupRoot `
        "portable-encryption-verification.json"

    [IO.File]::WriteAllText(
        $Report,
        ($Results | ConvertTo-Json -Depth 10),
        (New-Object System.Text.UTF8Encoding($false))
    )

    Write-Host "`nPASS: $($Results.Count) encrypted backups verified" `
        -ForegroundColor Green

    Write-Host "Report: $Report"

    Write-Host "PORTABLE BACKUP ENCRYPTION PASSED" `
        -ForegroundColor Green
}
finally {
    Remove-Variable Password,SecurePassword `
        -ErrorAction SilentlyContinue
}