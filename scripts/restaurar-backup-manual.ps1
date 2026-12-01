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
    Write-Host 'FALHA - Confirme uma base descartável casa_restore_* em um endpoint dedicado à recuperação.'
    exit 1
}
. "$PSScriptRoot/backup-comum/Execucao.ps1"
. "$PSScriptRoot/backup-comum/Criptografia.ps1"

$conexao = @{ HostBanco = $HostBanco; Porta = $Porta; Banco = $Banco; Usuario = $Usuario }
$timeoutAnterior = [Environment]::GetEnvironmentVariable('PGCONNECT_TIMEOUT', 'Process')
try {
    $env:PGCONNECT_TIMEOUT = [string]$TimeoutConexao
    $resultado = Invoke-CasaRotina $AreaPrivada 'restauracao' {
        param($contexto, $pasta)
        $contexto.Etapa = 'descriptografia'
        $ageExe = Get-CasaExecutavelAge $Age
        $dump = Join-Path $pasta 'recuperacao.backup'
        Unprotect-CasaDump $ageExe $Identidade $ArquivoCifrado $dump
        $contexto.Etapa = 'verificacao-destino'
        $estadoBanco = 'falha'
        try {
            $opcoes = @{
                Arquivo = $dump
                ConfirmarBancoDescartavel = $true
                SemInteracao = $true
                DiretorioInventario = $pasta
                EstadoRestauracao = [ref]$estadoBanco
            }
            & "$PSScriptRoot/restaurar-postgresql-teste.ps1" @conexao @opcoes 2>$null | Out-Null
        } finally {
            $contexto.Estado = $estadoBanco
            if ($estadoBanco -ne 'falha') { $contexto.Etapa = 'restauracao-postgresql' }
        }
    }
    if ($resultado.Estado -in 'sucesso','parcial') {
        Write-Host "Restauração concluída no banco descartável '$Banco'. Confira os dados recuperados. Não repita a restauração neste destino."
    }
    $mensagens = @{
        Falha = 'Sem gravação por esta execução. Confira a etapa indicada com o responsável técnico.'
        Indeterminado = "O pg_restore não confirmou a conclusão em '$Banco'. Não repita neste destino. Peça ao técnico para conferir o banco antes de decidir o próximo passo."
    }
    $codigo = Write-CasaResultado $resultado @mensagens
} catch {
    Write-Host 'FALHA - Não foi possível preparar a restauração. Confira a área privada com o responsável técnico.'
    $codigo = 1
} finally {
    $env:PGCONNECT_TIMEOUT = $timeoutAnterior
}
exit $codigo
