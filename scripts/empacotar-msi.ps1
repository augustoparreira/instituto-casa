#requires -Version 7.4
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Imagem,
    [Parameter(Mandatory)][string]$DotNet,
    [ValidatePattern('^[0-9a-f]{40}$')][string]$CommitImagem = '3521cfc263731a28e216708ccbf64773e680baa4',
    [string]$Destino,
    [switch]$AceitarEulaWix
)
$ErrorActionPreference = 'Stop'
if (!$IsWindows) { throw 'Gere o MSI no Windows.' }
if (!$AceitarEulaWix) { throw 'Confirme a EULA OSMF do WiX antes de usar -AceitarEulaWix.' }

$base = (Resolve-Path -LiteralPath $Imagem).Path
$dotnetExe = (Resolve-Path -LiteralPath $DotNet).Path
$manifesto = Get-Content -LiteralPath (Join-Path $base 'manifesto.json') -Raw | ConvertFrom-Json
$versao = [string]$manifesto.versao
if ($manifesto.commit -cne $CommitImagem -or $manifesto.arvoreLimpa -ne $true -or
    $manifesto.plataforma -ne 'windows-x64' -or $versao -notmatch '^(0|[1-9]\d{0,2})\.(0|[1-9]\d{0,2})\.(0|[1-9]\d{0,4})$') {
    throw 'A imagem precisa corresponder ao commit, plataforma e versão aprovados.'
}
$v = [version]$versao
if ($v.Major -gt 255 -or $v.Minor -gt 255 -or $v.Build -gt 65535) { throw 'Versão fora dos limites do MSI.' }
$imagem = Join-Path $base 'Instituto CASA'
if ((Get-Item -LiteralPath $imagem -Force).Attributes -band [IO.FileAttributes]::ReparsePoint) {
    throw 'A raiz da imagem é um redirecionamento.'
}
$esperados = [System.Collections.Generic.Dictionary[string,string]]::new([StringComparer]::OrdinalIgnoreCase)
foreach ($item in $manifesto.arquivos) {
    $rel = [string]$item.caminho
    $hash = [string]$item.sha256
    if ($hash -notmatch '^[0-9a-fA-F]{64}$' -or $rel -notmatch '^(Instituto CASA\.exe|(?:app|runtime)/[^:\\]+|\.jpackage\.xml)$' -or
        $rel -match '(^|/)(?:\.{1,2}(/|$)|conexao\.dat$)|\.(pem|key|pfx|p12|dump|sql|age|bak|cmd|ps1)$') {
        throw "Entrada não permitida na imagem: $rel"
    }
    $esperados.Add($rel, $hash)
}
foreach ($necessario in 'Instituto CASA.exe','app/Instituto CASA.cfg','app/native/jnidispatch.dll','runtime/release','runtime/bin/server/jvm.dll') {
    if (!$esperados.ContainsKey($necessario)) { throw "Arquivo obrigatório ausente: $necessario" }
}
foreach ($item in Get-ChildItem -LiteralPath $imagem -Recurse -Force) {
    if ($item.Attributes -band [IO.FileAttributes]::ReparsePoint) { throw 'A imagem contém um redirecionamento.' }
    if ($item.PSIsContainer) { continue }
    $rel = [IO.Path]::GetRelativePath($imagem, $item.FullName).Replace('\','/')
    if (!$esperados.ContainsKey($rel) -or (Get-FileHash -LiteralPath $item.FullName -Algorithm SHA256).Hash -ne $esperados[$rel]) {
        throw "Arquivo ausente do manifesto ou hash divergente: $rel"
    }
    [void]$esperados.Remove($rel)
}
if ($esperados.Count) { throw 'A imagem não contém todos os arquivos do manifesto.' }

$raiz = Split-Path $PSScriptRoot -Parent
if (!$Destino) { $Destino = Join-Path $raiz "target/msi-$versao" }
$saida = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Destino)
if (Test-Path -LiteralPath $saida) { throw 'O diretório de saída já existe.' }
$build = Join-Path $raiz ('target/wix-' + [guid]::NewGuid().ToString('N'))
$arte = Join-Path $build 'identidade'
New-Item -ItemType Directory -Path $arte | Out-Null

Add-Type -AssemblyName System.Drawing.Common
$logo = [Drawing.Image]::FromFile((Join-Path $raiz 'src/main/resources/View/logo-casa.jpeg'))
$icone = [Drawing.Icon]::ExtractAssociatedIcon((Join-Path $imagem 'Instituto CASA.exe'))
try {
    $stream = [IO.File]::Create((Join-Path $arte 'casa.ico'))
    try { $icone.Save($stream) } finally { $stream.Dispose() }
    foreach ($layout in @(@('banner.bmp',493,58,44), @('dialogo.bmp',493,312,108))) {
        $bmp = [Drawing.Bitmap]::new($layout[1],$layout[2],[Drawing.Imaging.PixelFormat]::Format24bppRgb)
        $g = [Drawing.Graphics]::FromImage($bmp)
        try {
            $g.Clear([Drawing.Color]::FromArgb(25,82,62))
            $g.InterpolationMode = [Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
            $escala = $layout[3] / [Math]::Max($logo.Width,$logo.Height)
            $x = if ($layout[2] -eq 58) { 437 } else { 27 }
            $y = if ($layout[2] -eq 58) { 7 } else { 31 }
            if ($layout[2] -ne 58) { $g.FillRectangle([Drawing.Brushes]::White,164,0,329,312) }
            $g.DrawImage($logo,$x,$y,[int]($logo.Width*$escala),[int]($logo.Height*$escala))
            $bmp.Save((Join-Path $arte $layout[0]),[Drawing.Imaging.ImageFormat]::Bmp)
        } finally { $g.Dispose(); $bmp.Dispose() }
    }
} finally { $icone.Dispose(); $logo.Dispose() }

$proj = Join-Path $raiz 'installer/windows/InstitutoCasa.wixproj'
$certificadoAnterior = $env:DOTNET_GENERATE_ASPNET_CERTIFICATE
$env:DOTNET_GENERATE_ASPNET_CERTIFICATE = 'false'
Push-Location $raiz
try {
    $sdk = & $dotnetExe --version
    if ($LASTEXITCODE -ne 0 -or $sdk -ne '10.0.404') { throw 'Use o SDK .NET x64 10.0.404.' }
    $opcoes = @('build', $proj, '-c', 'Release', "-p:OutputPath=$(Join-Path $build bin)", "-p:AppImage=$imagem",
        "-p:BrandingDir=$arte", "-p:CasaVersion=$versao", '-p:AcceptEula=wix7',
        '-p:RestoreLockedMode=true', '--source', 'https://api.nuget.org/v3/index.json')
    & $dotnetExe @opcoes
    if ($LASTEXITCODE) { throw 'Falha ao gerar ou validar o MSI.' }
} finally {
    $env:DOTNET_GENERATE_ASPNET_CERTIFICATE = $certificadoAnterior
    Pop-Location
}
$msi = @(Get-ChildItem -LiteralPath (Join-Path $build 'bin') -Recurse -Filter 'InstitutoCasa.msi' -File)
if ($msi.Count -ne 1) { throw 'Esperado um MSI na saída do WiX.' }
New-Item -ItemType Directory -Path $saida | Out-Null
$arquivo = Join-Path $saida "Instituto-CASA-$versao-x64.msi"
Copy-Item -LiteralPath $msi[0].FullName -Destination $arquivo
$hash = (Get-FileHash -LiteralPath $arquivo -Algorithm SHA256).Hash.ToLowerInvariant()
Set-Content -LiteralPath "$arquivo.sha256" -Value "$hash  $([IO.Path]::GetFileName($arquivo))" -Encoding ascii
Write-Output "MSI: $arquivo"
Write-Output "SHA-256: $hash"