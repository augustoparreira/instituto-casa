#requires -Version 7.4
[CmdletBinding()]
param(
    [ValidateSet('Local','LocalExterno','RepetirExterno')][string]$Acao,
    [string]$Configuracao = (Join-Path $env:LOCALAPPDATA 'InstitutoCASA/backup-manual.json'),
    [string]$Copia
)
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
. "$PSScriptRoot/backup-comum/Execucao.ps1"
. "$PSScriptRoot/backup-comum/Criptografia.ps1"
. "$PSScriptRoot/backup-comum/ArmazenamentoLocal.ps1"

function Get-CasaConfiguracaoManual([string]$Arquivo) {
    $cfg = Get-Content -LiteralPath $Arquivo -Raw | ConvertFrom-Json -AsHashtable
    $exigidos = @('HostBanco','Porta','Banco','Usuario','AreaPrivada','DestinoLocal','Destinatario')
    $permitidos = $exigidos + @('DestinoExterno','IdentificadorExterno','ArquivoPgpass','Age')
    if ($cfg -isnot [System.Collections.IDictionary] -or ($cfg.Keys | Where-Object { $_ -cnotin $permitidos })) {
        throw 'Campos de configuração inválidos.'
    }
    foreach ($campo in $exigidos) {
        if ([string]::IsNullOrWhiteSpace([string]$cfg[$campo])) { throw 'Configuração incompleta.' }
    }
    if ([string]$cfg.Porta -notmatch '\A[0-9]{1,5}\z' -or [int]$cfg.Porta -lt 1 -or [int]$cfg.Porta -gt 65535 -or
        $cfg.Destinatario -cnotmatch '\Aage1[0-9a-z]{58}\z') {
        throw 'Porta ou chave pública inválida.'
    }
    foreach ($campo in @('AreaPrivada','DestinoLocal','DestinoExterno','ArquivoPgpass')) {
        if ($cfg[$campo] -and $cfg[$campo] -notmatch '^[A-Za-z]:[\\/]') { throw 'Use caminhos absolutos locais.' }
    }
    if (-not $cfg.Age) { $cfg.Age = 'age' }
    return $cfg
}

function Get-CasaDestinoExterno($Cfg, [string]$Local, [string]$AreaPrivada) {
    if (-not $Cfg.DestinoExterno -or $Cfg.IdentificadorExterno -cnotmatch '\A[0-9a-f]{32}\z') {
        throw 'Mídia externa não configurada.'
    }
    $pasta = (Get-CasaDiretorioLocal $Cfg.DestinoExterno).FullName
    if (-not (Test-CasaPastasSeparadas $pasta $Local) -or -not (Test-CasaPastasSeparadas $pasta $AreaPrivada)) {
        throw 'A mídia deve usar uma pasta distinta do cofre local e da área privada.'
    }
    $marca = Get-Item -LiteralPath (Join-Path $pasta '.casa-backup-destino') -Force
    if ($marca -isnot [IO.FileInfo] -or $marca.Length -gt 128 -or
        ($marca.Attributes -band [IO.FileAttributes]::ReparsePoint) -or
        (Get-Content -LiteralPath $marca.FullName -Raw).Trim() -cne $Cfg.IdentificadorExterno) {
        throw 'A pasta não corresponde à mídia configurada.'
    }
    return $pasta
}

function Save-CasaRecibo([string]$Area, [string]$Trabalho, [string]$Nome, [string]$Hash) {
    $tmp = Join-Path $Trabalho 'recibo.tmp'
    $json = ConvertTo-Json -InputObject @{ Arquivo = $Nome; SHA256 = $Hash } -Compress
    [IO.File]::WriteAllText($tmp, $json)
    [IO.File]::Move($tmp, (Join-Path $Area "recibo-$Nome.json"))
}

function Get-CasaRecibo([string]$Area, [string]$Nome) {
    if ($Nome) {
        if ($Nome -cnotmatch $script:NomeBackupCasa) { throw 'Nome de cópia inválido.' }
        $arquivo = Get-Item -LiteralPath (Join-Path $Area "recibo-$Nome.json") -Force
    } else {
        $arquivo = Get-ChildItem -LiteralPath $Area -File -Filter 'recibo-casa-manual-*.backup.age.json' |
            Sort-Object Name -Descending | Select-Object -First 1
    }
    if ($arquivo -isnot [IO.FileInfo] -or $arquivo.Length -gt 1024 -or
        ($arquivo.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
        throw 'Não há recibo válido de uma cópia verificada.'
    }
    $recibo = Get-Content -LiteralPath $arquivo.FullName -Raw | ConvertFrom-Json -AsHashtable
    if ($recibo.Arquivo -cnotmatch $script:NomeBackupCasa -or $recibo.SHA256 -cnotmatch '\A[A-F0-9]{64}\z' -or
        $arquivo.Name -cne "recibo-$($recibo.Arquivo).json") {
        throw 'Recibo inválido.'
    }
    return $recibo
}

function Invoke-CasaBackupManual($Cfg, [string]$Operacao, [string]$CopiaSolicitada) {
    $opts = @{ HostBanco = $Cfg.HostBanco; Porta = [int]$Cfg.Porta; Banco = $Cfg.Banco; Usuario = $Cfg.Usuario }
    $timeoutAnterior = $env:PGCONNECT_TIMEOUT
    $pgpassAnterior = $env:PGPASSFILE
    $senhaAmbiente = $env:PGPASSWORD
    try {
        $env:PGCONNECT_TIMEOUT = '10'
        if ($Operacao -ne 'RepetirExterno' -and $Cfg.ArquivoPgpass) {
            if (-not (Test-Path -LiteralPath $Cfg.ArquivoPgpass -PathType Leaf)) { throw 'Arquivo pgpass indisponível.' }
            $env:PGPASSFILE = $Cfg.ArquivoPgpass
            Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
        }
        Invoke-CasaRotina $Cfg.AreaPrivada $Operacao {
            param($contexto, $pasta)
            $contexto.Etapa = 'destino-local'
            $local = (Get-CasaDiretorioLocal $Cfg.DestinoLocal).FullName
            if (-not (Test-CasaPastasSeparadas $local $contexto.Raiz)) {
                throw 'O destino local deve ser separado da área temporária.'
            }
            if ($Operacao -eq 'RepetirExterno') {
                $contexto.Etapa = 'verificacao-local'
                $recibo = Get-CasaRecibo $contexto.Raiz $CopiaSolicitada
                $nome = $recibo.Arquivo
                $hash = $recibo.SHA256
                $arquivoLocal = Join-Path $local $nome
                if ((Get-CasaHashCifra $arquivoLocal) -cne $hash) { throw 'Cópia local divergente do recibo.' }
                $contexto.Dados.Local = $arquivoLocal
            } else {
                $ageExe = Get-CasaExecutavelAge $Cfg.Age
                $contexto.Etapa = 'geracao-verificacao'
                & "$PSScriptRoot/backup-postgresql.ps1" @opts -Diretorio $pasta -SemInteracao 2>$null | Out-Null
                $dumps = @(Get-ChildItem -LiteralPath $pasta -File -Filter '*.backup')
                if ($dumps.Count -ne 1) { throw 'Resultado de pg_dump inesperado.' }
                $contexto.Etapa = 'criptografia'
                $cifra = Join-Path $pasta 'cifrado.age'
                Protect-CasaDump $ageExe $Cfg.Destinatario $dumps[0].FullName $cifra
                [IO.File]::Delete($dumps[0].FullName)
                $hash = Get-CasaHashCifra $cifra
                $utc = [DateTime]::UtcNow.ToString("yyyyMMdd'T'HHmmssfffffff'Z'", [Globalization.CultureInfo]::InvariantCulture)
                $nome = "casa-manual-$utc-$($contexto.Id).backup.age"
                $contexto.Etapa = 'copia-local'
                $arquivoLocal = Publish-CasaCifraLocal $cifra $local $nome $hash $contexto.Avisos
                $contexto.Dados.Local = $arquivoLocal
                $contexto.Etapa = 'recibo-local'
                try { Save-CasaRecibo $contexto.Raiz $pasta $nome $hash }
                catch {
                    $contexto.Estado = 'parcial'
                    $contexto.Avisos.Add('Recibo local indisponível. A cópia externa não foi iniciada. A opção 3 pode selecionar uma cópia anterior. Peça ao técnico para conferir esta cópia antes de transferi-la.')
                    return
                }
            }
            if ($Operacao -ne 'Local') {
                $contexto.Etapa = 'copia-externa'
                try {
                    $externo = Get-CasaDestinoExterno $Cfg $local $contexto.Raiz
                    $contexto.Dados.Externo = Publish-CasaCifraLocal $arquivoLocal $externo $nome $hash $contexto.Avisos -AceitarExistente
                } catch {
                    $contexto.Estado = 'parcial'
                    $contexto.Avisos.Add('Cópia externa não confirmada. Confira a mídia e repita somente a transferência.')
                    return
                }
            }
            $contexto.Estado = 'sucesso'
        }
    } finally {
        $env:PGCONNECT_TIMEOUT = $timeoutAnterior
        $env:PGPASSFILE = $pgpassAnterior
        $env:PGPASSWORD = $senhaAmbiente
    }
}

$interativo = -not $Acao
if ($interativo) {
    Write-Host "Instituto C.A.S.A. - Backup manual`n1. Fazer backup local`n2. Fazer backup local e externo`n3. Repetir cópia externa da última cópia local verificada`n0. Sair"
    $Acao = switch (Read-Host 'Escolha') {
        '1' { 'Local' }
        '2' { 'LocalExterno' }
        '3' { 'RepetirExterno' }
        '0' { exit 0 }
        default { Write-Host 'Opção inválida.'; exit 1 }
    }
}
$codigo = 0
$etapa = 'configuracao'
try {
    $cfg = Get-CasaConfiguracaoManual $Configuracao
    $etapa = 'execucao'
    $resultado = Invoke-CasaBackupManual $cfg $Acao $Copia
    $codigo = Write-CasaResultado $resultado -Falha 'Nenhuma cópia foi confirmada nesta execução. Confira a etapa indicada.'
    if ($resultado.Dados.Local) { Write-Host "Cópia local verificada: $($resultado.Dados.Local)" }
    if ($resultado.Dados.Externo) { Write-Host "Cópia externa verificada: $($resultado.Dados.Externo)" }
} catch {
    if ($etapa -eq 'configuracao') {
        Write-Host 'FALHA - Configuração ausente ou inválida. Procure o responsável técnico.'
    } else {
        Write-Host 'FALHA - Não foi possível preparar o backup. Confira a área privada e a configuração com o responsável técnico.'
    }
    $codigo = 1
}
if ($interativo) { $null = Read-Host 'Pressione Enter para fechar' }
exit $codigo
