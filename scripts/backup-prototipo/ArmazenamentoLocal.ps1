$script:NomeBackupCasa = '\Acasa-proto-[0-9]{8}T[0-9]{13}Z-[0-9a-f]{32}\.backup\.age\z'

function Publish-CasaCifraLocal($Contexto, [string]$Cifra, [string]$Destino) {
    $pasta = Get-CasaDiretorioLocal $Destino
    $raiz = $Contexto.Raiz.TrimEnd('\') + '\'
    $cofre = $pasta.FullName.TrimEnd('\') + '\'
    if ($cofre.StartsWith($raiz, 'OrdinalIgnoreCase') -or $raiz.StartsWith($cofre, 'OrdinalIgnoreCase')) {
        throw 'A área privada e o cofre devem ser separados.'
    }
    $trava = Enter-CasaTrava $pasta.FullName 'cofre-casa.lock'
    try {
        foreach ($item in (Get-ChildItem -LiteralPath $pasta.FullName -Force -File -Filter 'casa-proto-*.age.partial')) {
            if ($item.Name.Substring(0, $item.Name.Length - '.partial'.Length) -cmatch $script:NomeBackupCasa -and
                -not ($item.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
                [IO.File]::Delete($item.FullName)
            }
        }
        $utc = [DateTime]::UtcNow.ToString("yyyyMMdd'T'HHmmssfffffff'Z'", [Globalization.CultureInfo]::InvariantCulture)
        $final = Join-Path $pasta.FullName "casa-proto-$utc-$($Contexto.Id).backup.age"
        $parcial = "$final.partial"
        if ([IO.File]::Exists($parcial)) { throw 'O arquivo de publicação já existe.' }
        try {
            $hash = (Get-FileHash -LiteralPath $Cifra -Algorithm SHA256).Hash
            [IO.File]::Copy($Cifra, $parcial, $false)
            if ((Get-FileHash -LiteralPath $parcial -Algorithm SHA256).Hash -cne $hash) {
                throw 'Cópia cifrada divergente.'
            }
            [IO.File]::Move($parcial, $final)
            return [pscustomobject]@{ Arquivo = $final; SHA256Cifrado = $hash }
        } finally {
            [IO.File]::Delete($parcial)
        }
    } finally {
        $trava.Dispose()
    }
}

function Get-CasaCopiasForaDaRetencao([string]$Diretorio, [int]$ManterUltimos) {
    Get-ChildItem -LiteralPath $Diretorio -Force -File |
        Where-Object { $_.Name -cmatch $script:NomeBackupCasa -and
            -not ($_.Attributes -band [IO.FileAttributes]::ReparsePoint) } |
        Sort-Object Name -Descending | Select-Object -Skip $ManterUltimos
}
