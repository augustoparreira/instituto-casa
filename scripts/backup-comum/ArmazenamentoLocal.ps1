$script:NomeBackupCasa = '\Acasa-manual-[0-9]{8}T[0-9]{13}Z-[0-9a-f]{32}\.backup\.age\z'

function Test-CasaPastasSeparadas([string]$A, [string]$B) {
    $primeira = $A.TrimEnd('\') + '\'
    $segunda = $B.TrimEnd('\') + '\'
    return -not ($primeira.StartsWith($segunda, 'OrdinalIgnoreCase') -or $segunda.StartsWith($primeira, 'OrdinalIgnoreCase'))
}

function Get-CasaHashCifra([string]$Arquivo) {
    $item = Get-Item -LiteralPath $Arquivo -Force
    if ($item -isnot [IO.FileInfo] -or $item.Length -eq 0 -or
        ($item.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
        throw 'Cópia cifrada ausente ou inválida.'
    }
    return (Get-FileHash -LiteralPath $item.FullName -Algorithm SHA256).Hash
}

function Publish-CasaCifraLocal([string]$Cifra, [string]$Destino, [string]$Nome, [string]$Hash,
    [Collections.Generic.List[string]]$Avisos, [switch]$AceitarExistente) {
    if ($Nome -cnotmatch $script:NomeBackupCasa -or $Hash -cnotmatch '\A[A-F0-9]{64}\z') {
        throw 'Identificação de cópia inválida.'
    }
    $pasta = Get-CasaDiretorioLocal $Destino
    $trava = Enter-CasaTrava $pasta.FullName 'cofre-casa.lock'
    try {
        foreach ($item in (Get-ChildItem -LiteralPath $pasta.FullName -Force -File -Filter 'casa-manual-*.age.partial')) {
            if ($item.Name.Substring(0, $item.Name.Length - '.partial'.Length) -cmatch $script:NomeBackupCasa -and
                -not ($item.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
                [IO.File]::Delete($item.FullName)
            }
        }
        $final = Join-Path $pasta.FullName $Nome
        if (Test-Path -LiteralPath $final) {
            if ($AceitarExistente -and (Get-CasaHashCifra $final) -ceq $Hash) { return $final }
            throw 'Já existe uma cópia com esse nome.'
        }
        $parcial = "$final.partial"
        if (Test-Path -LiteralPath $parcial) { throw 'O arquivo de publicação já existe.' }
        try {
            [IO.File]::Copy($Cifra, $parcial, $false)
            if ((Get-CasaHashCifra $parcial) -cne $Hash) {
                throw 'Cópia cifrada divergente.'
            }
            [IO.File]::Move($parcial, $final)
        } catch {
            try { [IO.File]::Delete($parcial) }
            catch { $Avisos.Add('Não foi possível remover um arquivo parcial cifrado. Peça ao técnico para conferir a pasta de destino.') }
            throw
        }
        return $final
    } finally {
        try { $trava.Dispose() }
        catch { $Avisos.Add('Não foi possível liberar a trava da pasta de destino. Acione o responsável técnico.') }
    }
}
