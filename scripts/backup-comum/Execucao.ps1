function Get-CasaDiretorioLocal([string]$Caminho) {
    $item = Get-Item -LiteralPath $Caminho -Force
    if ($item -isnot [IO.DirectoryInfo] -or $item.FullName -notmatch '^[A-Za-z]:\\') {
        throw 'Informe um diretório local do Windows.'
    }
    for ($atual = $item; $null -ne $atual; $atual = $atual.Parent) {
        if ($atual.Attributes -band [IO.FileAttributes]::ReparsePoint) {
            throw 'Junções, links e pontos de montagem não são aceitos.'
        }
    }
    return $item
}

function Initialize-CasaAreaPrivada([string]$Caminho) {
    $pasta = [IO.DirectoryInfo]::new($ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Caminho))
    if ($null -eq $pasta.Parent) { throw 'Informe uma subpasta privada.' }
    $null = Get-CasaDiretorioLocal $pasta.Parent.FullName
    if ([IO.DriveInfo]::new($pasta.Root.FullName).DriveFormat -ne 'NTFS') { throw 'A área privada exige NTFS.' }
    $sid = [Security.Principal.WindowsIdentity]::GetCurrent().User
    if (-not $pasta.Exists) {
        $acl = [Security.AccessControl.DirectorySecurity]::new()
        $acl.SetOwner($sid)
        $acl.SetAccessRuleProtection($true, $false)
        $heranca = [Security.AccessControl.InheritanceFlags]'ContainerInherit,ObjectInherit'
        $acl.AddAccessRule([Security.AccessControl.FileSystemAccessRule]::new(
            $sid, 'FullControl', $heranca, 'None', 'Allow'))
        [IO.FileSystemAclExtensions]::Create($pasta, $acl)
    }
    $pasta = Get-CasaDiretorioLocal $pasta.FullName
    $acl = Get-Acl -LiteralPath $pasta.FullName
    $regras = @($acl.GetAccessRules($true, $true, [Security.Principal.SecurityIdentifier]))
    if (-not $acl.AreAccessRulesProtected -or $acl.GetOwner([Security.Principal.SecurityIdentifier]) -ne $sid -or
        $regras.Count -ne 1 -or $regras[0].IdentityReference -ne $sid -or
        $regras[0].AccessControlType -ne 'Allow' -or $regras[0].FileSystemRights -ne 'FullControl' -or
        $regras[0].InheritanceFlags -ne [Security.AccessControl.InheritanceFlags]'ContainerInherit,ObjectInherit' -or
        $regras[0].PropagationFlags -ne 'None') {
        throw 'Use uma área privada criada pelo protótipo, com acesso exclusivo da conta executora.'
    }
    return $pasta.FullName
}

function Enter-CasaTrava([string]$Diretorio, [string]$Nome) {
    $arquivo = Join-Path $Diretorio $Nome
    if ([IO.File]::Exists($arquivo) -and
        ([IO.File]::GetAttributes($arquivo) -band [IO.FileAttributes]::ReparsePoint)) {
        throw 'Arquivo de trava inválido.'
    }
    return [IO.File]::Open($arquivo, 'OpenOrCreate', 'ReadWrite', 'None')
}

function Remove-CasaAreaExecucao([IO.DirectoryInfo]$Pasta) {
    if ($Pasta.Name -cnotmatch '\Aexec-[0-9a-f]{32}\z' -or
        ($Pasta.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
        throw 'Diretório de execução inválido.'
    }
    $itens = @(Get-ChildItem -LiteralPath $Pasta.FullName -Force)
    foreach ($item in $itens) {
        if ($item -isnot [IO.FileInfo] -or ($item.Attributes -band [IO.FileAttributes]::ReparsePoint) -or
            $item.Name -cnotmatch '\A(casa-[0-9]{8}-[0-9]{6}-[0-9]{3}-[0-9a-f]{8}\.backup(\.partial)?|cifrado\.age|recuperacao\.backup|inventario-[0-9a-f]{32}\.tmp|recibo\.tmp)\z') {
            throw 'Arquivo inesperado na área de execução.'
        }
    }
    foreach ($item in $itens) { [IO.File]::Delete($item.FullName) }
    [IO.Directory]::Delete($Pasta.FullName, $false)
}

function Write-CasaEvento($Contexto, [string]$Estado) {
    $entrada = [ordered]@{
        utc = [DateTime]::UtcNow.ToString('o')
        id = $Contexto.Id
        operacao = $Contexto.Operacao
        etapa = $Contexto.Etapa
        estado = $Estado
    }
    $linha = ConvertTo-Json -InputObject $entrada -Compress
    [IO.File]::AppendAllText($Contexto.Log, $linha + [Environment]::NewLine)
}

function Invoke-CasaRotina([string]$AreaPrivada, [string]$Operacao, [scriptblock]$Acao) {
    try { $raiz = Initialize-CasaAreaPrivada $AreaPrivada }
    catch { throw 'Falha ao preparar ou validar a área privada.' }
    $id = [Guid]::NewGuid().ToString('N')
    $contexto = @{
        Id = $id
        Log = Join-Path $raiz "evento-$id.jsonl"
        Operacao = $Operacao
        Etapa = 'trava'
        Estado = 'falha'
        Raiz = $raiz
        Dados = @{}
        Avisos = [Collections.Generic.List[string]]::new()
    }
    $trava = $null
    $pasta = $null
    $registrouInicio = $false
    try {
        try {
            Write-CasaEvento $contexto 'inicio'
            $registrouInicio = $true
        } catch {
            $contexto.Etapa = 'log-inicial'
            $contexto.Avisos.Add('Não foi possível abrir o log inicial. Peça ao técnico para conferir a área privada.')
            return $contexto
        }
        $trava = Enter-CasaTrava $raiz 'execucao.lock'
        $contexto.Etapa = 'limpeza-anterior'
        foreach ($anterior in (Get-ChildItem -LiteralPath $raiz -Force -Directory -Filter 'exec-*')) {
            Remove-CasaAreaExecucao $anterior
        }
        $contexto.Etapa = 'preparacao'
        $pasta = [IO.Directory]::CreateDirectory((Join-Path $raiz "exec-$id"))
        & $Acao $contexto $pasta.FullName | Out-Null
    } catch {
        if ($contexto.Estado -eq 'sucesso' -or $contexto.Dados.Local) {
            $contexto.Estado = 'parcial'
            $contexto.Avisos.Add("A etapa '$($contexto.Etapa)' não foi concluída. Procure o responsável técnico.")
        }
    } finally {
        if ($null -ne $pasta) {
            try { Remove-CasaAreaExecucao $pasta }
            catch {
                $contexto.Avisos.Add('A limpeza da área privada falhou. Pode haver arquivos em claro. Mantenha o acesso restrito e acione o técnico antes de uma nova operação.')
            }
        }
        if ($null -ne $trava) {
            try { $trava.Dispose() }
            catch { $contexto.Avisos.Add('Não foi possível liberar a trava da área privada. Acione o responsável técnico.') }
        }
        if ($contexto.Estado -eq 'sucesso') {
            if ($contexto.Avisos.Count) { $contexto.Estado = 'parcial'; $contexto.Etapa = 'pos-operacao' }
            else { $contexto.Etapa = 'fim' }
        }
        try {
            if ($registrouInicio) { Write-CasaEvento $contexto $contexto.Estado }
        } catch {
            $contexto.Avisos.Add('Não foi possível registrar o resultado no log. Guarde esta mensagem e avise o responsável técnico.')
            if ($contexto.Estado -eq 'sucesso') { $contexto.Estado = 'parcial' }
        }
    }
    return $contexto
}

function Write-CasaResultado($Resultado, [string]$Falha, [string]$Indeterminado) {
    $etapa = "Execução $($Resultado.Id), etapa '$($Resultado.Etapa)'."
    $codigo = switch ($Resultado.Estado) {
        'sucesso' { Write-Host 'SUCESSO'; 0 }
        'parcial' { Write-Host "SUCESSO PARCIAL - $etapa"; 2 }
        'indeterminado' { Write-Host "RESULTADO NÃO CONFIRMADO - $etapa $Indeterminado"; 3 }
        default { Write-Host "FALHA - $etapa $Falha"; 1 }
    }
    foreach ($aviso in $Resultado.Avisos) { Write-Host "AVISO - $aviso" }
    return $codigo
}
