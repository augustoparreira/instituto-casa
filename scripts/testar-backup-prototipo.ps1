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
. "$PSScriptRoot/backup-prototipo/Execucao.ps1"
. "$PSScriptRoot/backup-prototipo/Criptografia.ps1"

function Assert-Casa([bool]$Condicao, [string]$Mensagem) {
    if (-not $Condicao) { throw "Falhou: $Mensagem" }
}

function Invoke-SqlTeste([string]$Banco, [string]$Comando, [string]$Usuario = 'casa_prototipo') {
    $resposta = & psql -X -qAtw -h 127.0.0.1 -p $Porta -U $Usuario -d $Banco -v ON_ERROR_STOP=1 -c $Comando
    Assert-Casa ($LASTEXITCODE -eq 0) 'consulta à base descartável'
    return $resposta
}

function Start-ProcessoTeste([string]$Exe, [string[]]$Argumentos) {
    $info = [Diagnostics.ProcessStartInfo]::new($Exe)
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    foreach ($argTexto in $Argumentos) { $info.ArgumentList.Add($argTexto) }
    return [Diagnostics.Process]::Start($info)
}

function Stop-ProcessoTeste($Processo) {
    if ($null -eq $Processo) { return }
    try {
        if (-not $Processo.HasExited) {
            $Processo.Kill($true)
            if (-not $Processo.WaitForExit(10000)) { throw 'Processo de teste ainda ativo.' }
        }
    } finally { $Processo.Dispose() }
}

function Wait-CondicaoTeste([scriptblock]$Condicao) {
    for ($i = 0; $i -lt 60; $i++) {
        if (& $Condicao) { return }
        Start-Sleep -Milliseconds 150
    }
    throw 'Tempo esgotado aguardando o bloqueio do ensaio.'
}

if (Test-Path -LiteralPath $PastaTeste) { throw 'Informe uma pasta de testes nova.' }
# Este ensaio inicia um cluster próprio e não usa as variáveis de conexão da instalação.
$variaveisPG = @{}
$ageExe = Get-CasaExecutavelAge $Age
$keygen = Get-CasaExecutavelAge $AgeKeygen
$areaTeste = Initialize-CasaAreaPrivada $PastaTeste
$pgdata = Join-Path $areaTeste 'postgres'
$area = Join-Path $areaTeste 'trabalho'
$destino = (New-Item -ItemType Directory -Path (Join-Path $areaTeste 'cofre')).FullName
$chaveA = Join-Path $areaTeste 'ensaio-a.agekey'
$chaveB = Join-Path $areaTeste 'ensaio-b.agekey'
$origem = 'casa_origem_ficticia'
$restaurado = 'casa_restore_prototipo'
$vazio = 'casa_restore_negativo'
$iniciado = $false
$bloqueador = $null
$interrompido = $null
$scriptBackup = Join-Path $PSScriptRoot 'backup-automatico-prototipo.ps1'
$scriptRestaura = Join-Path $PSScriptRoot 'restaurar-backup-prototipo.ps1'

function Assert-Limpeza {
    Assert-Casa (@(Get-ChildItem -LiteralPath $area -Directory -Force -Filter 'exec-*').Count -eq 0) 'limpeza da área privada'
    Assert-Casa (@(Get-ChildItem -LiteralPath $destino -File -Force -Filter '*.partial').Count -eq 0) 'limpeza de publicação parcial'
    Assert-Casa (@(Get-ChildItem -LiteralPath $destino -File -Force -Filter '*.backup').Count -eq 0) 'cofre contém apenas backups cifrados'
}

function Assert-CopiaOriginal {
    Assert-Casa (@(Get-ChildItem -LiteralPath $destino -File -Filter '*.backup.age').Count -eq 1) 'sem publicação extra na falha'
    Assert-Casa ((Get-FileHash -LiteralPath $primeiro.Arquivo -Algorithm SHA256).Hash -ceq $primeiro.SHA256Cifrado) 'cópia anterior intacta'
}

function Assert-Falha([string]$Etapa, [scriptblock]$Comando) {
    try { $null = & $Comando } catch {
        if ($_.Exception.Message -notlike "*etapa '$Etapa'.") { throw }
        Assert-CopiaOriginal
        return
    }
    throw "Era esperada falha na etapa $Etapa."
}

try {
    foreach ($item in Get-ChildItem Env: | Where-Object Name -like 'PG*') {
        $variaveisPG[$item.Name] = $item.Value
        Remove-Item -LiteralPath "Env:$($item.Name)"
    }
    & initdb -D $pgdata -U casa_prototipo -A trust --encoding=UTF8 --no-locale | Out-Null
    Assert-Casa ($LASTEXITCODE -eq 0) 'initdb'
    & pg_ctl -D $pgdata -l (Join-Path $areaTeste 'postgres.log') -o "-h 127.0.0.1 -p $Porta" -w -t 15 start
    Assert-Casa ($LASTEXITCODE -eq 0) 'início do PostgreSQL isolado'
    $iniciado = $true
    foreach ($banco in @($origem, $restaurado, $vazio)) {
        & createdb -w -h 127.0.0.1 -p $Porta -U casa_prototipo $banco
        Assert-Casa ($LASTEXITCODE -eq 0) 'criação da base fictícia'
        Assert-Casa ((Invoke-SqlTeste $banco 'SELECT current_database(),inet_server_port()') -ceq "$banco|$Porta") 'porta e base isoladas'
    }
    $null = Invoke-SqlTeste $origem @'
CREATE TABLE marcador (id serial PRIMARY KEY, conteudo text NOT NULL);
INSERT INTO marcador (conteudo)
SELECT 'MARCADOR-FICTICIO-' || x || repeat(md5(x::text), 8)
FROM generate_series(1, 400) x;
CREATE TABLE vinculo (id integer PRIMARY KEY REFERENCES marcador(id), ativo boolean);
INSERT INTO vinculo VALUES (3,true),(400,false);
SELECT setval('marcador_id_seq', 900);
CREATE ROLE casa_sem_leitura LOGIN;
'@
    foreach ($chave in @($chaveA, $chaveB)) {
        & $keygen -o $chave 2>$null
        Assert-Casa ($LASTEXITCODE -eq 0) 'geração da identidade fictícia'
    }
    $publica = & $keygen -y $chaveA 2>$null
    Assert-Casa ($LASTEXITCODE -eq 0) 'leitura da chave pública'
    $backup = @{
        HostBanco = '127.0.0.1'; Porta = $Porta; Banco = $origem; Usuario = 'casa_prototipo'
        AreaPrivada = $area; DestinoLocal = $destino; Destinatario = $publica; Age = $ageExe
    }

    $primeiro = & $scriptBackup @backup
    Assert-CopiaOriginal
    Assert-Limpeza
    'OK backup e verificação da cópia cifrada'

    $falha = $backup.Clone()
    $falha.Banco = 'casa_inexistente'
    Assert-Falha 'geracao-verificacao' { & $scriptBackup @falha }
    Assert-Limpeza
    'OK falha de conexão a banco inexistente'

    Assert-Casa ((Invoke-SqlTeste $origem 'SELECT 1' 'casa_sem_leitura') -eq '1') 'papel de falha conectado'
    $falha = $backup.Clone()
    $falha.Usuario = 'casa_sem_leitura'
    Assert-Falha 'geracao-verificacao' { & $scriptBackup @falha }
    Assert-Limpeza
    'OK falha na geração após conectar com papel sem leitura'

    $travaCofre = Enter-CasaTrava $destino 'cofre-casa.lock'
    try { Assert-Falha 'armazenamento' { & $scriptBackup @backup } }
    finally { $travaCofre.Dispose() }
    Assert-Limpeza
    'OK falha de armazenamento e preservação da cópia anterior'

    $recuperacao = @{
        HostBanco = '127.0.0.1'; Porta = $Porta; Banco = $vazio; Usuario = 'casa_prototipo'
        AreaPrivada = $area; ArquivoCifrado = $primeiro.Arquivo; Identidade = $chaveB
        ConfirmarBancoDescartavel = $true; Age = $ageExe
    }
    Assert-Falha 'descriptografia' { & $scriptRestaura @recuperacao }
    Assert-Limpeza
    'OK chave incorreta'

    $corrompido = Join-Path $areaTeste 'corrompido.age'
    [byte[]]$bytes = [IO.File]::ReadAllBytes($primeiro.Arquivo)
    $bytes[-1] = $bytes[-1] -bxor 1
    [IO.File]::WriteAllBytes($corrompido, $bytes)
    $recuperacao.ArquivoCifrado = $corrompido
    $recuperacao.Identidade = $chaveA
    Assert-Falha 'descriptografia' { & $scriptRestaura @recuperacao }
    Assert-Casa ((Invoke-SqlTeste $vazio "SELECT count(*) FROM pg_tables WHERE schemaname='public'") -eq '0') 'sem alterações após falha criptográfica'
    Assert-Limpeza
    'OK corrupção do payload e destino intacto'

    $exePsql = (Get-Command psql -CommandType Application).Source
    $bloqueador = Start-ProcessoTeste $exePsql @('-X','-qw','-h','127.0.0.1','-p',"$Porta",'-U','casa_prototipo','-d',$origem,
        '-v','ON_ERROR_STOP=1','-c','BEGIN; LOCK TABLE marcador IN ACCESS EXCLUSIVE MODE; SELECT pg_sleep(60); ROLLBACK;')
    Wait-CondicaoTeste {
        (Invoke-SqlTeste $origem "SELECT count(*) FROM pg_locks WHERE relation='marcador'::regclass AND mode='AccessExclusiveLock' AND granted") -eq '1'
    }
    $pidBloqueador = Invoke-SqlTeste $origem "SELECT pid FROM pg_locks WHERE relation='marcador'::regclass AND mode='AccessExclusiveLock' AND granted"
    Assert-Casa ($pidBloqueador -match '^\d+$') 'sessão fictícia que detém a trava'
    $exePwsh = (Get-Command pwsh -CommandType Application).Source
    $interrompido = Start-ProcessoTeste $exePwsh @('-NoProfile','-NonInteractive','-File',$scriptBackup,
        '-HostBanco','127.0.0.1','-Porta',"$Porta",'-Banco',$origem,'-Usuario','casa_prototipo',
        '-AreaPrivada',$area,'-DestinoLocal',$destino,'-Destinatario',$publica,'-Age',$ageExe)
    Wait-CondicaoTeste {
        (Invoke-SqlTeste $origem "SELECT count(*) FROM pg_stat_activity WHERE datname=current_database() AND application_name='pg_dump' AND wait_event_type='Lock'") -eq '1'
    }
    Assert-Falha 'trava' { & $scriptBackup @backup }
    'OK segunda execução recusada enquanto a primeira tinha a trava'
    Stop-ProcessoTeste $interrompido
    $interrompido = $null
    Stop-ProcessoTeste $bloqueador
    $bloqueador = $null
    # Fechar o cliente não encerra imediatamente o pg_sleep no servidor.
    $null = Invoke-SqlTeste $origem "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname=current_database() AND pid=$pidBloqueador"
    Assert-CopiaOriginal
    Assert-Casa (@(Get-ChildItem -LiteralPath $area -Directory -Filter 'exec-*').Count -eq 1) 'área interrompida mantida sob ACL privada'
    $segundo = & $scriptBackup @backup
    Assert-Limpeza
    Assert-Casa ((Get-FileHash -LiteralPath $primeiro.Arquivo -Algorithm SHA256).Hash -ceq $primeiro.SHA256Cifrado) 'cópia anterior intacta após interrupção e reinício'
    'OK interrupção real, limpeza no reinício e preservação do backup anterior'

    $recuperacao.Banco = $restaurado
    $recuperacao.ArquivoCifrado = $segundo.Arquivo
    $null = & $scriptRestaura @recuperacao
    $prova = @'
SELECT count(*), md5(string_agg(id::text || ':' || conteudo, ',' ORDER BY id)) FROM marcador;
SELECT md5(string_agg(id::text || ':' || ativo::text, ',' ORDER BY id)) FROM vinculo;
SELECT last_value, is_called FROM marcador_id_seq;
SELECT conname, pg_get_constraintdef(oid) FROM pg_constraint WHERE connamespace='public'::regnamespace ORDER BY conname;
'@
    Assert-Casa (((Invoke-SqlTeste $origem $prova) -join "`n") -ceq ((Invoke-SqlTeste $restaurado $prova) -join "`n")) 'linhas, sequência e restrições iguais'
    try {
        $null = & $scriptRestaura @recuperacao
        throw 'A segunda restauração deveria recusar um banco não vazio.'
    } catch {
        if ($_.Exception.Message -notlike "*etapa 'restauracao-postgresql'.") { throw }
    }
    Assert-Limpeza
    'OK recuperação completa em outro banco, comparação e guarda contra destino não vazio'

    $retencao = Join-Path $PSScriptRoot 'reter-backups-prototipo.ps1'
    $previa = @(& $retencao -DestinoLocal $destino -ManterUltimos 1)
    Assert-Casa ($previa.Count -eq 1 -and $previa[0].Acao -eq 'candidata' -and [IO.File]::Exists($primeiro.Arquivo)) 'prévia da retenção'
    $aplicada = @(& $retencao -DestinoLocal $destino -ManterUltimos 1 -Aplicar)
    Assert-Casa ($aplicada.Count -eq 1 -and -not [IO.File]::Exists($primeiro.Arquivo) -and [IO.File]::Exists($segundo.Arquivo)) 'retenção explícita'
    'OK retenção configurada separadamente e prévia sem exclusão'

    $resultados = foreach ($log in Get-ChildItem -LiteralPath $area -Filter 'evento-*.jsonl') {
        foreach ($linha in Get-Content -LiteralPath $log.FullName) {
            $evento = ConvertFrom-Json -InputObject $linha -AsHashtable
            Assert-Casa (($evento.Keys -join ',') -ceq 'utc,id,operacao,etapa,estado') 'campos permitidos no log'
            Assert-Casa ($evento.id -cmatch '\A[0-9a-f]{32}\z' -and $evento.operacao -match '^(backup|restauracao)$' -and
                $evento.estado -match '^(inicio|sucesso|falha)$' -and
                $evento.etapa -match '^(trava|geracao-verificacao|armazenamento|descriptografia|restauracao-postgresql|fim)$') 'valores do log sem dados sensíveis'
            $evento.estado
        }
    }
    Assert-Casa (@($resultados -eq 'sucesso').Count -eq 3 -and @($resultados -eq 'falha').Count -eq 7 -and
        @($resultados -eq 'inicio').Count -eq 11) 'eventos de sucesso, falha e interrupção sem resultado'
    'OK logs sem conteúdo sensível. Todos os ensaios passaram.'
} finally {
    try {
        Stop-ProcessoTeste $interrompido
        Stop-ProcessoTeste $bloqueador
        if ($iniciado) {
            & pg_ctl -D $pgdata -m fast -w -t 15 stop
            Assert-Casa ($LASTEXITCODE -eq 0) 'encerramento do PostgreSQL isolado'
        }
    } finally {
        [IO.File]::Delete($chaveA)
        [IO.File]::Delete($chaveB)
        foreach ($nome in $variaveisPG.Keys) { [Environment]::SetEnvironmentVariable($nome, $variaveisPG[$nome], 'Process') }
    }
}
