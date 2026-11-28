#requires -Version 7.4
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$HostBanco,
    [Parameter(Mandatory)][ValidateRange(1,65535)][int]$Porta,
    [Parameter(Mandatory)][string]$Banco,
    [Parameter(Mandatory)][string]$Usuario,
    [Parameter(Mandatory)][string]$AreaPrivada,
    [Parameter(Mandatory)][string]$DestinoLocal,
    [Parameter(Mandatory)][ValidatePattern('\Aage1[0-9a-z]{58}\z')][string]$Destinatario,
    [ValidateRange(2,300)][int]$TimeoutConexao = 10,
    [string]$Age = 'age'
)
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
. "$PSScriptRoot/backup-prototipo/Execucao.ps1"
. "$PSScriptRoot/backup-prototipo/Criptografia.ps1"
. "$PSScriptRoot/backup-prototipo/ArmazenamentoLocal.ps1"

$conexao = @{ HostBanco = $HostBanco; Porta = $Porta; Banco = $Banco; Usuario = $Usuario }
$timeoutAnterior = [Environment]::GetEnvironmentVariable('PGCONNECT_TIMEOUT', 'Process')
try {
    $env:PGCONNECT_TIMEOUT = [string]$TimeoutConexao
    Invoke-CasaRotina $AreaPrivada 'backup' {
        param($contexto, $pasta)
        $ageExe = Get-CasaExecutavelAge $Age
        $contexto.Etapa = 'geracao-verificacao'
        & "$PSScriptRoot/backup-postgresql.ps1" @conexao -Diretorio $pasta -SemInteracao 2>$null | Out-Null
        $dumps = @(Get-ChildItem -LiteralPath $pasta -File -Filter '*.backup')
        if ($dumps.Count -ne 1) { throw 'Resultado de pg_dump inesperado.' }
        $contexto.Etapa = 'criptografia'
        $cifra = Join-Path $pasta 'cifrado.age'
        Protect-CasaDump $ageExe $Destinatario $dumps[0].FullName $cifra
        [IO.File]::Delete($dumps[0].FullName)
        $contexto.Etapa = 'armazenamento'
        Publish-CasaCifraLocal $contexto $cifra $DestinoLocal
    }
} finally {
    $env:PGCONNECT_TIMEOUT = $timeoutAnterior
}
