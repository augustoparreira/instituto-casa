# Levantamento técnico da importação de planilhas

## Dados que podem ser importados

Os nomes abaixo correspondem ao banco. O mapeamento das planilhas será feito
depois que a ONG fornecer modelos fictícios com a mesma estrutura dos arquivos
de trabalho.

| Dados | Entidades | Condições para importar |
| --- | --- | --- |
| Identificação do adolescente | `Pessoa`, `Adolescente` | CPF válido, nome, nascimento e telefone com DDD para uma inclusão pelo fluxo atual. Mapear naturalidade, raça/cor, gênero e situação conforme as regras do cadastro. Novos cadastros começam ativos pelo fluxo normal. Situações históricas exigem decisão explícita. |
| Responsáveis e seus vínculos | `Pessoa`, `Responsavel`, `Responsabiliza` | Identificar o responsável por CPF e obter nome e nascimento para nova pessoa. Vincular pelos CPFs do adolescente e do responsável. Parentesco e indicação de contato principal pertencem ao vínculo, que é único por par de CPFs. A mesma pessoa pode ser responsável por vários adolescentes. |
| Dados complementares | `SituacaoSocial`, `Saude`, `EducacaoTrabalho`, `ComposicaoFamiliar` | Importar somente os grupos aprovados e aplicar as regras do grupo. No cadastro social, endereço e bairro são obrigatórios e renda precisa ser não negativa. Campos de escola e trabalho dependem dos indicadores correspondentes. Tratar saúde e outros dados sigilosos com o acesso já exigido pela aplicação. |
| Medidas socioeducativas | `MedidaSocioeducativa` | Vincular a adolescente existente ou incluído no lote. Validar tipo e início, duração positiva em meses para LA e em horas para PSC. Recusar vigências sobrepostas do mesmo tipo para o mesmo adolescente e encerramento anterior ao início ou no futuro. Preservar as permissões de encerramento e sigilo. |
| Outros registros | `Acompanhamento`, `PIA`, `Frequencia`, `DesligamentoInstitucional` e outros | Avaliar depois dos cadastros básicos. Dependem, conforme a entidade, de referências profissionais, atividades, medidas ou regras específicas de histórico e desligamento. Criação de contas e credenciais fica fora do primeiro lote. |

## Validação e execução propostas

1. **Leitura e mapeamento.** Identificar formato, aba, linha de cabeçalho e
   origem de cada campo antes de processar. Manter CPF como texto na leitura,
   normalizar pontuação e validar 11 dígitos e verificadores antes de converter
   para a chave `BIGINT`. Só recuperar zeros à esquerda se o formato definir
   isso sem ambiguidade. Sinalizar células truncadas, arredondadas ou em
   notação científica quando o CPF exato não puder ser recuperado. Ler datas
   tipadas com o calendário da planilha e converter para `LocalDate`. Para
   datas em texto, aceitar formatos explicitamente acordados e rejeitar
   datas ambíguas ou inválidas. Definir com a ONG quais campos aceitam
   resultados de fórmulas.
2. **Duplicidades.** Comparar CPF normalizado no arquivo inteiro e em
   `Pessoa`, inclusive quando uma pessoa aparece em papéis diferentes.
   Distinguir linhas idênticas, vínculos novos e divergências de dados.
   Sinalizar conflitos para revisão. Nome e nascimento podem ajudar a localizar
   candidatos, mas são insuficientes para decidir uma fusão. Para medidas,
   considerar adolescente, tipo e vigência. Usar eventual identificador
   externo de origem somente depois de confirmar sua estabilidade.
3. **Pré-visualização sem gravação.** Apresentar totais de inclusões,
   vínculos, registros já existentes e erros. No relatório de inconsistências,
   identificar arquivo, aba, linha, campo e motivo, evitando CPFs completos e
   dados sigilosos sempre que a referência à linha for suficiente. Exigir
   revisão dos conflitos antes de confirmar.
4. **Confirmação transacional.** Revalidar conflitos contra o estado atual do
   banco na confirmação. Em uma única transação JDBC gravar pessoas antes de
   adolescentes e responsáveis, depois vínculos e medidas. Reutilizar regras
   de domínio, autorização e validação dos DAOs. Como os fluxos atuais abrem
   transações próprias, a futura implementação precisará coordenar a mesma
   conexão para o lote, com rollback integral em qualquer falha. Testar
   reimportação e concorrência para impedir duplicação ou sobrescrita
   silenciosa de dados.

## Biblioteca

Apache POI é a opção inicial para Java. Usar `poi-ooxml` com XSSF para
`.xlsx` e HSSF para `.xls` se o formato legado for confirmado. A API
`WorkbookFactory` permite lidar com ambos. `DataFormatter` ajuda na
pré-visualização, mas a validação de CPF e datas precisa considerar o valor,
o tipo e o formato da célula. Para arquivos grandes, avaliar a API de eventos
de leitura XSSF/SAX depois de medir o volume real. Se houver apenas CSV,
avaliar Apache Commons CSV e confirmar delimitador, aspas, codificação e
preservação de zeros. Nesta etapa nenhuma dependência foi adicionada.
[Guia do Apache POI](https://poi.apache.org/components/spreadsheet/quick-guide.html) ·
[Apache Commons CSV](https://commons.apache.org/proper/commons-csv/)

## O que pedir à ONG

- Um arquivo fictício por modelo utilizado, preservando extensão, ordem e
  estrutura das abas, cabeçalhos, tipos de célula, fórmulas e validações.
  Usar nomes, CPFs, datas e demais valores inventados, inclusive em abas
  ocultas, comentários e metadados.
- Onde começam os cabeçalhos e dados, significado das colunas e valores
  válidos, campos obrigatórios na origem e significado de vazios e códigos.
- Como as planilhas identificam adolescentes, responsáveis e vínculos.
  Incluir exemplos fictícios com mais de um responsável, responsável
  compartilhado, ausência de CPF e duplicidade.
- Como registram LA, PSC, duração, vigência, encerramento, medidas
  simultâneas e histórico. Confirmar quais informações desses grupos são
  necessárias na primeira importação.
- Volume de linhas, frequência de atualização, versões dos modelos,
  histórico a importar, quem deve revisar inconsistências e como tratar
  divergências entre fonte e cadastro já existente.
