# Guia técnico de manutenção

## Projeto e versão

Aplicação Java 21 com JavaFX 21.0.2, JDBC PostgreSQL 42.7.2, FXML e CSS.
`pom.xml` declara dependências; `src/main/java` contém controladores, serviços,
DAOs e modelos; `src/main/resources/View` contém telas, estilos e imagem;
`sql` contém migrações e carga fictícia; `scripts` contém verificações,
distribuição e backup. Registre o hash Git e a versão das ferramentas junto
com qualquer distribuição entregue. A `feature/integracao-final` recebeu as
correções de usabilidade no commit `03197d99940750db9086495e63d380bea2c40c08`
por fast-forward a partir de `add761c92e5e39d4a7e6cefb3dad673cb561a311`.
Em `feature/consolidacao-permissoes`, a matriz ampliada da Equipe Técnica
é uma decisão de projeto. A confirmação formal da ONG e a incorporação
da matriz na versão estável continuam pendentes. Backup manual e retenção
já fazem parte da base estável `182e169`.

## Preparar e atualizar uma base

Use um servidor e banco explicitamente identificados. Antes de qualquer
migração, confirme o destino, interrompa as sessões do aplicativo e produza
um backup recuperável. Para uma base nova, aplique o esquema base e, em ordem,
`sql/ajustes_cadastro_frequencia.sql`, `sql/agenda.sql`,
`sql/relatorios_acompanhamento.sql`, `sql/usuarios_seguranca.sql`,
`sql/desligamento_institucional.sql`, `sql/identificador_profissional.sql` e
`sql/permissoes_individuais.sql` e `sql/controle_versao_frequencia.sql`. O esquema
base utilizado nos ensaios está em `src/test/resources/schema_original.sql`;
um técnico deve conferir se corresponde à instalação institucional antes de
usá-lo fora de testes. Use `psql -v ON_ERROR_STOP=1` nas migrações.

### Atualizar o cadastro de profissionais

Na base já atualizada até a retenção, aplique `sql/identificador_profissional.sql`
antes de criar o primeiro administrador ou usar o novo cadastro, apontando
explicitamente para a base autorizada.
A migração adiciona uma coluna de texto opcional, sem valor padrão ou unicidade.
As contas existentes ficam com identificador vazio até que o dado seja informado.

Depois da migração, o teste de conexão exige a coluna gravável, com tipo
`text` ou `varchar` sem limite e que aceite `NULL`. Confira os privilégios
efetivos `SELECT`, `INSERT` e `UPDATE`. Se a conta já tem os três na tabela,
eles cobrem a coluna nova. Quando as concessões são por coluna, aplique a
concessão abaixo após a migração, ajustando o esquema e substituindo o papel
de exemplo pelo papel JDBC autorizado:

```sql
GRANT SELECT (identificador_profissional), INSERT (identificador_profissional),
      UPDATE (identificador_profissional)
ON TABLE public.equipetecnica TO papel_jdbc_da_aplicacao;
```

O exemplo complementa os privilégios já necessários aos outros campos e ao
bloqueio da tabela na administração de contas. Rode **Testar conexão** com a
conta da aplicação e resolva qualquer pendência apontada antes de continuar.

### Atualizar para permissões individuais

Aplique `sql/permissoes_individuais.sql` após o identificador profissional e
`sql/controle_versao_frequencia.sql` em seguida. Em bases já migradas à Etapa 2,
aplique a migração de versão da frequência. As contas existentes herdam as
permissões do próprio perfil até receberem uma personalização. Feche os
aplicativos antes da atualização e retire os executáveis anteriores de uso
em todas as estações que acessam a base. As versões antigas ignoram
permissões individuais e podem gravar sem verificar a versão do lançamento.
Confira os [privilégios JDBC e os procedimentos de validação](permissoes-individuais.md).

Para verificar a migração e o cadastro, crie uma base isolada e vazia
`casa_cadastro_profissional_teste` em loopback, configure as variáveis de conexão
para ela e execute `./scripts/verificar.ps1 -CadastroProfissional -Interface`.
Use uma conta administrativa do servidor descartável para preparar a base e
criar o papel JDBC fictício que exercita a falta de cada privilégio.

### Atualizar para a versão com retenção

- Em uma base já atualizada até `usuarios_seguranca.sql`, aplique
  `desligamento_institucional.sql` com o aplicativo fechado, em transação
  (`psql -X -v ON_ERROR_STOP=1 --single-transaction -f sql/desligamento_institucional.sql`,
  informando explicitamente host, porta, banco e usuário autorizados).
  Confira a tabela, a sequência de identidade e as restrições. A migração
  começa sem períodos e mantém os cadastros existentes. Publique a nova
  aplicação junto com a migração e retire de uso a versão anterior, que
  desconhece a proteção contra reativação de desligados.
  Para usar a versão com o novo cadastro profissional, aplique em seguida
  `sql/identificador_profissional.sql` e confira os privilégios JDBC.
- O Administrador é o único perfil com as cinco operações de retenção.
  A conta JDBC da aplicação precisa de leitura, inserção e atualização na
  nova tabela e de acesso à sequência de identidade conforme a instalação.
  As referências às contas estão de acordo com a desativação de usuários
  existente. Datas efetivas usam o fuso de Apucarana e cinco anos de
  calendário. Em 29 de fevereiro, o aniversário cai no último dia de
  fevereiro do ano de destino. Períodos são contados até o retorno, com
  transição no mesmo dia possível se a sequência estiver comprovada.
- O backup técnico de banco inteiro inclui a tabela. Caso a conta de
  backup seja de leitura, confira a leitura da tabela e de sua sequência.
  Restaure primeiro em uma base vazia, isolada e descartável e confira
  períodos, versões, sequência e restrições. Um backup anterior à migração
  precisa recebê-la antes de abrir a aplicação atualizada. A rotina de
  restauração de teste omite proprietários e privilégios, que devem ser
  revisados pelo técnico no destino apropriado. Para o backup manual
  cifrado integrado à base estável, siga o [manual de backup](backup-manual.md).
- Para ensaio dirigido, crie uma base nova e vazia `casa_retencao_teste` em
  PostgreSQL isolado, somente em loopback. Configure as variáveis de conexão
  para essa base e execute `./scripts/verificar.ps1 -Retencao -Interface`.
  O ensaio cria dados fictícios e deixa a base preenchida para verificar o
  backup técnico. Use a carga de demonstração protegida para um roteiro
  interativo e registre datas fictícias pela interface somente nessa base.

`ADMINISTRACAO.md` descreve a migração de senhas legadas e a criação do
primeiro Administrador em terminal interativo. Não inclua senha em argumentos.
Se já existirem contas sem Administrador ativo, a recuperação exige análise do
responsável pelo banco; não recrie uma conta por edição direta. O Administrador
gerencia contas no menu **Equipe Técnica** e cada pessoa troca sua própria
senha no menu lateral. Revogação e expiração de sessão protegem operações.

Os formulários de senha compartilham `CampoSenha`, `FormularioNovaSenha`
e a política de `Senhas`. Novas senhas exigem de 12 a 128 unidades UTF-16,
como na política já usada pelo Java. Um caractere suplementar, como certos
emojis, ocupa duas unidades. A interface e a validação final usam o mesmo
critério de comprimento e recusam controles ISO e separadores de linha e
parágrafo nas novas senhas. A validação rejeita entradas vazias ou que
`String.isBlank()` reconhece como compostas só por espaços. A aceitação de
senhas compostas apenas por certos espaços Unicode, como U+00A0, permanece
uma limitação conhecida da política atual. O componente permite colar e
bloqueia copiar, recortar e arrastar a seleção. A proteção se limita às ações
do aplicativo.
O limite de autenticação legada e o formato PBKDF2 permanecem preservados.

Relatórios vincula a edição pendente à sessão desde a primeira alteração.
Se a conexão falhar, o acesso fica bloqueado até a revalidação da mesma
sessão. Expiração, revogação, inativação ou mudança de perfil invalidam a
sessão e limpam o rascunho, com aviso no login. A proteção é em memória.
Cadastros, formulários do perfil, Agenda e registro de frequência podem
perder edições não salvas quando a sessão termina.

## Iniciar e diagnosticar

Configure `CASA_DB_URL`, `CASA_DB_USER` e `CASA_DB_PASSWORD` no ambiente local
seguro ou as propriedades JVM equivalentes, sem arquivos versionados com
segredos. Veja `docs/execucao-sem-ide.md` para criar e executar a distribuição
Windows. Para verificar o código, `scripts/verificar.ps1` compila com Java 21;
`-Interface` executa cenários JavaFX/JDBC e requer um PostgreSQL **isolado**.
Falha ao abrir: confira Java 21, JARs, FXML e CSS. Falha ao entrar: confira
servidor, banco, migração de segurança, conta ativa e configuração externa;
não tente senhas históricas em bancos reais. Falha de autorização: revise a
sessão e `CONTRATO_AUTORIZACAO.md`, sem ampliar a matriz por conveniência.

O `nbactions-release-profile.xml` contém caminho absoluto antigo do NetBeans;
use a distribuição independente da IDE. FXML, estilos e imagem estão no
classpath da distribuição. O banco e arquivos exportados pelo usuário ficam
fora dela; preserve esses itens conforme a política de informação da ONG.

## Backup, restauração e continuidade

`docs/backup-restauracao.md` traz os comandos, verificações e limites. O dump
customizado preserva dados e esquema, incluindo os hashes de senha das contas
da aplicação. Preserve à parte papéis globais e configuração do PostgreSQL,
configuração e credenciais JDBC, arquivos exportados e a versão da aplicação.
A restauração de teste também ignora proprietários e privilégios do dump.
Para outro computador: instale Java 21 e PostgreSQL compatível, prepare contas
e banco com um técnico, restaure primeiro **em base nova de teste**, compare
dados e só depois planeje a mudança operacional. Nunca restaure sobre a base
principal para testar. Proteja backups reais com controles de acesso e
criptografia mantida; o ensaio local usou apenas dados fictícios.

As opções institucionais continuam abertas:

| Alternativa | Trabalho ainda necessário |
| --- | --- |
| Backup manual em HD externo | Definir responsável, frequência, mídia, custódia, criptografia e ensaios de recuperação. |
| Backup automático local | Definir computador, conta de serviço, horários, retenção, monitoramento e recuperação. |
| Backup automático com nuvem | Além dos itens locais, decidir fornecedor, conta institucional, região, criptografia, custo e acesso. |

Os scripts técnicos servem como base para qualquer uma delas. Nenhuma opção
foi configurada aqui.

## Segurança e limites verificados

Na versão atual, `ConnectionFactory` lê configuração externa; a inspeção das
fontes atuais não encontrou senha JDBC literal. `.gitignore` ignora arquivos
comuns de credenciais e dumps novos; confira também os arquivos já versionados
antes de publicar. Uma credencial exposta em histórico antigo deve ser
invalidada **se ainda estiver ativa**, pelo responsável pelo ambiente. Não
teste essa credencial contra um banco real e não reescreva o histórico sem
um plano separado.

Separe uma conta administrativa de instalação/migração da conta cotidiana do
aplicativo; uma conta de backup precisa apenas de leitura suficiente para
`pg_dump`. O desenho de privilégios mínimos, o teste com usuário sem poder
administrativo e a custódia das contas reais dependem da instalação escolhida
e **não foram implementados ou validados** neste ensaio. A matriz de perfis da
aplicação está em `CONTRATO_AUTORIZACAO.md` e depende de confirmação da ONG.

## Evidência e pendências

Em 27/11/2026 a versão integrada passou nas suítes JavaFX/JDBC, nos cenários
dirigidos de Relatórios, na proteção SQL e no ciclo de backup e restauração.
Os resultados e as pendências de validação física estão no
[registro de validação](registro-validacao-entrega.md). A implantação, o
número de computadores, a política de backup,
as regras de encerramento PSC/LA e permissões definitivas seguem em aberto.
