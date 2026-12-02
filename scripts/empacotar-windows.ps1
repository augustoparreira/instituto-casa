#requires -Version 7.4
[CmdletBinding()]
param(
    [string]$Jdk = $env:JAVA_HOME,
    [string]$Maven = 'mvn.cmd',
    [string]$Destino,
    [ValidatePattern('^\d{1,3}\.\d{1,3}\.\d{1,5}$')][string]$Versao = '1.0.0'
)

$ErrorActionPreference = 'Stop'
if (-not $IsWindows) { throw 'Gere a imagem em Windows.' }
if (-not $Jdk) { throw 'Informe -Jdk ou configure JAVA_HOME com o JDK 21.' }
$jdkPath = (Resolve-Path -LiteralPath $Jdk).Path
$jpackage = Join-Path $jdkPath 'bin/jpackage.exe'
$jdkVersao = & $jpackage --version
if ($LASTEXITCODE -ne 0 -or $jdkVersao -notmatch '^21\.') { throw 'jpackage do JDK 21 é obrigatório.' }
$jdkInfo = Get-Content -LiteralPath (Join-Path $jdkPath 'release')
if ($jdkInfo -notcontains 'OS_ARCH="x86_64"') { throw 'O pacote atual exige um JDK Windows x64.' }
$mvn = (Get-Command -Name $Maven -CommandType Application).Source

function Exportar-EntradaJar([string]$Jar, [string]$Entrada, [string]$Destino) {
    $zip = [IO.Compression.ZipFile]::OpenRead($Jar)
    try {
        $entradas = @($zip.Entries | Where-Object FullName -ceq $Entrada)
        if ($entradas.Count -ne 1) { throw "Entrada ausente ou duplicada no artefato JNA: $Entrada" }
        [IO.Compression.ZipFileExtensions]::ExtractToFile($entradas[0], $Destino)
    } finally { $zip.Dispose() }
}

function New-CasaIcone([string]$Origem, [string]$Saida) {
    Add-Type -AssemblyName System.Drawing.Common
    $imagem = [Drawing.Image]::FromFile($Origem)
    $quadrado = [Drawing.Bitmap]::new(48, 48)
    $grafico = [Drawing.Graphics]::FromImage($quadrado)
    $png = [IO.MemoryStream]::new()
    try {
        $grafico.InterpolationMode = [Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
        $escala = 48.0 / [Math]::Max($imagem.Width, $imagem.Height)
        $largura = [int]($imagem.Width * $escala)
        $altura = [int]($imagem.Height * $escala)
        $grafico.DrawImage($imagem, [int]((48 - $largura) / 2), [int]((48 - $altura) / 2), $largura, $altura)
        $quadrado.Save($png, [Drawing.Imaging.ImageFormat]::Png)
        $ico = [IO.BinaryWriter]::new([IO.File]::Create($Saida))
        try {
            # Cabeçalho ICO e diretório para uma imagem PNG de 48 × 48.
            $ico.Write([byte[]]@(0,0,1,0,1,0,48,48,0,0,1,0,32,0))
            $ico.Write([int]$png.Length)
            $ico.Write([int]22)
            $ico.Write($png.ToArray())
        } finally { $ico.Dispose() }
    } finally {
        $png.Dispose()
        $grafico.Dispose()
        $quadrado.Dispose()
        $imagem.Dispose()
    }
}

$projeto = Split-Path -Parent $PSScriptRoot
$envAnterior = $env:JAVA_HOME
Push-Location -LiteralPath $projeto
try {
    $commit = git rev-parse HEAD
    if ($LASTEXITCODE -ne 0) { throw 'Não foi possível identificar o commit do projeto.' }
    $timestamp = git show -s --format=%ct $commit
    if ($LASTEXITCODE -ne 0) { throw 'Não foi possível identificar a data do commit.' }
    $alteracoes = @(git --no-optional-locks status --porcelain)
    if ($LASTEXITCODE -ne 0) { throw 'Não foi possível verificar a árvore de trabalho.' }
    if (-not $Destino) { $Destino = Join-Path $projeto "target/windows-$Versao-$($commit.Substring(0, 8))" }
    $saida = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Destino)
    if (Test-Path -LiteralPath $saida) { throw "Destino já existe: $saida" }

    $env:JAVA_HOME = $jdkPath
    $mavenInfo = & $mvn -B '-Dstyle.color=never' -v
    if ($LASTEXITCODE -ne 0) { throw 'Não foi possível consultar a versão do Maven.' }
    $trabalho = Join-Path $projeto ('target/jpackage-' + [guid]::NewGuid().ToString('N'))
    $build = Join-Path $trabalho 'maven'
    $entrada = Join-Path $trabalho 'entrada'
    $fx = Join-Path $entrada 'fx'
    New-Item -ItemType Directory -Path $fx | Out-Null

    & $mvn -B -ntp -Pwindows-app-image "-Dcasa.buildDir=$build" "-Dproject.build.outputTimestamp=$timestamp" '-Dmaven.test.skip=true' package
    if ($LASTEXITCODE -ne 0) { throw 'Falha no build Maven.' }
    $jars = @(Get-ChildItem -LiteralPath $build -File -Filter '*.jar')
    if ($jars.Count -ne 1) { throw 'Esperado exatamente um JAR da aplicação.' }
    Copy-Item -LiteralPath $jars[0].FullName -Destination $entrada

    $dependencias = @(Get-ChildItem -LiteralPath (Join-Path $build 'runtime-dependencies') -File -Filter '*.jar')
    foreach ($modulo in @('base','graphics','controls','fxml')) {
        $nativa = @($dependencias | Where-Object Name -like "javafx-$modulo-*-win.jar")
        if ($nativa.Count -ne 1) { throw "Dependência JavaFX Windows x64 ausente ou duplicada: $modulo." }
        Copy-Item -LiteralPath $nativa[0].FullName -Destination $fx
    }
    if (@($dependencias | Where-Object Name -like 'postgresql-*.jar').Count -ne 1) { throw 'Driver PostgreSQL ausente ou duplicado.' }
    foreach ($jar in $dependencias | Where-Object Name -notlike 'javafx-*') {
        Copy-Item -LiteralPath $jar.FullName -Destination $entrada
    }

    $jna = @($dependencias | Where-Object Name -match '^jna-\d')
    $jnaPlatform = @($dependencias | Where-Object Name -like 'jna-platform-*.jar')
    if ($jna.Count -ne 1 -or $jna[0].Name -ne 'jna-5.19.1.jar' -or
            $jnaPlatform.Count -ne 1 -or $jnaPlatform[0].Name -ne 'jna-platform-5.19.1.jar') {
        throw 'O pacote requer os dois artefatos JNA 5.19.1.'
    }
    $nativo = Join-Path $entrada 'native'
    $licencas = Join-Path $entrada 'licencas'
    New-Item -ItemType Directory -Path $nativo, $licencas | Out-Null
    Exportar-EntradaJar $jna[0].FullName 'com/sun/jna/win32-x86-64/jnidispatch.dll' (Join-Path $nativo 'jnidispatch.dll')
    Exportar-EntradaJar $jna[0].FullName 'META-INF/AL2.0' (Join-Path $licencas 'Apache-2.0.txt')
    Exportar-EntradaJar $jna[0].FullName 'META-INF/LICENSE' (Join-Path $licencas 'JNA.txt')
    Copy-Item -LiteralPath (Join-Path $projeto 'docs/licencas/libffi-jna.txt') -Destination $licencas

    $icone = Join-Path $trabalho 'casa.ico'
    New-CasaIcone (Join-Path $projeto 'src/main/resources/View/logo-casa.jpeg') $icone
    $argumentos = @(
        '--type', 'app-image', '--name', 'Instituto CASA', '--app-version', $Versao,
        '--vendor', 'Instituto C.A.S.A.', '--dest', $saida, '--input', $entrada,
        '--main-jar', $jars[0].Name, '--main-class', 'br.edu.unespar.trabalho.Main',
        '--icon', $icone, '--add-modules', 'java.se,jdk.crypto.ec,jdk.unsupported',
        '--java-options', '--module-path=$APPDIR/fx',
        '--java-options', '--add-modules=javafx.controls,javafx.fxml',
        '--java-options', '-Djna.boot.library.path=$APPDIR/native',
        '--java-options', '-Djna.nosys=true',
        '--java-options', '-Djna.noclasspath=true',
        '--java-options', '-Djna.nounpack=true'
    )
    & $jpackage @argumentos
    if ($LASTEXITCODE -ne 0) { throw 'Falha ao gerar o app-image.' }

    $imagem = Join-Path $saida 'Instituto CASA'
    $executavel = Join-Path $imagem 'Instituto CASA.exe'
    if (-not (Test-Path -LiteralPath $executavel -PathType Leaf)) { throw 'Executável não encontrado após o empacotamento.' }
    $prefixo = (Resolve-Path -LiteralPath $imagem).Path
    $arquivos = @(Get-ChildItem -LiteralPath $imagem -Recurse -Force -File | Sort-Object FullName)
    $manifesto = [ordered]@{
        versao = $Versao
        commit = $commit
        arvoreLimpa = ($alteracoes.Count -eq 0)
        plataforma = 'windows-x64'
        java = $jdkInfo | Where-Object { $_ -match '^(JAVA_VERSION|JAVA_RUNTIME_VERSION|IMPLEMENTOR)=' }
        jpackage = $jdkVersao
        maven = ($mavenInfo | Select-String 'Apache Maven' | Select-Object -First 1).Line
        powershell = $PSVersionTable.PSVersion.ToString()
        bytesImagem = ($arquivos | Measure-Object -Property Length -Sum).Sum
        arquivos = @($arquivos | ForEach-Object {
            [ordered]@{
                caminho = [IO.Path]::GetRelativePath($prefixo, $_.FullName).Replace('\','/')
                sha256 = (Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash.ToLowerInvariant()
            }
        })
    }
    $manifesto | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath (Join-Path $saida 'manifesto.json') -Encoding utf8
    Write-Output "Executável: $executavel"
} finally {
    $env:JAVA_HOME = $envAnterior
    Pop-Location
}
