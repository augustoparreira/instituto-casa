# Manual rápido para a equipe do Instituto C.A.S.A.

Este manual descreve a matriz ampliada da Equipe Técnica, aprovada como
decisão de projeto em `feature/consolidacao-permissoes`.
A confirmação formal da ONG continua pendente. Use contas e dados fictícios
na demonstração. O técnico responsável entrega o atalho ou a pasta de
execução e o login individual.

## Abrir, entrar e sair

1. Abra o aplicativo pelo atalho preparado pelo técnico ou execute
   `iniciar-casa.ps1` na pasta distribuída. Digite seu **login pessoal** e sua
   senha na tela inicial. Não compartilhe a senha.
2. Para mudar sua senha, use **Alterar minha senha** no menu lateral. Informe a
   senha atual e a nova senha quando solicitado. Entre novamente se a sessão
   for encerrada após a troca.
3. Salve o trabalho antes de escolher **Sair do sistema**. Em Relatórios, se
   houver alterações pendentes, confirme o descarte ou cancele a saída para
   voltar ao rascunho. Uma sessão encerrada exige novo login.

Use **Mostrar** para conferir a senha digitada e **Ocultar** para voltar à
exibição protegida. Cada formulário abre com a senha oculta. É possível colar
pelos atalhos ou pelo menu do campo. Copiar e recortar ficam bloqueados nos
dois modos. Ao criar, redefinir ou alterar uma senha, use de 12 a 128 unidades
UTF-16 e repita o valor. Alguns emojis ocupam duas unidades. Frases-senha
podem conter espaços. Inclua conteúdo além de espaços e mantenha a senha em
uma única linha. Maiúsculas, números e símbolos são opcionais.

## Painel de controle

O cartão **Adolescentes em acompanhamento** mostra até cinco adolescentes na
ordem da lista. Em uma janela mais baixa, são exibidas somente as linhas que
couberem inteiras. Em uma janela estreita, nome, medida e progresso se ajustam
à largura da linha. Clique em uma linha para abrir o perfil ou em **Ver todos**
para consultar a lista completa. Os indicadores numéricos consideram o
conjunto completo de registros.

## O que cada perfil pode fazer

| Perfil | Uso principal nesta versão |
| --- | --- |
| Administrador | Gerencia contas e cadastro completo. Pode consultar e editar dados protegidos, medidas, frequência, Agenda, PIA e Relatórios. |
| Equipe Técnica | Usa cadastro completo, família, dados sociais e de saúde, medidas, frequência, Agenda, confirmação do PIA e Relatórios. Pode trocar a própria senha. A administração de contas é exclusiva do Administrador. |
| Educador | Consulta e registra frequência. Não corrige nem exclui lançamentos existentes e não registra horas de PSC. |

Se um botão não aparece ou a operação é recusada, peça apoio ao Administrador.
Não use a conta de outra pessoa. A política ainda precisa de confirmação da ONG.

## Adolescentes e medidas

No menu **Adolescentes**, procure a pessoa pelo nome ou filtros da tela e abra
seu perfil. Administrador e Equipe Técnica podem criar e editar o cadastro
completo e alterar a situação na edição. Em um cadastro legado de
adolescente ligado a uma conta, a Equipe Técnica pode editar as informações
próprias do adolescente. A edição dos dados pessoais da conta exige o
Administrador. O Educador não faz cadastro.

A Equipe Técnica pode editar os dados pessoais de responsáveis exclusivos ou
compartilhados entre adolescentes. Se o CPF do responsável também pertence
a uma conta ou a um cadastro de adolescente, o formulário familiar permite
alterar somente parentesco e contato principal. Se os dados pessoais tiverem
mudado desde a abertura do formulário, recarregue o perfil antes de salvar.

No perfil, consulte as medidas PSC e LA conforme o acesso exibido. A Equipe
Técnica pode cadastrar, editar, encerrar e reabrir medidas pelas regras
existentes. A previsão de prazo é apenas informativa. Os critérios de
encerramento ainda dependem de decisão institucional.

### Desligamento institucional e revisão de retenção

No perfil do adolescente, em **Dados Pessoais**, o Administrador pode:

1. Selecionar **Registrar desligamento** e informar a data comprovada.
   Nesta versão, o cadastro passa para Inativo. Uma medida vigente continua
   registrada e deve ser conferida com a equipe responsável.
2. Usar **Corrigir data** para ajustar a data de início do período vigente.
   Para corrigir um período anterior, abra **Ver histórico**, selecione a
   linha e clique em **Corrigir data**. Confira a nova data antes de salvar.
3. Ao confirmar o reingresso, usar **Registrar retorno** e informar a data
   efetiva. O período fica no histórico e o cadastro volta a Ativo.

Em **Adolescentes**, selecione **Desligados há cinco anos ou mais**.
O filtro combina com busca e tipo de medida. Enquanto estiver ligado, as
situações incompatíveis ficam desabilitadas. A lista mostra somente
desligamentos vigentes com data comprovada e prazo completo. Ao desligar
o filtro, os controles de situação voltam a ficar disponíveis.

**Revisão de retenção** indica que o caso requer análise. Os dados ficam
preservados. Cadastros antigos inativos, sem data documentada, ficam fora
do filtro. Um novo desligamento após retorno inicia uma nova contagem.

Antes de usar dados reais, a ONG deve confirmar as evidências aceitas,
a inativação no desligamento, a situação no retorno, a regra de contagem
após reingresso e a conservação do histórico. Registre datas somente com
evidência verificável e mantenha os documentos nos canais institucionais.

## Frequência e Agenda

Abra a frequência pelo adolescente. Confira atividade, data e status antes de
**Salvar frequência**. O Educador registra presença ou falta, com justificativa
quando solicitada, mas não corrige nem exclui o lançamento depois. A Equipe
Técnica e o Administrador podem corrigir e excluir lançamentos, revisar
justificativas e registrar horas de PSC dentro dos limites do sistema.

Em **Agenda**, Administrador e Equipe Técnica podem consultar, criar, editar,
concluir, cancelar e excluir compromissos. Confira data e horário antes de
salvar. O Educador não usa esse módulo nesta matriz.

## Relatórios e documentos

Administrador e Equipe Técnica acessam **Relatórios** para revisar a
competência, salvar o rascunho, exportar em TXT e usar **Imprimir / salvar PDF**.
A Equipe Técnica também pode usar o relatório operacional da planilha. O
Educador não gera relatórios nesta versão. Na aba **PIA**, Administrador e
Equipe Técnica registram a confirmação de envio.

Ao tentar sair de Relatórios, trocar de tela ou fechar a janela com X ou
Alt+F4, o aplicativo pede confirmação se houver alterações não salvas.
Se a conexão falhar durante a edição, o formulário fica oculto e as ações
protegidas ficam bloqueadas. O texto permanece em memória e volta à tela
quando a conexão retorna e a mesma sessão é validada. Se a sessão terminar,
o login avisa sobre as alterações perdidas. O texto também é perdido se o
aplicativo for encerrado à força. Use **Salvar rascunho** para persistir o
trabalho. Em outros formulários, salve antes de sair ou trocar de tela.

Na janela de impressão do Windows, escolha a impressora ou **Microsoft Print
to PDF** e confirme o destino. Os ensaios nativos disponíveis estão registrados
com a versão e o perfil usados no [registro de validação](registro-validacao-entrega.md).

## Mensagens e ajuda

- **Acesso negado**: sua conta não tem permissão ou a sessão precisa ser
  renovada. Entre novamente; se persistir, procure o Administrador.
- **Falha de conexão**: avise o técnico. Não repita um salvamento sem conferir
  se o registro foi gravado.
- **Dados inválidos ou obrigatórios**: revise os campos indicados e tente
  novamente.

Procure suporte técnico quando o aplicativo não abrir, o banco ficar
indisponível, a senha não funcionar após conferência do login, ou um registro
aparecer diferente do esperado. Não envie dados sigilosos por mensagens
informais. A rotina de backup das funcionárias ainda não foi definida.
