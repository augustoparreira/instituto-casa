#requires -Version 7.4
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$PastaTeste,
    [Parameter(Mandatory)][ValidateRange(1024,65535)][int]$Porta,
    [string]$Age = 'age',
    [string]$AgeKeygen = 'age-keygen'
)
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
. "$PSScriptRoot/backup-comum/Execucao.ps1"
. "$PSScriptRoot/backup-comum/Criptografia.ps1"

function Assert-Manual([bool]$Condicao, [string]$Mensagem) {
    if (-not $Condicao) { throw "Falhou: $Mensagem" }
}
function Invoke-SqlManual([string]$Banco, [string]$Sql) {
    $saida = & psql -X -qAtw -v ON_ERROR_STOP=1 -h 127.0.0.1 -p $Porta -U casa_manual_teste -d $Banco -c $Sql
    Assert-Manual ($LASTEXITCODE -eq 0) 'SQL no banco descartável'
    return $saida
}
function Invoke-IniciadorManual([int]$Codigo, [string]$Mensagem, [string[]]$Argumentos) {
    $saida = & "$PSScriptRoot/Iniciar Backup CASA.cmd" -Configuracao $config @Argumentos 2>&1
    $texto = $saida -join [Environment]::NewLine
    Assert-Manual ($LASTEXITCODE -eq $Codigo -and $texto.Contains($Mensagem)) "resultado do inicializador: $texto"
    return $texto
}
function Get-HashesManual([string]$Pasta) {
    return Get-ChildItem -LiteralPath $Pasta -File -Filter '*.backup.age' | Sort-Object Name | ForEach-Object {
        "$($_.Name)|$((Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash)"
    }
}
function Assert-LimpezaManual {
    Assert-Manual (@(Get-ChildItem -LiteralPath $raiz -Recurse -File -Include '*.backup','*.partial','recibo.tmp').Count -eq 0) 'sem dumps em claro ou parciais'
    Assert-Manual (@(Get-ChildItem -LiteralPath $area -Directory -Filter 'exec-*' -Force).Count -eq 0) 'sem áreas temporárias'
}

function Add-ManualFalhaEnsaio([string]$Arquivo, [string]$Ponto, [string]$Trecho) {
    $texto = Get-Content -LiteralPath $Arquivo -Raw
    Assert-Manual ($texto.Contains($Ponto)) 'ponto de instrumentação da cópia de ensaio'
    Set-Content -LiteralPath $Arquivo -Value $texto.Replace($Ponto, ($Ponto + [Environment]::NewLine + $Trecho))
}

function Test-ManualFalhasOperacionais([string]$Prova, [string]$CifraValida) {
    $codigo = Join-Path $raiz 'scripts-instrumentados'
    Copy-Item -LiteralPath $PSScriptRoot -Destination $codigo -Recurse
    # Injeta falhas reais de acesso a arquivos somente na cópia descartável.
    Add-ManualFalhaEnsaio (Join-Path $codigo 'backup-comum/Execucao.ps1') (
        '    [IO.File]::AppendAllText($Contexto.Log, $linha + [Environment]::NewLine)') @'
    if ($Estado -eq 'inicio' -and $env:CASA_ENSAIO_FALHA -eq 'log') {
        $script:ArquivoEnsaioTravado = [IO.File]::Open($Contexto.Log, 'Open', 'ReadWrite', 'None')
    }
'@
    Add-ManualFalhaEnsaio (Join-Path $codigo 'restaurar-backup-manual.ps1') (
        '        Unprotect-CasaDump $ageExe $Identidade $ArquivoCifrado $dump') @'
        if ($env:CASA_ENSAIO_FALHA -eq 'limpeza') {
            $script:ArquivoEnsaioTravado = [IO.File]::Open($dump, 'Open', 'Read', 'Read')
        }
'@
    Add-ManualFalhaEnsaio (Join-Path $codigo 'restaurar-postgresql-teste.ps1') (
        '    & $restore --exit-on-error --single-transaction --no-owner --no-privileges @conexao $arquivoCompleto') @'
    if ($env:CASA_ENSAIO_FALHA -eq 'confirmacao' -and $LASTEXITCODE -eq 0) { $LASTEXITCODE = 1 }
'@
    Add-ManualFalhaEnsaio (Join-Path $codigo 'backup-manual.ps1') (
        '    [IO.File]::WriteAllText($tmp, $json)') @'
    if ($env:CASA_ENSAIO_FALHA -eq 'recibo') {
        $null = [IO.Directory]::CreateDirectory((Join-Path $Area "recibo-$Nome.json"))
    }
'@
    $pwshExe = (Get-Command pwsh -CommandType Application).Source
    $iniciador = Join-Path $codigo 'Iniciar Backup CASA.cmd'
    $restaurar = Join-Path $codigo 'restaurar-backup-manual.ps1'
    $bancoLog = 'casa_restore_log'
    $bancoLimpeza = 'casa_restore_limpeza'
    $bancoSemGravacao = 'casa_restore_sem_gravacao'
    $bancoSemConfirmacao = 'casa_restore_sem_confirmacao'
    foreach ($banco in @($bancoLog, $bancoLimpeza, $bancoSemGravacao, $bancoSemConfirmacao)) {
        & createdb -w -h 127.0.0.1 -p $Porta -U casa_manual_teste $banco
        Assert-Manual ($LASTEXITCODE -eq 0) 'base de falha descartável'
    }
    Add-Content -LiteralPath $pgpassLeitura -Value ('127.0.0.1:{0}:{1}:casa_backup_leitura:{2}' -f
        $Porta, $bancoSemGravacao, $senhaLeitura) -Encoding ascii
    function Invoke-RestauracaoEnsaio([string]$Banco, [string]$Usuario, [int]$Esperado) {
        $argumentos = @('-HostBanco','127.0.0.1','-Porta',$Porta,'-Banco',$Banco,'-Usuario',$Usuario,
            '-AreaPrivada',$area,'-ArquivoCifrado',$CifraValida,'-Identidade',$chave,'-ConfirmarBancoDescartavel','-Age',$ageExe)
        $saida = & $pwshExe -NoProfile -File $restaurar @argumentos 2>&1
        $texto = $saida -join [Environment]::NewLine
        Assert-Manual ($LASTEXITCODE -eq $Esperado) "código de restauração $($Esperado): $texto"
        return $texto
    }
    function Invoke-BackupEnsaio([int]$Esperado, [string[]]$Argumentos) {
        $saida = & $iniciador -Configuracao $config @Argumentos 2>&1
        $texto = $saida -join [Environment]::NewLine
        Assert-Manual ($LASTEXITCODE -eq $Esperado) "código de backup $($Esperado): $texto"
        return $texto
    }
    $hashOrigem = (Invoke-SqlManual $origem $Prova) -join ';'
    $falhaAnterior = $env:CASA_ENSAIO_FALHA
    try {
        $env:CASA_ENSAIO_FALHA = 'log'
        $texto = Invoke-RestauracaoEnsaio $bancoLog 'casa_manual_teste' 2
        Assert-Manual ($texto.Contains('Restauração concluída') -and $texto.Contains('resultado no log') -and
            $texto.Contains('Não repita') -and ((Invoke-SqlManual $bancoLog $Prova) -join ';') -ceq $hashOrigem) 'log bloqueado não oculta restauração concluída'
        $env:CASA_ENSAIO_FALHA = 'limpeza'
        $texto = Invoke-RestauracaoEnsaio $bancoLimpeza 'casa_manual_teste' 2
        Assert-Manual ($texto.Contains('Restauração concluída') -and $texto.Contains('limpeza da área privada falhou') -and
            ((Invoke-SqlManual $bancoLimpeza $Prova) -join ';') -ceq $hashOrigem) 'limpeza bloqueada preserva confirmação e dados'
        Assert-Manual (@(Get-ChildItem -LiteralPath $area -Recurse -File -Filter recuperacao.backup).Count -eq 1) 'resíduo ficou na área privada'
        $env:CASA_ENSAIO_FALHA = $null
        $texto = Invoke-RestauracaoEnsaio $bancoLimpeza 'casa_manual_teste' 1
        Assert-Manual ($texto.Contains('verificacao-destino') -and $texto.Contains('Sem gravação') -and
            ((Invoke-SqlManual $bancoLimpeza $Prova) -join ';') -ceq $hashOrigem) 'destino já restaurado é recusado sem alterações'
        Assert-LimpezaManual
        $env:PGPASSFILE = $pgpassLeitura
        try { $texto = Invoke-RestauracaoEnsaio $bancoSemGravacao 'casa_backup_leitura' 3 }
        finally { $env:PGPASSFILE = $pgpassAdmin }
        Assert-Manual ($texto.Contains('RESULTADO NÃO CONFIRMADO') -and $texto.Contains('Não repita') -and
            -not $texto.Contains('Restauração concluída') -and
            (Invoke-SqlManual $bancoSemGravacao "SELECT to_regclass('public.registro') IS NULL;") -ceq 't') 'pg_restore sem CREATE não deixa gravação nem anuncia conclusão'
        $env:CASA_ENSAIO_FALHA = 'confirmacao'
        $texto = Invoke-RestauracaoEnsaio $bancoSemConfirmacao 'casa_manual_teste' 3
        Assert-Manual ($texto.Contains('RESULTADO NÃO CONFIRMADO') -and $texto.Contains('Não repita') -and
            -not $texto.Contains('Restauração concluída') -and
            ((Invoke-SqlManual $bancoSemConfirmacao $Prova) -join ';') -ceq $hashOrigem) 'perda simulada da confirmação preserva dados gravados e desaconselha repetição'
        'OK restauração com falhas de log e limpeza, resíduo removido, recusa transacional e confirmação ausente'

        $cfg.Banco = $origem
        $cfg.Age = $ageExe
        $cfg.DestinoLocal = $local
        Write-ConfigManual
        $anterioresLocal = @(Get-HashesManual $local)
        $anterioresExterno = @(Get-HashesManual $externo)
        $env:CASA_ENSAIO_FALHA = 'log'
        $texto = Invoke-BackupEnsaio 2 @('-Acao','LocalExterno')
        Assert-Manual ($texto.Contains('resultado no log') -and $texto.Contains('Cópia local verificada') -and
            $texto.Contains('Cópia externa verificada')) 'log bloqueado preserva confirmação das duas cópias'
        $agoraLocal = @(Get-HashesManual $local)
        $agoraExterno = @(Get-HashesManual $externo)
        $nova = @($agoraExterno | Where-Object { $_ -notin $anterioresExterno })
        Assert-Manual ($nova.Count -eq 1 -and $nova[0] -in $agoraLocal -and
            @($anterioresExterno | Where-Object { $_ -notin $agoraExterno }).Count -eq 0 -and
            @($anterioresLocal | Where-Object { $_ -notin $agoraLocal }).Count -eq 0) 'hashes iguais e cópias anteriores preservadas'
        $nome = ($nova[0] -split '\|')[0]
        $env:CASA_ENSAIO_FALHA = $null
        $texto = Invoke-BackupEnsaio 0 @('-Acao','RepetirExterno','-Copia',$nome)
        Assert-Manual ($texto.Contains($nome) -and
            ((Get-HashesManual $externo) -join ';') -ceq ($agoraExterno -join ';')) 'recibo utilizável após falha de log, sem duplicar'
        $env:CASA_ENSAIO_FALHA = 'recibo'
        $texto = Invoke-BackupEnsaio 2 @('-Acao','LocalExterno')
        Assert-Manual ($texto.Contains('Recibo local indisponível') -and $texto.Contains('Cópia local verificada') -and
            -not $texto.Contains('Cópia externa verificada')) 'falha no recibo informa cópia local e transferência pendente'
        $semRecibo = @(Get-HashesManual $local | Where-Object { $_ -notin $agoraLocal })
        Assert-Manual ($semRecibo.Count -eq 1) 'cópia sem recibo permanece no cofre local'
        $env:CASA_ENSAIO_FALHA = $null
        $texto = Invoke-BackupEnsaio 1 @('-Acao','RepetirExterno','-Copia',(($semRecibo[0] -split '\|')[0]))
        Assert-Manual ($texto.Contains('verificacao-local') -and
            ((Get-HashesManual $externo) -join ';') -ceq ($agoraExterno -join ';')) 'repetição sem recibo recusada sem mudar a mídia'
        $texto = Invoke-BackupEnsaio 0 @('-Acao','RepetirExterno')
        Assert-Manual ($texto.Contains($nome) -and
            ((Get-HashesManual $externo) -join ';') -ceq ($agoraExterno -join ';')) 'opção sem nome seleciona a última cópia com recibo, sem duplicar'
        Assert-LimpezaManual
        'OK cópias publicadas com log bloqueado, recibo válido e recusa de transferência sem recibo'
    } finally {
        $env:CASA_ENSAIO_FALHA = $falhaAnterior
    }
}

if (Test-Path -LiteralPath $PastaTeste) { throw 'Informe uma pasta de ensaio nova.' }
$raiz = Initialize-CasaAreaPrivada $PastaTeste
$ageExe = Get-CasaExecutavelAge $Age
$keygen = Get-CasaExecutavelAge $AgeKeygen
$pg = Join-Path $raiz 'postgres'
$area = Join-Path $raiz 'area privada'
$local = (New-Item -ItemType Directory -Path (Join-Path $raiz 'cofre local')).FullName
$externo = (New-Item -ItemType Directory -Path (Join-Path $raiz 'midia simulada')).FullName
$config = Join-Path $raiz 'backup-manual.json'
$chave = Join-Path $raiz 'ensaio.agekey'
$senhaInicial = Join-Path $raiz 'initdb.pgpass'
$pgpassAdmin = Join-Path $raiz 'admin.pgpass'
$pgpassLeitura = Join-Path $raiz 'leitura.pgpass'
$origem = 'casa_origem_manual'
$restauro = 'casa_restore_manual'
$pgAnterior = @{}
$iniciado = $false
try {
    foreach ($variavel in Get-ChildItem Env: | Where-Object Name -like 'PG*') {
        $pgAnterior[$variavel.Name] = $variavel.Value
        Remove-Item -LiteralPath "Env:$($variavel.Name)"
    }
    $senhaAdmin = [Guid]::NewGuid().ToString('N')
    Set-Content -LiteralPath $senhaInicial -Value $senhaAdmin -Encoding ascii
    try {
        & initdb -D $pg -U casa_manual_teste -A scram-sha-256 "--pwfile=$senhaInicial" --encoding=UTF8 --no-locale | Out-Null
        Assert-Manual ($LASTEXITCODE -eq 0) 'initdb'
    } finally { [IO.File]::Delete($senhaInicial) }
    Set-Content -LiteralPath $pgpassAdmin -Value "127.0.0.1:${Porta}:*:casa_manual_teste:$senhaAdmin" -Encoding ascii
    $env:PGPASSFILE = $pgpassAdmin
    & pg_ctl -D $pg -l (Join-Path $raiz 'postgres.log') -o "-h 127.0.0.1 -p $Porta" -w -t 15 start
    Assert-Manual ($LASTEXITCODE -eq 0) 'cluster local'
    $iniciado = $true
    foreach ($banco in @($origem, $restauro)) {
        & createdb -w -h 127.0.0.1 -p $Porta -U casa_manual_teste $banco
        Assert-Manual ($LASTEXITCODE -eq 0) 'criação das bases descartáveis'
        Assert-Manual ((Invoke-SqlManual $banco 'SELECT current_database(),inet_server_port()') -ceq "$banco|$Porta") 'identidade do banco e da porta'
    }
    $null = Invoke-SqlManual $origem @'
CREATE TABLE registro (id serial PRIMARY KEY, texto text NOT NULL);
INSERT INTO registro (texto) SELECT 'FICTICIO-' || n FROM generate_series(1,40) n;
CREATE TABLE vinculo (id int PRIMARY KEY REFERENCES registro(id));
INSERT INTO vinculo VALUES (2),(40);
SELECT setval('registro_id_seq', 75);
'@
    $senhaLeitura = [Guid]::NewGuid().ToString('N')
    @"
CREATE ROLE casa_backup_leitura LOGIN PASSWORD '$senhaLeitura';
GRANT USAGE ON SCHEMA public TO casa_backup_leitura;
GRANT SELECT ON ALL TABLES IN SCHEMA public TO casa_backup_leitura;
GRANT SELECT ON ALL SEQUENCES IN SCHEMA public TO casa_backup_leitura;
"@ | & psql -X -qAtw -v ON_ERROR_STOP=1 -h 127.0.0.1 -p $Porta -U casa_manual_teste -d $origem
    Assert-Manual ($LASTEXITCODE -eq 0) 'papel PostgreSQL de leitura'
    Set-Content -LiteralPath $pgpassLeitura -Value "127.0.0.1:${Porta}:${origem}:casa_backup_leitura:$senhaLeitura" -Encoding ascii
    & $keygen -o $chave 2>$null
    Assert-Manual ($LASTEXITCODE -eq 0) 'chave de ensaio'
    $publica = & $keygen -y $chave 2>$null
    Assert-Manual ($LASTEXITCODE -eq 0) 'chave pública de ensaio'
    $id = [Guid]::NewGuid().ToString('N')
    $marca = Join-Path $externo '.casa-backup-destino'
    Set-Content -LiteralPath $marca -Value $id -Encoding ascii
    $cfg = @{
        HostBanco = '127.0.0.1'; Porta = $Porta; Banco = $origem; Usuario = 'casa_backup_leitura'
        AreaPrivada = $area; DestinoLocal = $local; DestinoExterno = $externo
        IdentificadorExterno = $id; Destinatario = $publica; Age = $ageExe; ArquivoPgpass = $pgpassLeitura
    }
    function Write-ConfigManual { ConvertTo-Json -InputObject $cfg | Set-Content -LiteralPath $config -Encoding utf8 }
    Write-ConfigManual

    $null = Initialize-CasaAreaPrivada $area
    $residuo = (New-Item -ItemType Directory -Path (Join-Path $area ('exec-' + [Guid]::NewGuid().ToString('N')))).FullName
    Set-Content -LiteralPath (Join-Path $residuo 'casa-20261201-120000-000-01234567.backup.partial') -Value 'temporário fictício'

    # O caminho do duplo clique não recebe ação, então abre o menu.
    $saidaMenu = @('1','') | & "$PSScriptRoot/Iniciar Backup CASA.cmd" -Configuracao $config 2>&1
    $menu = $saidaMenu -join [Environment]::NewLine
    Assert-Manual ($LASTEXITCODE -eq 0 -and $menu.Contains('1. Fazer backup local') -and
        $menu.Contains('Cópia local verificada') -and -not $menu.Contains('Cópia externa verificada')) "menu da execução manual: $menu"
    $primeiro = @(Get-HashesManual $local)
    Assert-Manual ($primeiro.Count -eq 1 -and @(Get-HashesManual $externo).Count -eq 0) 'cópia somente local'
    Assert-LimpezaManual
    $null = Initialize-CasaAreaPrivada $area
    'OK inicializador, menu local, ACL privada e limpeza de resíduo'

    $trava = Enter-CasaTrava $area 'execucao.lock'
    try { $null = Invoke-IniciadorManual 1 "etapa 'trava'" @('-Acao','Local') }
    finally { $trava.Dispose() }
    Assert-Manual (((Get-HashesManual $local) -join ';') -ceq ($primeiro -join ';')) 'execução simultânea não inicia outro backup'
    'OK trava da execução e autenticação SCRAM por pgpass com papel de leitura'

    $null = Invoke-IniciadorManual 0 'Cópia externa verificada' @('-Acao','LocalExterno')
    $dois = @(Get-HashesManual $local)
    $externos = @(Get-HashesManual $externo)
    Assert-Manual ($dois.Count -eq 2 -and $externos.Count -eq 1 -and ($dois -contains $externos[0]) -and ($dois -contains $primeiro[0])) 'duas cópias iguais com preservação da anterior'
    Assert-LimpezaManual
    'OK backup local e externo com arquivos cifrados idênticos'

    $cfg.DestinoExterno = Join-Path $raiz 'ausente'
    Write-ConfigManual
    $texto = Invoke-IniciadorManual 2 'SUCESSO PARCIAL' @('-Acao','LocalExterno')
    Assert-Manual ($texto.Contains('Cópia local verificada') -and -not $texto.Contains('Cópia externa verificada')) 'mensagem de mídia ausente'
    $tres = @(Get-HashesManual $local)
    Assert-Manual ($tres.Count -eq 3 -and @(Get-HashesManual $externo).Count -eq 1 -and @($dois | Where-Object { $_ -notin $tres }).Count -eq 0) 'cópia local preservada em sucesso parcial'
    Assert-LimpezaManual
    'OK mídia ausente sinalizada como sucesso parcial'

    $cfg.DestinoExterno = $externo
    $cfg.Banco = 'banco_que_nao_existe'
    $cfg.Age = 'age-indisponivel.exe'
    Write-ConfigManual
    Set-Content -LiteralPath $marca -Value ('0' * 32) -Encoding ascii
    $null = Invoke-IniciadorManual 2 'SUCESSO PARCIAL' @('-Acao','RepetirExterno')
    Set-Content -LiteralPath $marca -Value $id -Encoding ascii
    $trava = Enter-CasaTrava $externo 'cofre-casa.lock'
    try { $null = Invoke-IniciadorManual 2 'SUCESSO PARCIAL' @('-Acao','RepetirExterno') }
    finally { $trava.Dispose() }
    Assert-Manual (@(Get-HashesManual $externo).Count -eq 1) 'mídia errada ou travada não muda as cópias externas'
    $null = Invoke-IniciadorManual 0 'Cópia externa verificada' @('-Acao','RepetirExterno')
    $externos = @(Get-HashesManual $externo)
    Assert-Manual ($externos.Count -eq 2 -and @($externos | Where-Object { $_ -notin $tres }).Count -eq 0 -and
        ((Get-HashesManual $local) -join ';') -ceq ($tres -join ';')) 'transferência repetida sem regenerar'
    $null = Invoke-IniciadorManual 0 'Cópia externa verificada' @('-Acao','RepetirExterno')
    Assert-Manual (@(Get-HashesManual $externo).Count -eq 2) 'repetição não duplica o arquivo'
    'OK marcador da mídia, trava externa e repetição sem PostgreSQL nem age'

    $copiaExterna = Get-ChildItem -LiteralPath $externo -File -Filter '*.backup.age' | Sort-Object Name -Descending | Select-Object -First 1
    $rest = @{
        HostBanco = '127.0.0.1'; Porta = $Porta; Banco = $restauro; Usuario = 'casa_manual_teste'
        AreaPrivada = $area; ArquivoCifrado = $copiaExterna.FullName; Identidade = $chave
        ConfirmarBancoDescartavel = $true; Age = $ageExe
    }
    & "$PSScriptRoot/restaurar-backup-manual.ps1" @rest | Out-Null
    $prova = @'
SELECT count(*), md5(string_agg(id::text||':'||texto,',' ORDER BY id)) FROM registro;
SELECT array_agg(id ORDER BY id) FROM vinculo;
SELECT last_value, is_called FROM registro_id_seq;
SELECT conname, pg_get_constraintdef(oid) FROM pg_constraint WHERE connamespace='public'::regnamespace ORDER BY conname;
'@
    Assert-Manual (((Invoke-SqlManual $origem $prova) -join ';') -ceq ((Invoke-SqlManual $restauro $prova) -join ';')) 'dados, vínculos, sequência e restrições recuperados da mídia'
    'OK restauração da cópia externa em base separada e comparação completa'

    $alterada = Join-Path $local $copiaExterna.Name
    $bytes = [IO.File]::ReadAllBytes($alterada)
    $bytes[-1] = $bytes[-1] -bxor 1
    [IO.File]::WriteAllBytes($alterada, $bytes)
    $null = Invoke-IniciadorManual 1 'verificacao-local' @('-Acao','RepetirExterno','-Copia',$copiaExterna.Name)
    Assert-Manual (((Get-HashesManual $externo) -join ';') -ceq ($externos -join ';')) 'mídia preservada após corrupção local'

    $cfg.DestinoLocal = Join-Path $raiz 'cofre-inexistente'
    Write-ConfigManual
    $null = Invoke-IniciadorManual 1 'destino-local' @('-Acao','LocalExterno')
    Assert-LimpezaManual
    $logs = Get-ChildItem -LiteralPath $area -File -Filter 'evento-*.jsonl'
    foreach ($log in $logs) {
        foreach ($linha in Get-Content -LiteralPath $log.FullName) {
            $evento = ConvertFrom-Json -InputObject $linha -AsHashtable
            Assert-Manual (($evento.Keys -join ',') -ceq 'utc,id,operacao,etapa,estado' -and
                $evento.id -cmatch '\A[0-9a-f]{32}\z' -and
                $evento.operacao -match '^(Local|LocalExterno|RepetirExterno|restauracao)$' -and
                $evento.estado -match '^(inicio|sucesso|parcial|falha)$' -and
                $evento.etapa -match '^(trava|fim|copia-externa|verificacao-local|destino-local)$') 'log sem dados ou credenciais'
        }
    }
    'OK destino local indisponível, corrupção recusada, logs mínimos e limpeza'
    Test-ManualFalhasOperacionais $prova $copiaExterna.FullName
    'Todos os ensaios de backup manual passaram.'
} finally {
    try {
        if ($iniciado) {
            & pg_ctl -D $pg -m fast -w -t 15 stop
            Assert-Manual ($LASTEXITCODE -eq 0) 'encerrar cluster descartável'
        }
    } finally {
        [IO.File]::Delete($chave)
        [IO.File]::Delete($pgpassAdmin)
        [IO.File]::Delete($pgpassLeitura)
        Remove-Item Env:PGPASSFILE -ErrorAction SilentlyContinue
        foreach ($nome in $pgAnterior.Keys) { [Environment]::SetEnvironmentVariable($nome, $pgAnterior[$nome], 'Process') }
    }
}
