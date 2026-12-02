# Imagem Windows autocontida

A imagem inclui o executável gráfico, Java 21 privado, JavaFX nativo para
Windows x64, driver PostgreSQL, FXML, CSS e imagens. O PostgreSQL é provisionado
separadamente, conforme [ADMINISTRACAO.md](../ADMINISTRACAO.md).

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

Configure CASA_DB_URL, CASA_DB_USER e CASA_DB_PASSWORD externamente para a
conta Windows que vai executar o programa. Para uma sessão de testes, essas
variáveis podem ser fornecidas pelo processo que inicia o aplicativo. Use um
banco previamente preparado e uma conta JDBC com os privilégios da aplicação.
O login apresentado na interface é o da conta do Instituto C.A.S.A.

Copie a pasta Instituto CASA inteira e abra Instituto CASA.exe com duplo
clique. O executável usa o runtime da pasta distribuída. No destino bastam
Windows x64 e acesso ao PostgreSQL. Para imprimir ou salvar PDF, o Windows
precisa disponibilizar uma impressora adequada, como Microsoft Print to PDF.
A distribuição anterior continua disponível para suporte técnico.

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

## Próxima etapa

O MSI poderá empacotar a imagem validada. Defina um UpgradeCode estável,
atalhos e assinatura. Teste instalação, atualização e desinstalação em um
Windows limpo, com configuração, banco e arquivos do usuário fora da pasta
gerenciada pelo instalador. A configuração persistente de credenciais e
a interface de primeira configuração serão tratadas separadamente. O backup
manual continua com as dependências descritas no [manual](backup-manual.md).
