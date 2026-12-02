# Registro de validação da entrega

## Candidato de consolidação das permissões

`feature/consolidacao-permissoes` reúne a base estável `182e169` e a
conciliação de permissões `3b763f6`. A matriz mantém 53 operações para o
Administrador, 46 para a Equipe Técnica e 3 para o Educador. A ampliação
é decisão de projeto e aguarda confirmação formal da ONG.

O único conflito textual foi em `AdolescenteDAO`. A edição mantém
`READ COMMITTED`, a proteção de `Pessoa` vinculada a uma conta e a
verificação de desligamento vigente na mesma transação. O bloqueio
orienta os perfis sem acesso à retenção a consultar o Administrador
sem detalhar o motivo. A abertura assíncrona do perfil e os scripts
de backup manual foram preservados.

Em Java 21 e PostgreSQL 18.6 isolado, com dados fictícios, passaram 73
verificações de retenção, incluindo as tentativas de alteração de situação
pela Equipe Técnica, o rollback e a ausência de dados administrativos nas
telas desse perfil. As 53 operações foram recusadas sem sessão. As 308
verificações de regressão JavaFX/JDBC confirmaram a matriz por perfil, a
proteção de CPF, a atomicidade, os fluxos de frequência e medidas e o acesso
integral da Equipe Técnica aos
relatórios nos limites da matriz aprovada. O ensaio reutilizou as evidências
dos testes físicos anteriores de backup, distribuição e impressão.

## Integração local das permissões ampliadas em 01/12/2026

A branch local `feature/integracao-permissoes-equipe-tecnica` concilia
`917908861bc20610b225eca23186caab3fb86eb0` com
`ca2f858b749d518f48bef32811d996e11f4298af`. A matriz ampliada é decisão
de projeto e aguarda confirmação formal da ONG.

A edição pessoal de responsáveis compartilhados pela Equipe Técnica
exige CPF reutilizável no fluxo familiar. CPFs de contas ou adolescentes
continuam protegidos. `atualizarVinculo` mantém a operação restrita mesmo
se o compartilhamento mudar antes de salvar. A comparação dos dados
pessoais sob bloqueio ocorre antes de gravar parentesco ou contato
principal. O ensaio preservou as verificações de atomicidade,
concorrência e formulários com dados legados nulos ou vazios.

| Verificação executada na integração | Resultado |
| --- | --- |
| Suíte principal JavaFX/JDBC em PostgreSQL 18.6 isolado | 308 verificações aprovadas com dados fictícios. |
| Preparação e usabilidade | 78 verificações de preparação e 338 de usabilidade aprovadas. |
| Saída de Relatórios | 172 verificações aprovadas por perfil (Administrador e Equipe Técnica), com JavaFX e monitor reais e JDBC simulado. |
| Autorização sem sessão | As 48 operações protegidas e as chamadas dirigidas aos DAOs de responsáveis e relatórios foram negadas. |

A suíte principal conferiu a geração, o salvamento, a prévia e a
exportação do relatório completo para a Equipe Técnica, além da recusa
de impressão sem sessão. A impressão nativa, a distribuição e o backup
ficaram fora deste ensaio. Os resultados físicos anteriores permanecem
registrados abaixo.

## Integração local da usabilidade em 28/11/2026

A `feature/integracao-final` avançou por fast-forward de
`add761c92e5e39d4a7e6cefb3dad673cb561a311` para
`03197d99940750db9086495e63d380bea2c40c08`. A árvore
`d42e95d49009e73573d5e4089a6e02f120e10ca8` coincide com a revisão
independente. O painel passou a mostrar até cinco adolescentes, com ajuste ao
espaço e acesso à lista pelo botão **Ver todos**. Os formulários permitem
mostrar, ocultar e colar senhas e bloqueiam cópia e recorte. O PBKDF2 e a
compatibilidade com a autenticação legada foram preservados.

| Verificação executada após o fast-forward | Resultado |
| --- | --- |
| Compilação da aplicação e dos testes com Java 21 | Aprovada. |
| Suíte geral JavaFX/JDBC | 218 verificações aprovadas, incluindo os três perfis e o fluxo de Relatórios como Administrador. |
| Preparação e usabilidade | 78 verificações de preparação e 338 de usabilidade aprovadas. A preparação também cobriu a prévia de Relatórios como Administrador. |
| Saída de Relatórios | 172 verificações aprovadas com JavaFX e monitor reais e falhas JDBC simuladas. |
| Autorização sem sessão | As 48 operações protegidas foram negadas. |

As verificações com banco usaram PostgreSQL 18.6 isolado e dados fictícios.
Os ensaios físicos do Windows documentados anteriormente ficaram fora desta
rodada. A Equipe Técnica manteve o acesso operacional da matriz anterior,
incluindo o relatório operacional e as restrições a dados protegidos, PIA,
relatórios completos e gestão de contas. Naquela data, a proposta de ampliação
estava em `feature/correcoes-permissoes-equipe-tecnica`.

A revisão independente aprovou a usabilidade com uma ressalva não
bloqueadora. A política aceita algumas senhas formadas somente por espaços
Unicode. Nesta validação, a política aceitou uma entrada de 12 espaços
inseparáveis U+00A0. O caso fica registrado como pendência.

## Correção experimental de CPF compartilhado

A branch `feature/correcoes-permissoes-equipe-tecnica` parte de `feda43a` e
inclui a usabilidade corrigida por merge. Passaram 262 verificações gerais,
78 de preparação, 338 de usabilidade, 172 de Relatórios para cada um dos
perfis Administrador e Equipe Técnica e a negação das 48 operações sem sessão.
A matriz permaneceu com 48 operações para o Administrador, 46 para a Equipe
Técnica e 3 para o Educador.

O ensaio de CPF compartilhou uma `Pessoa` fictícia entre adolescente,
responsável e conta. Conferiu o salvamento pelo formulário com e-mail
nulo, atualizações apenas do adolescente, bloqueio de mudanças mistas,
permissão do Administrador, preservação do vínculo familiar e reversão após
falha intermediária. Uma segunda conexão verificou que a criação de conta
para o mesmo CPF precisa aguardar o bloqueio em `Pessoa`.
Na comparação com `feda43a`, a versão anterior recusou a edição exclusiva
da naturalidade e aceitava quebra de linha na validação final da senha. A
linha corrigida salvou a naturalidade sem atualizar `Pessoa` e recusou a
quebra de linha.

O teste nativo desta linha gerou um PDF A4 de uma página pelo Microsoft
Print to PDF com uma conta fictícia da Equipe Técnica. O texto e a numeração
foram conferidos. Os ensaios nativos de `feda43a` incluem o Administrador,
um PDF de uma página, outro de três páginas com os 105 itens e o bloqueio
após revogação durante impressão e exportação. Esses ensaios anteriores
foram preservados. Ainda não houve ensaio com impressão em papel.

## Correções de usabilidade

A linha `feature/correcoes-usabilidade` parte de `3278044` e pode ser revisada
separadamente da proposta de permissões. A revisão de `feda43a`, que inclui
aquela base, reproduziu a cópia da senha visível, a extrapolação horizontal
em 680 × 650 e a aceitação de quebra de linha pela validação final.

As 338 verificações dirigidas conferiram os dois eixos do painel, incluindo
680 × 650, 800 × 650, 1024 × 768, 1366 × 768 e 1920 × 1080, com nomes longos
e medidas LA, PSC e LA/PSC. Também conferiram edição, seleção, colagem por
teclado e menu, bloqueio de cópia e recorte e recusa de controles nas
validações da interface e do DAO. Usaram Java 21, JavaFX e dados fictícios
em PostgreSQL isolado. Na mesma linha, passaram 218 verificações gerais,
78 de preparação e a recusa das operações protegidas sem sessão.

Com teclas nativas do Windows e texto fictício, Ctrl+C e Ctrl+X transferiam
o conteúdo do campo visível em `3278044`. Na versão corrigida, as duas ações
preservaram a seleção e a área de transferência usada no ensaio. Ctrl+V
funcionou nas duas versões. As evidências de impressão da revisão anterior
pertencem a `feda43a`.

## Ajustes finais de usabilidade (28/11/2026)

Branch local `feature/ajustes-finais-usabilidade`, a partir de
`add761c92e5e39d4a7e6cefb3dad673cb561a311`. Compilação com Java 21 e
ensaios com PostgreSQL isolado e dados fictícios.

| Ensaio | Resultado |
| --- | --- |
| Painel e formulários de senha | 141 verificações passaram. O painel foi exercitado com 0, 1, 3, 5, 6 e 12 registros, em dimensões diferentes e com maximização. Os diálogos reais de criação, redefinição e alteração da senha foram abertos e cancelados. Os testes verificaram limites, espaços, Unicode, seleção, alternância, limpeza e recusa direta no DAO. |
| Regressão | Passaram 218 verificações gerais, 78 de preparação e 172 de Relatórios. O teste de autorização confirmou que as operações protegidas ficam negadas sem sessão. |

A colagem foi exercitada por substituição de texto selecionado na interface
JavaFX. A comprovação física de Ctrl+V, da sequência de foco com Tab e do uso
com gerenciadores de senhas permanece pendente. As capturas foram produzidas
com dados fictícios e senhas ocultas.

## Integração local (27/11/2026)

- Código integrado validado antes do commit de documentação
  `8fea8872654a41b4f4a657e0a4403c90f990e651`.
- Base `1fb176bb38bb55b6a7cddcf1c91feb6c7c602a3f`. Fast-forward de
  Relatórios até `4c0fbbf` e merge de `1986a0c` sem conflitos.
- Árvore do código validado `d2ef242c6cae9165e6c0d1f84921d6a1ed753f49`,
  idêntica à aprovada na revisão independente.

| Ensaio | Resultado local |
| --- | --- |
| Aplicação após fast-forward e novamente após o merge | Em cada etapa, 218 verificações gerais e 78 dirigidas passaram no Java 21 com PostgreSQL 18.6 isolado. Incluem login, logout e permissões dos três perfis, cadastro, PSC e LA, frequência, Agenda, PIA e usuários. |
| Relatórios e autorização após cada etapa | 172 verificações com JavaFX e monitor reais e JDBC simulado passaram em cada etapa. A verificação de autorização sem sessão confirmou a negação de todas as operações protegidas. |
| Carga fictícia | 10 adolescentes, 10 responsáveis, 5 frequências e 147 restrições. Nos destinos recusados e na falha provocada no meio da carga, dados e esquema permaneceram iguais com `ON_ERROR_STOP=0` e `ON_ERROR_ROLLBACK` desligado e ligado. |
| Backup e restauração | URI e string de conexão recusadas. Catálogo e SHA-256 conferidos. A base com função preexistente foi preservada. Restauração na base nova com 20 tabelas, duas sequências, 147 restrições e dados iguais. |
| Distribuição sem IDE | Pacote reconstruído com Java 21, iniciado em novo caminho com espaços e com JDBC configurado externamente. Login, Painel, Agenda, Relatórios e logout exercitados por automação JavaFX usando os artefatos distribuídos e o banco restaurado. |

As suítes automatizadas conferiram a prévia A4 curta e longa com margens e
paginação. A revisão independente informou teste físico do X, Alt+F4,
cancelamento do descarte e abertura e cancelamento do seletor de exportação.
O Microsoft Print to PDF chegou ao seletor de saída naquele ensaio, sem
arquivo gerado. Permanecem pendentes a verificação física do PDF gravado,
a revogação ou queda JDBC com diálogo nativo aberto e a execução em
outro Windows. Todos os ensaios locais de banco usaram dados fictícios.

## Histórico da branch independente (25/11/2026)

Base: `feature/integracao-final` em `1fb176b`. Trabalho local:
`codex/estabilizacao-entrega`. Data: 25/11/2026. Todo PostgreSQL usado nos
ensaios foi um cluster local temporário na porta 55493, com bases novas e
dados fictícios. Nenhum banco principal ou dado real foi utilizado.

| Verificação executada | Resultado |
| --- | --- |
| `scripts/verificar.ps1 -Interface` com Java 21 e PostgreSQL isolado | 211 verificações concluídas; saída 0. Inclui JavaFX, JDBC, autorização por perfis, cadastro, frequência, PSC, Agenda, PIA e Relatórios da base `1fb176b`. |
| Script de carga em `casa_proibida_teste` com `psql -v ON_ERROR_STOP=0` | Recusado; cliente continuou até `ROLLBACK`; esquema e dados iguais antes/depois, sentinela fictícia preservada. |
| Carga em `casa_apresentacao` marcada | `COMMIT`; 10 adolescentes, 10 responsáveis, 5 frequências e 147 restrições. |
| Falha forçada na inserção intermediária | `ROLLBACK`; esquema e dados iguais antes/depois. |
| Compilação e distribuição sem IDE | Java 21 compilou; FXML, CSS, imagem, JavaFX e JDBC empacotados em pasta com espaços; configuração ausente recusada; a cópia em outro caminho deste PC iniciou sem erro imediato. |
| Backup customizado PostgreSQL 18.6 | `pg_dump` saída 0, arquivo não vazio, catálogo legível e SHA-256 registrado. |
| Restauração em base nova | `pg_restore --single-transaction` saída 0; dados idênticos em dump de 311 linhas normalizadas; 20 tabelas, 2 sequências, 147 restrições em ambas. |
| Falhas de backup/restauração | Recusados diretório inexistente, origem inexistente, destino não vazio ou fora do padrão, ausência de confirmação e arquivo inválido. |

Os dumps completos de origem e destino da restauração apresentaram diferenças
somente na normalização textual de três expressões `CHECK` pelo PostgreSQL;
as restrições e os dados foram preservados. O teste de igualdade dos dados
removeu apenas o token aleatório `\\restrict`/`\\unrestrict` do pg_dump 18.

### Pendências no ensaio de 25/11/2026

- Uso físico do X/Alt+F4 e impressão via Microsoft Print to PDF; os testes
  JavaFX programáticos da revisão de Relatórios são registrados à parte.
- Login e navegação visual na distribuição portátil, instalação em outro
  Windows e conta Windows sem privilégios de
  administrador.
- Falha real no meio do `pg_restore`, servidor indisponível, diretório sem
  permissão, teste da rotina no pgAdmin e criptografia de backup.
- Operação completa da aplicação com conta PostgreSQL de privilégios mínimos,
  restauração em outra máquina e recuperação de acesso na instalação real.

As decisões de implantação e backup pertencem à ONG.

## Revalidação das guardas (26/11/2026)

Branch `codex/estabilizacao-guardas`, a partir de `fe48ab5`. Ensaios no
Windows com Java 21 e clusters PostgreSQL 18.6 descartáveis em loopback
(portas 15442 e 15439), com dados fictícios.

| Verificação | Resultado |
| --- | --- |
| Carga fictícia em destino autorizado e marcado, no psql padrão | 10 adolescentes, 10 responsáveis, 5 frequências e 147 restrições. |
| Recusa por nome de banco ou ausência de marcador | Com `ON_ERROR_STOP=0` e `ON_ERROR_ROLLBACK` ligado e desligado, o cliente executou outra consulta após tentar confirmar a transação. Os dumps de dados e esquema ficaram iguais antes e depois. |
| Falha forçada por trigger na inserção de saúde após a limpeza | Com ambas as configurações de rollback do cliente, a transação não confirmou carga parcial. Os dumps de dados e esquema ficaram iguais. |
| Query Tool do pgAdmin instalado, via backend e perfil temporário | O arquivo inteiro foi aceito na base marcada, com 10 adolescentes, e recusado na base proibida, com dados e esquema preservados. A operação pela interface gráfica não foi ensaiada. |
| Origem do backup | Nome literal aceito. URI, string de conexão, parâmetros embutidos e nomes acima do limite recusados sem ecoar os valores ou criar arquivos. `PGHOSTADDR` e `PGSERVICE` não redirecionaram a conexão. |
| Proteção da restauração | Tabela, visão, sequência, esquema, função, procedimento, tipo, extensão, objeto grande e configuração específica da base foram recusados. Os destinos foram preservados. Destino inexistente, nome proibido e arquivo inválido também foram recusados. |
| Ciclo de backup e restauração | Catálogo reconhecido e SHA-256 conferido. Restauração em base nova preservou os dados e valores de sequências. As contagens de tabelas, sequências e restrições coincidiram. |
| Suíte JavaFX/JDBC com `scripts/verificar.ps1 -Interface` | 211 verificações passaram, incluindo autenticação e acesso dos três perfis. |
| Distribuição Windows fora da IDE | O pacote foi compilado, movido para outra pasta com espaços e iniciado de lá via PowerShell. O processo permaneceu aberto por sete segundos. Login manual e uso em outro Windows não foram testados. |

Nos ensaios de igualdade, o único filtro dos dumps foi a remoção dos tokens
aleatórios `\restrict` e `\unrestrict` do PostgreSQL 18.
