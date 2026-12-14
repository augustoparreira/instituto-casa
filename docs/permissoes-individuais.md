# Permissões individuais e frequência

| Perfil | Padrões | Opcionais | Restrições |
| --- | --- | --- | --- |
| Administrador | Todas as 56 operações. | A política do perfil é fixa. | As ações sobre a própria conta e sobre o último Administrador ativo têm guardas específicas. |
| Equipe Técnica | As 46 operações anteriores, consulta operacional e vínculo de medida na frequência e cadastro de atividades. | Os 48 padrões podem ser revogados individualmente, exceto a troca da própria senha. | A administração de contas e de permissões, a retenção e o backup administrativo continuam exclusivos do Administrador. |
| Educador | Consulta, registro e correção de frequência, consulta de medidas elegíveis e vinculação, consulta e registro de horas PSC e troca da própria senha. | Exclusão de frequência, cadastro de atividades, consulta e alteração de justificativas existentes. | O prontuário completo, a gestão do catálogo existente, documentos, relatórios, Agenda, retenção, backup e funções administrativas ficam restritos. |

A aplicação verifica as dependências em `PoliticaPermissoes`. Por exemplo, a
alteração de justificativas depende da consulta das justificativas e da correção
de frequência. As operações dos relatórios completos dependem das leituras
necessárias ao conteúdo, incluindo as áreas protegidas. Quando uma dessas
leituras é revogada, a consulta, a edição e a saída de relatórios armazenados
também ficam indisponíveis. O relatório operacional de frequência continua
sujeito às suas permissões e omite as justificativas.

## Cadastro e administração

Em **Equipe Técnica**, abra o cadastro ou a edição de um profissional e escolha
o perfil. Use **Personalizar** para revisar as permissões por módulo. Use
**Restaurar padrões** para remover as exceções da conta. A confirmação do diálogo
prepara a seleção. **Salvar** grava o cadastro e a seleção na mesma transação. Ao
trocar o perfil, a interface pede confirmação e parte dos padrões do novo perfil.

Uma alteração grava o ator, a conta afetada, a operação, o horário e os estados
anterior e novo. O profissional afetado precisa entrar de novo mesmo em outro
computador. O registro exclui o conteúdo das justificativas e as credenciais.
Uma conta sem acesso operacional recebe uma tela para trocar a senha ou sair.

## Frequência

1. Abra **Frequência** e selecione o adolescente. Clique em **Registrar / corrigir**.
2. Escolha a data, a atividade e o tipo de frequência. Selecione uma medida
   vigente ou use **Sem vínculo**, quando aplicável. Para presença em PSC,
   preencha as horas. Para falta justificada, informe o motivo.
3. Para corrigir, selecione o registro na lista do dia. Altere **Data corrigida**
   ou a atividade conforme necessário e use **Salvar frequência**. A operação
   valida duplicidades, vigência e as horas dos dias envolvidos.
Se outra pessoa alterar ou excluir o lançamento depois de ele ser carregado,
a gravação é recusada. Recarregue o dia, confira os dados e refaça a edição.

A justificativa original permanece guardada quando o perfil pode corrigir a
frequência, mas carece da autorização de editar aquele texto. O histórico da
correção guarda autoria, data, atividade e campos alterados. O lançamento
continua independente de um compromisso na Agenda e a contagem da LA mantém a
regra anterior.

## PostgreSQL

Na ordem de atualização, aplique `sql/permissoes_individuais.sql` após
`sql/identificador_profissional.sql` e aplique `sql/controle_versao_frequencia.sql`
em seguida. O teste de conexão inclui as três novas
tabelas. A conta JDBC precisa de SELECT, INSERT e DELETE em
`PermissaoIndividual`, INSERT nas colunas gravadas de
`HistoricoPermissaoIndividual` e `HistoricoCorrecaoFrequencia` e UPDATE nas
colunas `frequencia.id_atividade` e `frequencia.data_presenca`. A versão do
lançamento é renovada no PostgreSQL a cada edição. A conta JDBC precisa de
SELECT em `frequencia.versao_edicao` e o teste de conexão confere a coluna e
o gatilho que a renova. As colunas de
identidade dos históricos devem estar presentes. A conta da aplicação usa os
privilégios de negócio documentados e pode ser separada da conta que aplica a
migração. As verificações usam o catálogo e os privilégios efetivos.

Se a conta de backup tiver concessões de leitura por tabela, inclua as três
novas tabelas nas concessões e confira a leitura durante um ensaio de backup
e restauração em ambiente isolado.

O aplicativo compartilha uma conta JDBC. Os perfis e as permissões individuais
são aplicados no Java. Uma pessoa que obtenha acesso direto com a credencial
JDBC poderá operar com os privilégios PostgreSQL daquela conta. Restrinja a
credencial e o acesso aos arquivos e às cópias do banco aos responsáveis técnicos.

Para validar com dados fictícios, siga a [preparação do banco de teste](manutencao-tecnica.md)
e execute `./scripts/verificar.ps1 -CadastroProfissional -Interface`.

Para o ensaio dirigido da Etapa 2.1, prepare uma origem descartável até
`sql/identificador_profissional.sql` e carregue `src/test/resources/etapa21-origem.sql`.
Faça backup e restaure em uma base vazia chamada `casa_etapa21_teste` em
um servidor de loopback. Aplique as duas migrações restantes, conceda os
privilégios da aplicação a uma conta JDBC sem administração do servidor
e execute `./scripts/verificar.ps1 -CorrecoesEtapa21` com essa conta.
