# Backup manual do Instituto C.A.S.A.

## Configuração inicial pelo responsável técnico

1. Disponibilize o projeto e o inicializador em um diretório local somente
   para leitura pelo operador. Instale PowerShell 7.4 ou superior,
   ferramentas de linha de comando PostgreSQL compatíveis com o servidor
   e o [age oficial](https://github.com/FiloSottile/age/releases). Confira
   a origem e a integridade dos binários. Deixe `pwsh.exe` e os utilitários
   PostgreSQL no `PATH`. O `age.exe` pode usar caminho absoluto no JSON.
2. Separe uma conta PostgreSQL com as permissões de leitura necessárias
   ao dump. Configure um [arquivo pgpass](https://www.postgresql.org/docs/18/libpq-pgpass.html)
   fora do Git, com ACL restrita à conta autorizada. Use a opção
   `ArquivoPgpass` ou o arquivo padrão do libpq para a conta Windows do
   operador. O atalho e o JSON não recebem a senha. O backup roda sem
   prompt de autenticação.
3. Escolha um cofre local e, se houver cópia externa, uma pasta dedicada em
   uma mídia aprovada. Crie essas pastas antes do uso. Reserve uma subpasta
   NTFS ainda inexistente para `AreaPrivada`, com diretório pai confiável.
   O script cria a área com ACL exclusiva da conta Windows que o executa.
   A área, o cofre local e o destino externo devem ser separados. Evite
   pastas sincronizadas, caminhos de rede, links e junções.
4. Gere a identidade com `age-keygen -o arquivo.agekey` sob custódia
   técnica e fora da máquina de backup. Obtenha a chave pública com
   `age-keygen -y arquivo.agekey`. Somente essa chave pública entra na
   configuração de geração. Mantenha uma cópia protegida da identidade
   privada em local separado do computador e das mídias de backup. Preserve
   as identidades antigas enquanto houver cópias que dependam delas.
5. Salve um JSON em `%LOCALAPPDATA%\InstitutoCASA\backup-manual.json` na
   conta Windows operadora. Use os campos abaixo e substitua os valores
   ilustrativos pelos do ensaio isolado. Proteja a configuração contra
   alterações indevidas. Para mídia externa, gere um identificador com
   `[Guid]::NewGuid().ToString('N')` e grave exatamente esse valor em
   `.casa-backup-destino` dentro da pasta externa. A marca evita a seleção
   acidental de outra mídia quando uma letra é reutilizada. Se a letra
   mudar, o técnico deve conferir a mídia e atualizar o caminho.

```json
{
  "HostBanco": "127.0.0.1",
  "Porta": 55535,
  "Banco": "casa_origem_manual",
  "Usuario": "casa_backup_leitura",
  "ArquivoPgpass": "C:/CasaEnsaio/credenciais/leitura.pgpass",
  "AreaPrivada": "C:/CasaEnsaio/privado",
  "DestinoLocal": "C:/CasaEnsaio/cofre",
  "DestinoExterno": "E:/CofreCASA",
  "IdentificadorExterno": "substituir-pelo-identificador-da-midia",
  "Destinatario": "substituir-pela-chave-publica-age",
  "Age": "C:/Ferramentas/age/age.exe"
}
```

`Age` é opcional quando `age.exe` está no `PATH`. Omita
`DestinoExterno` e `IdentificadorExterno` quando a instalação usar somente
o cofre local. Crie um atalho do Windows para
`scripts\Iniciar Backup CASA.cmd` e chame-o **Fazer backup do Instituto
C.A.S.A.** O atalho pode ficar na área de trabalho da conta operadora.

## Guia do operador

1. Abra **Fazer backup do Instituto C.A.S.A.**. Escolha **1** para gravar só
   no cofre local ou **2** para gravar no cofre e na mídia externa aprovada.
2. Aguarde o resultado e confira os destinos na tela. Em **SUCESSO
   PARCIAL**, os arquivos listados como verificados estão disponíveis.
   Leia o aviso para saber se ficou pendente a transferência, o recibo,
   o log ou a limpeza. **FALHA** indica que esta execução não confirmou
   uma cópia. As cópias anteriores são preservadas.
3. Se a externa ficar pendente, confira a mídia e escolha **3** para
   transferir a última cópia local registrada e verificada. Confira na
   tela o nome da cópia. Esse passo não gera novo dump. Se o novo recibo
   falhou, a opção 3 pode selecionar uma cópia anterior. Procure o técnico
   antes de transferir a cópia sem recibo. Uma falha apenas no log final
   mantém utilizável o recibo que já foi salvo. Se a cópia externa já
   estiver verificada, a falha no log não exige repetir a transferência.
4. Após a confirmação externa, use a ejeção segura do Windows. Guarde
   a mídia desconectada em local aprovado. Uma cópia no mesmo computador
   pode se perder junto com o equipamento.

Para suporte técnico, o inicializador aceita `-Configuracao` para um JSON
de ensaio e `-Acao Local|LocalExterno|RepetirExterno` para selecionar o modo.
`-Copia` recebe o nome exato do arquivo cifrado quando a transferência
deve usar outra cópia com recibo válido. Os códigos de saída são **0**
para sucesso, **2** para sucesso parcial e **1** para falha.

## Recuperação técnica em outro computador

1. Separe uma cópia cifrada de procedência conhecida e a identidade
   privada correta. Se disponível por fonte confiável, compare o SHA-256
   do arquivo com o recibo da cópia. Receber o arquivo cifrado não
   comprova que ele veio da instalação esperada.
2. No outro Windows, instale PowerShell, `age` e os clientes PostgreSQL
   compatíveis. Confirme que o host e a porta apontam para um endpoint
   PostgreSQL isolado e dedicado à recuperação. Use credenciais exclusivas
   desse ambiente e sem acesso à produção, com pgpass protegido. Preserve a
   chave privada sob custódia técnica e restrinja seu uso ao ensaio de
   recuperação e às recuperações autorizadas.
3. Crie nesse endpoint uma base nova e vazia com nome `casa_restore_*`,
   sem outros clientes escrevendo nela. Use uma área privada NTFS em volume
   criptografado quando a cópia contiver dados reais. O nome da base, o
   inventário e `ConfirmarBancoDescartavel` verificam condições locais da
   restauração. Cabe ao técnico confirmar o isolamento do servidor e das
   credenciais antes de executar. O script descriptografa na área privada,
   verifica o catálogo e restaura em uma única transação.

```powershell
$restauro = @{
    HostBanco = '127.0.0.1'
    Porta = 55535
    Banco = 'casa_restore_ensaio'
    Usuario = 'operador_de_teste'
    AreaPrivada = 'C:/CasaEnsaio/restauro-privado'
    ArquivoCifrado = 'E:/CofreCASA/copia-selecionada.backup.age'
    Identidade = 'D:/Custodia/recuperacao.agekey'
    ConfirmarBancoDescartavel = $true
}
./scripts/restaurar-backup-manual.ps1 @restauro
```

Os códigos de saída da recuperação são **0** para sucesso completo,
**2** para restauração confirmada com pendência de log ou limpeza,
**1** para falha antes de enviar a restauração ao PostgreSQL e **3** para
**RESULTADO NÃO CONFIRMADO**. O código 3 cobre a ausência de confirmação
do `pg_restore`, inclusive se a conexão cair após o `COMMIT`. Com código 2
ou 3, preserve o destino e confira o banco. Com 2, trate apenas a pendência
informada. Com 3, determine o estado dos dados antes de decidir se é
necessário restaurar em outra base nova. Em ambos os casos, evite repetir
a restauração no mesmo destino.

Confira registros, vínculos, sequência, restrições e a leitura pelo
aplicativo antes de propor qualquer troca da base usada na instituição.
Banco restaurado e origem devem permanecer separados durante a verificação.
Papéis globais, configuração do servidor e arquivos externos exigem
inventário próprio. Consulte [backup e restauração](backup-restauracao.md).

## Segurança e limitações

- Cada execução gera um dump e cifra uma vez. O cofre local e a mídia só
  recebem a cifra. Cada publicação usa um arquivo parcial próprio, confere
  SHA-256 e renomeia no destino sem sobrescrever. Uma cópia externa já
  existente só é aceita na repetição se o hash coincidir.
- A repetição compara o arquivo local com um recibo SHA-256 gravado na área
  privada. Preserve também recibos relevantes em local confiável se forem
  necessários na recuperação futura. Logs registram somente UTC, ID,
  operação, etapa e estado. A trava vale para processos que usem a mesma
  área privada ou pasta de destino.
- Para usar dados reais, **o responsável técnico deve validar a
  criptografia do volume que contém a área privada de backup e da área
  privada de recuperação antes da primeira operação**. Localize o volume
  efetivo de cada `AreaPrivada` e confirme que a criptografia cobre o volume
  inteiro, que a conversão foi concluída e que a proteção está ativa. Se
  houver BitLocker, o técnico pode verificar com `manage-bde -status X:`
  para a letra correta. Para outra solução, use sua ferramenta de gestão.
  Registre a máquina, o volume, o estado da proteção e a data da
  verificação sem registrar chaves. Repita a verificação se o caminho,
  volume, computador ou estado da proteção mudar. Sem comprovação, use
  apenas dados fictícios. Os scripts verificam NTFS e ACL. A verificação
  de criptografia depende da ferramenta adotada e pode exigir acesso
  administrativo do técnico. O operador executa a rotina sem elevação.
- Após interrupção ou aviso de limpeza, confirme que os processos da
  operação terminaram e mantenha a área privada e sua ACL protegidas.
  Uma pasta `exec-*` pode conter dumps em claro. Não copie esse conteúdo.
  O técnico deve conferir o resultado no cofre ou na base de destino
  antes de autorizar outra operação. Ao obter a trava, a próxima execução
  remove apenas resíduos conhecidos. Se sobrarem resíduos ou houver
  arquivo inesperado, o técnico deve conferir o conteúdo e liberar as
  travas dentro da área privada antes de retomar. A limpeza remove os
  arquivos pelo sistema de arquivos e não realiza apagamento seguro.
- A instituição ainda precisa decidir a máquina e a conta de execução,
  a rotina manual, o prazo de conservação, a guarda das mídias e chaves e
  as pessoas responsáveis pelo backup e pela recuperação. O procedimento
  de troca da base operacional depende dessas decisões.

## Demonstração acadêmica com dados fictícios

Em um Windows com as ferramentas disponíveis, escolha uma pasta nova
fora do Git e uma porta livre. O ensaio abre um cluster próprio apenas
em loopback, passa pelo inicializador, copia para uma pasta que simula a
mídia, restaura em outra base e encerra o cluster. Ao terminar, remove os
arquivos da identidade privada e da autenticação fictícia. A pasta do
ensaio permanece com o cluster desligado, as cópias cifradas, os recibos,
as configurações, as cópias de scripts usadas para simular falhas e os
logs de teste.

```powershell
./scripts/testar-backup-manual.ps1 -PastaTeste C:/CasaEnsaio/ensaio-novo -Porta 55535
```

Se os executáveis não estiverem no `PATH`, indique os caminhos
`-Age` e `-AgeKeygen`. Para apresentar o fluxo em tela, prepare o JSON
com dados fictícios conforme a primeira seção, abra o inicializador e
mostre os modos local, local com destino externo e repetição. Use uma
pasta simulada até ter mídia aprovada. O ensaio comprova o funcionamento
técnico em ambiente fictício. A cópia, a desconexão e a ejeção com mídia
física, a recuperação em outro computador e a validação dos volumes
criptografados e do endpoint dedicado da ONG continuam pendentes.

O ensaio de 01/12/2026 passou no Windows com PowerShell 7.6.9, PostgreSQL
18.6 e age 1.3.2. O menu do inicializador recebeu a opção local por
entrada simulada no console. Foram verificados ACL, limpeza de resíduos,
trava de execução, SCRAM via pgpass com papel de leitura, cópia local e
externa com hashes iguais, sucesso parcial, falhas de destino, repetição
com o banco e o age configurados como indisponíveis e recusa de uma
cópia local adulterada. A restauração a partir do destino simulado
recuperou 40 registros e dois vínculos, com sequência e restrições iguais
às da origem. O ensaio usou uma pasta local para simular a mídia externa.

A revalidação das correções usou o mesmo ambiente com dados fictícios.
Foram testados o bloqueio do log depois do evento inicial, o bloqueio da
limpeza do dump descriptografado, a falha de publicação do recibo, a
recusa de gravação pelo PostgreSQL e a perda simulada da confirmação
depois de gravar. A conferência verificou os códigos de saída, os dados
recuperados, as cópias anteriores e a repetição da transferência com
recibo válido.
