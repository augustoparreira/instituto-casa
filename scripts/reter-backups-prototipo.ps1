#requires -Version 7.4
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$DestinoLocal,
    [Parameter(Mandatory)][ValidateRange(1,1000000)][int]$ManterUltimos,
    [switch]$Aplicar
)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot/backup-prototipo/Execucao.ps1"
. "$PSScriptRoot/backup-prototipo/ArmazenamentoLocal.ps1"

$cofre = Get-CasaDiretorioLocal $DestinoLocal
$trava = Enter-CasaTrava $cofre.FullName 'cofre-casa.lock'
try {
    foreach ($item in (Get-CasaCopiasForaDaRetencao $cofre.FullName $ManterUltimos)) {
        if ($Aplicar) { [IO.File]::Delete($item.FullName) }
        [pscustomobject]@{ Copia = $item.Name; Acao = if ($Aplicar) { 'removida' } else { 'candidata' } }
    }
} finally {
    $trava.Dispose()
}
