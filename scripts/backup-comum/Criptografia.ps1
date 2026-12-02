function Get-CasaExecutavelAge([string]$Programa) {
    return (Get-Command -Name $Programa -CommandType Application -ErrorAction Stop | Select-Object -First 1).Source
}

function Protect-CasaDump([string]$Executavel, [string]$Destinatario, [string]$Dump, [string]$Cifra) {
    & $Executavel --encrypt --recipient $Destinatario --output $Cifra $Dump 2>$null
    if ($LASTEXITCODE -ne 0 -or -not [IO.File]::Exists($Cifra) -or [IO.FileInfo]::new($Cifra).Length -eq 0) {
        throw 'Criptografia não concluída.'
    }
}

function Unprotect-CasaDump([string]$Executavel, [string]$Identidade, [string]$Cifra, [string]$Dump) {
    $chave = Get-Item -LiteralPath $Identidade -Force
    $entrada = Get-Item -LiteralPath $Cifra -Force
    foreach ($arquivo in @($chave, $entrada)) {
        if ($arquivo -isnot [IO.FileInfo] -or ($arquivo.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
            throw 'Informe arquivos locais regulares.'
        }
        $null = Get-CasaDiretorioLocal $arquivo.DirectoryName
    }
    if ($chave.Length -gt 4096) { throw 'Identidade age inválida.' }
    $linhas = @(Get-Content -LiteralPath $chave.FullName | Where-Object { $_ -and -not $_.StartsWith('#') })
    if ($linhas.Count -ne 1 -or $linhas[0] -cnotmatch '\AAGE-SECRET-KEY-1[0-9A-Z]{58}\z') {
        throw 'Use um arquivo de identidade X25519 gerado pelo age-keygen.'
    }
    & $Executavel --decrypt --identity $chave.FullName --output $Dump $entrada.FullName 2>$null
    if ($LASTEXITCODE -ne 0 -or -not [IO.File]::Exists($Dump) -or [IO.FileInfo]::new($Dump).Length -eq 0) {
        throw 'Descriptografia não concluída.'
    }
}
