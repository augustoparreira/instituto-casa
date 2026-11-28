#requires -Version 7.4
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$HostBanco,
    [Parameter(Mandatory)][ValidateRange(1,65535)][int]$Porta,
    [Parameter(Mandatory)][string]$Banco,
    [Parameter(Mandatory)][string]$Usuario,
    [Parameter(Mandatory)][string]$AreaPrivada,
    [Parameter(Mandatory)][string]$ArquivoCifrado,
    [Parameter(Mandatory)][string]$Identidade,
    [switch]$ConfirmarBancoDescartavel,
    [ValidateRange(2,300)][int]$TimeoutConexao = 10,
    [string]$Age = 'age'
)
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
if (-not $ConfirmarBancoDescartavel -or $Banco -cnotmatch '\Acasa_restore_[a-z0-9_]{1,50}\z') {
    throw 'Confirme um destino descartável casa_restore_*.'
}
. "$PSScriptRoot/backup-prototipo/Execucao.ps1"
. "$PSScriptRoot/backup-prototipo/Criptografia.ps1"

$conexao = @{ HostBanco = $HostBanco; Porta = $Porta; Banco = $Banco; Usuario = $Usuario }
$timeoutAnterior = [Environment]::GetEnvironmentVariable('PGCONNECT_TIMEOUT', 'Process')
try {
    $env:PGCONNECT_TIMEOUT = [string]$TimeoutConexao
    Invoke-CasaRotina $AreaPrivada 'restauracao' {
        param($contexto, $pasta)
        $ageExe = Get-CasaExecutavelAge $Age
        $contexto.Etapa = 'descriptografia'
        $dump = Join-Path $pasta 'recuperacao.backup'
        Unprotect-CasaDump $ageExe $Identidade $ArquivoCifrado $dump
        $contexto.Etapa = 'restauracao-postgresql'
        & "$PSScriptRoot/restaurar-postgresql-teste.ps1" @conexao -Arquivo $dump -ConfirmarBancoDescartavel `
            -SemInteracao -DiretorioInventario $pasta 2>$null | Out-Null
        'Restauração concluída no banco descartável.'
    }
} finally {
    $env:PGCONNECT_TIMEOUT = $timeoutAnterior
}
