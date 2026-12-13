# Imagem Windows autocontida

A imagem inclui o executável gráfico, runtime Java 21 privado, JavaFX para
Windows x64, driver PostgreSQL, recursos da interface e JNA 5.19.1 para DPAPI.
O PostgreSQL é provisionado separadamente, conforme
[ADMINISTRACAO.md](../ADMINISTRACAO.md).

## Gerar a imagem

Use Windows x64, PowerShell 7.4+, Git, JDK 21 com jpackage e Maven 3.9.x.
O Maven resolve as versões declaradas no POM. A primeira geração pode precisar
de acesso ao repositório Maven configurado. Para uma entrega, comece pelo
commit aprovado com a árvore de trabalho limpa.

Na raiz do projeto, com JAVA_HOME apontando para o JDK 21 e mvn.cmd no PATH:

    ./scripts/empacotar-windows.ps1 -Versao 1.0.0

Use -Jdk e -Maven para informar caminhos explícitos quando necessário.
-Destino aceita uma pasta ainda inexistente, inclusive com espaços. Se ela for
omitida, o script usa target/windows-<versão>-<commit curto>. O build intermediário
fica em target/jpackage-<id>. Mantenha os artefatos gerados fora do Git.

    windows-<versão>-<commit curto>/
      manifesto.json
      Instituto CASA/
        Instituto CASA.exe
        app/
        runtime/

O manifesto registra versão, commit, condição da árvore, plataforma, versões
das ferramentas, tamanho e SHA-256 de cada arquivo da imagem. O JAR usa a
data do commit para as entradas do arquivo ZIP. O manifesto permite identificar
e verificar a imagem resultante, sem presumir identidade byte a byte entre
imagens geradas com toolchains diferentes.

## Executar

Copie a pasta Instituto CASA inteira e abra Instituto CASA.exe com duplo
clique. Na primeira execução de cada conta Windows, o formulário solicita
servidor, porta, banco, usuário e senha do PostgreSQL. Use uma base preparada
pelo responsável técnico e uma conta JDBC com os privilégios da aplicação.

1. Informe os dados e, para servidor remoto, selecione o certificado PEM da
   autoridade certificadora aprovado pelo responsável técnico. Use um
   arquivo X.509 de até 64 KB em uma unidade local. Caminhos de rede e pontos
   de redirecionamento são recusados.
2. Clique em **Testar conexão** para verificar as credenciais, o esquema e
   os privilégios JDBC. O salvamento repete a verificação com os mesmos bytes
   do certificado que serão protegidos.
3. Clique em **Salvar configuração**, feche e reabra o executável. Entre
   com o login e a senha institucionais.
4. Use **Configurar conexão** na tela de login quando precisar substituir a
   configuração. Preencha os dados novamente. A configuração anterior
   continua válida durante a execução e permanece no disco se houver falha
   na validação ou no salvamento.

Para conexão remota o aplicativo exige TLS e valida o certificado e o
hostname (modo verify-full). O modo local usa TCP de loopback, sem TLS.
Na interface, localhost aponta para 127.0.0.1. Para loopback IPv6,
informe ::1. Em falhas temporárias, confira o serviço e tente novamente.

A configuração fica em %LOCALAPPDATA%\InstitutoCASA\conexao.dat. DPAPI
protege em conjunto os componentes da URL, o usuário, a senha e o conteúdo
do certificado importado. Remover, editar ou mover o PEM original não afeta
a conexão salva. Para trocar a autoridade certificadora, salve uma nova
configuração. O arquivo tem formato versionado e é substituído atomicamente,
com acesso restrito à conta Windows. Configurações locais do formato anterior
continuam legíveis. Configurações remotas desse formato exigem reconfiguração
para incorporar o certificado. Após trocar de conta ou computador, configure
novamente. O arquivo não faz parte do backup do banco.

Em desenvolvimento e ensaios, casa.db.url, casa.db.user e casa.db.password
continuam tendo precedência sobre as variáveis CASA_DB_URL, CASA_DB_USER e
CASA_DB_PASSWORD correspondentes. Se qualquer definição externa existir,
a configuração inteira deve ser fornecida externamente. A interface não
grava essas credenciais. Evite fornecer senhas em argumentos do processo
ou em arquivos de inicialização. O modo externo pode apontar para uma
base de teste, seguindo sua própria configuração de transporte.

O runtime distribuído dispensa Java, Maven e IntelliJ no destino. Para
imprimir ou salvar PDF, o Windows precisa ter uma impressora adequada.
O backup manual tem dependências próprias, listadas no seu manual.

### Alcance do teste de conexão

O teste consulta apenas metadados e valida as tabelas e colunas dos fluxos
JDBC, incluindo PIA, Agenda, Relatórios e retenção. Confere as sequências das
três colunas de identidade e os privilégios efetivos de leitura, inclusão,
edição e exclusão usados pelos fluxos da aplicação. No PIA, a conta precisa
consultar e atualizar o envio. O teste não exige criar ou excluir planos. A
coluna `equipetecnica.identificador_profissional` precisa estar presente,
aceitar nulos e ser gravável como `text` ou `varchar` sem limite. O teste
verifica leitura, inclusão e edição da coluna pela conta JDBC. A
administração de contas também precisa
do privilégio de tabela que permita o bloqueio existente em EquipeTecnica.
Conceder UPDATE nessa tabela atende ao bloqueio sem introduzir privilégios de
manutenção, TRUNCATE ou superusuário. As sequências de identidade são usadas
implicitamente pelos INSERTs e dispensam grants diretos. Os perfis do
Instituto seguem sendo autorizados pelo aplicativo.

O teste não grava dados, não avança sequências e não executa migrações.
A validação não substitui um teste dos fluxos com a conta de aplicação.
Tipos, constraints, índices, políticas de linha, gatilhos e estados de dados
não são auditados integralmente. Os objetos são resolvidos conforme o
search_path da conta JDBC. A conta deve ter acesso ao banco e a seus esquemas.

### Bibliotecas nativas

Os JARs jna e jna-platform são distribuídos na versão 5.19.1, sob a opção
Apache 2.0. O diretório app/licencas contém a licença e o aviso da JNA e a
licença da libffi incorporada à DLL. Em 02/12/2026, a consulta ao OSV para os
dois artefatos Maven nessa versão não retornou avisos.

O manifesto SHA-256 inclui ambos os JARs e app/native/jnidispatch.dll,
extraída do JAR Maven para Windows x64. Antes de inicializar a JNA, o
aplicativo localiza a pasta nativa a partir do próprio JAR e confere o
conteúdo da DLL com o artefato JNA distribuído. Parâmetros JVM que indiquem
outro caminho são recusados. O carregamento desabilita a procura e a extração
alternativas do stub. As DLLs Win32 usadas pela proteção são vinculadas ao
diretório de sistema do Windows. DPAPI usa a Crypt32.dll, sem escopo de máquina
ou janelas de confirmação do sistema. A configuração persistente
fica indisponível se a proteção do Windows falhar. A pasta da aplicação
deve ser instalada sob controle do responsável técnico.

## Validação manual informada

Em 01/12/2026, o responsável pelo projeto informou que concluiu o roteiro
de validação manual do executável gerado a partir do commit
`699404367049fb145c58c4751914172e16449e83`. O roteiro abrangeu abertura
do executável, login, Painel, perfil do adolescente, revisão de retenção e
geração de PDF pelo Microsoft Print to PDF. O ambiente usou PostgreSQL
isolado e dados fictícios. O encerramento da instância de ensaio foi
confirmado após o teste.

O ensaio ocorreu neste computador. A validação da imagem em um Windows
limpo, sem Java ou ferramentas de desenvolvimento instalados, continua
pendente.

## Instalador MSI x64

O MSI instala o app-image em Arquivos de Programas para todas as contas
Windows. O assistente em português inclui a identidade do Instituto e cria
atalhos na área de trabalho e no menu Iniciar. Para remover, use
**Configurações > Aplicativos > Aplicativos instalados**. Abra pelo atalho
com a conta Windows de uso cotidiano e configure a conexão na primeira abertura.

### Geração

Use PowerShell 7.4+, SDK .NET x64 10.0.404 e a imagem gerada pelo jpackage
do Java 21. Baixe o SDK de fonte oficial, confira o SHA-512 nos metadados da
Microsoft e verifique a assinatura de dotnet.exe. O SDK pode ser extraído
em uma pasta de build sem alterar o PATH. Use DOTNET_CLI_HOME e NUGET_PACKAGES
para isolar o cache e DOTNET_GENERATE_ASPNET_CERTIFICATE=false para dispensar
o certificado de desenvolvimento do ASP.NET.

O build restaura WixToolset.Sdk e WixToolset.UI.wixext 7.0.1 pelo NuGet
oficial. O arquivo de lock fixa o conteúdo da extensão. Verifique as
assinaturas dos dois pacotes com dotnet nuget verify --all. Confirme antes
o aceite da EULA OSMF e a eventual obrigação de taxa. Depois execute:

    ./scripts/empacotar-msi.ps1 -Imagem 'C:\build\imagem' -DotNet 'C:\tools\dotnet\dotnet.exe' -AceitarEulaWix

A pasta da imagem deve conter manifesto.json e a subpasta Instituto CASA.
A versão é a da imagem. Para outra imagem aprovada informe -CommitImagem.
O script confere o conjunto de arquivos e os hashes e grava o pacote e
seu SHA-256 em target/msi-<versão>. O commit padrão é o da imagem 1.0.2.
O destino usa Windows Installer. O runtime Java 21 e seus avisos acompanham
o aplicativo. Maven, .NET e WiX são ferramentas de build.

### Atualização e dados

Publique versões crescentes de três partes e mantenha o UpgradeCode.
Cada release usa um MSI completo. A remoção da versão anterior ocorre
dentro da transação do Windows Installer. Feche o aplicativo em todas
as sessões antes de atualizar ou remover. O MSI verifica o processo
antes de alterar arquivos. Evite reabrir o aplicativo durante o processo.

O MSI gerencia binários e atalhos. A configuração DPAPI em
%LOCALAPPDATA%\InstitutoCASA\conexao.dat, o PostgreSQL e os backups
permanecem fora da instalação. A preparação do banco, a execução de
migrações e o [backup manual](backup-manual.md) são procedimentos separados.

### Validação manual

Em 02/12/2026, o responsável pelo projeto confirmou a instalação do MSI
1.0.2, a abertura do aplicativo instalado, a configuração do PostgreSQL
fictício pela interface, o teste de conexão e compatibilidade do esquema,
o salvamento da configuração persistente e a reabertura do aplicativo.

Continuam pendentes o ensaio em Windows limpo, a conferência visual do
assistente, do logotipo e de cada atalho, o uso por conta comum sem elevação,
a proteção contra escrita nos binários e o login institucional. Use duas
versões crescentes em ambiente isolado para testar atualização, rollback
após falha, bloqueio com o aplicativo aberto e recusa de downgrade. Teste
também desinstalação e reinstalação e confira a preservação do DPAPI,
do banco e dos backups.

O MSI de ensaio está sem assinatura digital. Verifique seu SHA-256 por
um canal confiável. O Windows pode mostrar publicador desconhecido ou
bloquear a abertura conforme sua política. Assinatura institucional e
ensaio em Windows limpo permanecem pendentes.
