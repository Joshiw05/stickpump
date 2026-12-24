<#
Mitwirkenden-Schlüssel für "Entwickler unterstützen" unter Windows (PowerShell, nichts zu installieren).

  powershell -ExecutionPolicy Bypass -File support-key.ps1 init
      erzeugt das Schlüsselpaar und gibt den ÖFFENTLICHEN Schlüssel aus (den darfst du weitergeben).
  powershell -ExecutionPolicy Bypass -File support-key.ps1 issue "Name"
      gibt einen Mitwirkenden-Schlüssel für "Name" aus (1 bis 64 Bytes).
  powershell -ExecutionPolicy Bypass -File support-key.ps1 public
      gibt den öffentlichen Schlüssel noch einmal aus.

Der private Schlüssel liegt standardmäßig in %USERPROFILE%\StickpumpKeys\support-private.json, also AUSSERHALB des
Projektordners. Nie ins Repo kopieren, nie in einen Chat einfügen. Eine Sicherheitskopie gehört auf einen USB-Stick
oder in den Passwort-Manager. Geht er verloren, lassen sich keine neuen Schlüssel mehr ausstellen.
Format: SP1.<Name>.<Signatur>, beide base64url, Signatur ECDSA P-256 mit SHA-256 (r gefolgt von s, 64 Bytes).
#>
param(
    [Parameter(Mandatory = $true, Position = 0)][ValidateSet('init', 'issue', 'public')][string]$Command,
    [Parameter(Position = 1)][string]$Name,
    [string]$KeyFile = (Join-Path $env:USERPROFILE 'StickpumpKeys\support-private.json')
)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Security

function ToB64Url([byte[]]$bytes) { [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_') }

function PublicKey($p) { ToB64Url ([byte[]]@(4) + $p.Q.X + $p.Q.Y) }

function LoadKey {
    if (-not (Test-Path $KeyFile)) { throw "Kein Schlüssel gefunden: $KeyFile (zuerst 'init' ausführen)." }
    $j = Get-Content -Raw $KeyFile | ConvertFrom-Json
    $p = New-Object System.Security.Cryptography.ECParameters
    $p.Curve = [System.Security.Cryptography.ECCurve+NamedCurves]::nistP256
    $p.D = [Convert]::FromBase64String($j.d)
    # ECPoint ist ein Wertetyp: erst füllen, dann zuweisen, sonst ändert PowerShell nur eine Kopie.
    $q = New-Object System.Security.Cryptography.ECPoint
    $q.X = [Convert]::FromBase64String($j.x)
    $q.Y = [Convert]::FromBase64String($j.y)
    $p.Q = $q
    return $p
}

switch ($Command) {
    'init' {
        $full = [System.IO.Path]::GetFullPath($KeyFile)
        # Liegt das Skript in einem Projektordner (mit .git), darf der Schlüssel dort nicht landen.
        $repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
        if ((Test-Path (Join-Path $repo '.git')) -and $full.StartsWith($repo, [System.StringComparison]::OrdinalIgnoreCase)) { throw 'Der Schlüssel darf nicht im Projektordner liegen.' }
        if (Test-Path $KeyFile) { throw "Es gibt schon einen Schlüssel: $KeyFile (nichts überschrieben)." }
        $ec = [System.Security.Cryptography.ECDsa]::Create([System.Security.Cryptography.ECCurve+NamedCurves]::nistP256)
        $p = $ec.ExportParameters($true)
        New-Item -ItemType Directory -Force -Path (Split-Path $full) | Out-Null
        @{ d = [Convert]::ToBase64String($p.D); x = [Convert]::ToBase64String($p.Q.X); y = [Convert]::ToBase64String($p.Q.Y) } | ConvertTo-Json | Set-Content -Path $full -Encoding ASCII
        Write-Host "Privater Schlüssel gespeichert in: $full"
        Write-Host 'Sichere diese Datei (USB-Stick oder Passwort-Manager) und gib sie nie weiter.'
        Write-Host ''
        Write-Host 'Öffentlicher Schlüssel (der darf in den Chat und ins Repo):'
        Write-Host (PublicKey $p)
    }
    'public' { Write-Host (PublicKey (LoadKey)) }
    'issue' {
        if (-not $Name) { throw 'Name fehlt: issue "Name"' }
        $nameBytes = [System.Text.Encoding]::UTF8.GetBytes($Name)
        if ($nameBytes.Length -lt 1 -or $nameBytes.Length -gt 64) { throw 'Name: 1 bis 64 Bytes.' }
        $ec = [System.Security.Cryptography.ECDsa]::Create((LoadKey))
        $sig = $ec.SignData($nameBytes, [System.Security.Cryptography.HashAlgorithmName]::SHA256)
        if ($sig.Length -ne 64) { throw "Unerwartete Signaturlänge: $($sig.Length)" }
        Write-Host "SP1.$(ToB64Url $nameBytes).$(ToB64Url $sig)"
    }
}
