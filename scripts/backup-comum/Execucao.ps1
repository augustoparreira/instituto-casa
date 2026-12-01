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
        Estado = 'sucesso'
        Raiz = $raiz
    }
    $trava = $null
    $pasta = $null
    Write-CasaEvento $contexto 'inicio'
    try {
        $trava = Enter-CasaTrava $raiz 'execucao.lock'
        $contexto.Etapa = 'limpeza-anterior'
        foreach ($anterior in (Get-ChildItem -LiteralPath $raiz -Force -Directory -Filter 'exec-*')) {
            Remove-CasaAreaExecucao $anterior
        }
        $contexto.Etapa = 'preparacao'
        $pasta = [IO.Directory]::CreateDirectory((Join-Path $raiz "exec-$id"))
        try {
            $resultado = & $Acao $contexto $pasta.FullName
        } finally {
            try { Remove-CasaAreaExecucao $pasta }
            catch { $contexto.Etapa = 'limpeza'; throw }
        }
        if ($contexto.Estado -eq 'sucesso') { $contexto.Etapa = 'fim' }
        Write-CasaEvento $contexto $contexto.Estado
        return $resultado
    } catch {
        Write-CasaEvento $contexto 'falha'
        throw "Execução $id falhou na etapa '$($contexto.Etapa)'."
    } finally {
        if ($null -ne $trava) { $trava.Dispose() }
    }
}
