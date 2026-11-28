# Protótipo de backup automático

O protótipo roda no Windows com PowerShell 7.4 ou superior, ferramentas de
linha de comando do PostgreSQL e `age` / `age-keygen`. A execução não depende
de JavaFX, não precisa de um serviço instalado e não envia arquivos externos.
Os testes usam somente um PostgreSQL descartável com dados fictícios.

## Arquitetura e ferramentas

| Etapa | Implementação |
| --- | --- |
| Geração e catálogo | Reutiliza `backup-postgresql.ps1`. O `pg_dump` produz uma cópia consistente em formato customizado. O script verifica o código de saída, o tamanho, o catálogo e o SHA-256 local. |
| Criptografia | `Criptografia.ps1` chama o binário oficial do `age` com destinatário X25519. O backup automático recebe somente a chave pública. A identidade privada fica reservada para recuperação. |
| Publicação | `ArmazenamentoLocal.ps1` copia somente a cifra para um arquivo parcial no destino, verifica seu SHA-256 e o renomeia para um nome novo. O SHA-256 devolvido é do arquivo cifrado. |
| Execução | `Execucao.ps1` usa uma pasta NTFS privada, trava por arquivo aberto exclusivamente e um log JSONL por execução. O cofre local tem trava própria para concorrência entre publicação e retenção. |
| Recuperação | `restaurar-backup-prototipo.ps1` descriptografa na área privada e chama `restaurar-postgresql-teste.ps1`. O destino deve ser descartável, vazio e nomeado `casa_restore_*`. A restauração ocorre em uma transação. |

O [pg_dump oficial](https://www.postgresql.org/docs/18/app-pgdump.html) e o
`pg_restore` já faziam parte do projeto. O catálogo legível permite reconhecer
o arquivo, mas só um ensaio de restauração comprova a recuperação.
O [age](https://github.com/FiloSottile/age) oferece binário portátil para
Windows, formato interoperável e licença BSD de três cláusulas. Sua separação
entre chave pública e identidade privada evita manter a chave de recuperação
no computador que faz o backup.

O [rclone](https://rclone.org/commands/rclone_copyto/) é uma opção futura de
transporte. Seus conectores incluem [Google Drive](https://rclone.org/drive/),
[OneDrive e bibliotecas SharePoint](https://rclone.org/onedrive/) e
[S3](https://rclone.org/s3/). A integração deve adaptar a operação de
publicação para receber apenas o arquivo cifrado, usar um nome novo, verificar
a cópia remota e proteger as credenciais do provedor. A semântica de
renomeação atômica do cofre local deve ser reavaliada em cada provedor.
Nenhum conector ou conta de nuvem foi configurado. As licenças das ferramentas
são separadas dos termos e custos dos serviços.

## Preparar o ambiente fictício

1. Use uma máquina Windows com PowerShell 7.4+, as ferramentas PostgreSQL de
   versão compatível com o servidor e os binários `age` e `age-keygen` de
   uma [versão oficial](https://github.com/FiloSottile/age/releases). Verifique
   o SHA-256 do pacote e use o `PATH` ou passe `-Age` com o caminho completo.
2. Prepare duas bases fictícias no PostgreSQL isolado: uma de origem e outra
   nova, vazia e exclusiva para o ensaio de restauração. Prepare um cofre
   local de teste dedicado a este conjunto de backups.
3. Escolha uma **nova subpasta NTFS** em um diretório confiável, fora do
   repositório e do cofre. O script cria a subpasta com acesso exclusivo para
   a conta Windows executora. Use essa mesma pasta nas execuções seguintes.
4. Use autenticação PostgreSQL própria do ambiente de teste. Quando exigida,
   configure um [arquivo de senhas do libpq](https://www.postgresql.org/docs/18/libpq-pgpass.html)
   fora do Git, com acesso restrito. O modo automático desativa prompts
   de senha. Use uma conta da base de origem com leitura suficiente e uma
   conta separada com acesso ao banco descartável de restauração.
5. Em uma pasta protegida **fora do Git**, gere a identidade. Guarde o
   arquivo privado no local de recuperação, separado da máquina que opera
   o backup. Só o resultado de `age-keygen -y` vai para a configuração
   do backup.

```powershell
age-keygen -o C:\CasaChavesFicticias\recuperacao.agekey
$publica = age-keygen -y C:\CasaChavesFicticias\recuperacao.agekey
```

## Backup, recuperação e retenção

Nos exemplos, as pastas pai e o cofre já existem. Use nomes e portas do
cluster descartável. A área privada e o cofre devem ser pastas distintas
que não estejam uma dentro da outra. Links, junções e caminhos UNC estão
fora do escopo do adaptador atual.

```powershell
$copia = ./scripts/backup-automatico-prototipo.ps1 -HostBanco 127.0.0.1 -Porta 55533 `
    -Banco casa_origem_ficticia -Usuario casa_teste `
    -AreaPrivada C:\CasaEnsaio\trabalho -DestinoLocal C:\CasaEnsaio\cofre `
    -Destinatario $publica

./scripts/restaurar-backup-prototipo.ps1 -HostBanco 127.0.0.1 -Porta 55533 `
    -Banco casa_restore_prototipo -Usuario casa_teste `
    -AreaPrivada C:\CasaEnsaio\trabalho -ArquivoCifrado $copia.Arquivo `
    -Identidade C:\CasaChavesFicticias\recuperacao.agekey -ConfirmarBancoDescartavel
```

Compare registros, sequência e restrições no banco restaurado. Para simular
a perda do computador original, leve a cópia cifrada, a identidade privada
mantida em outro local, a versão das ferramentas e as instruções a um
segundo ambiente isolado. O dump de uma base não leva papéis globais,
configurações do servidor, arquivos externos nem credenciais. O procedimento
de recuperação operacional precisa definir quem guarda os materiais e
quem consegue restaurar. Consulte também [backup e restauração](backup-restauracao.md).

O backup automático preserva as cópias anteriores. A retenção é uma operação
separada, que lista candidatas por padrão. Passe `-Aplicar` apenas após
verificar cópias recentes e aprovar a política. Reserve uma pasta por conjunto
de backups. O parâmetro determina quantos arquivos recentes manter.

```powershell
./scripts/reter-backups-prototipo.ps1 -DestinoLocal C:\CasaEnsaio\cofre -ManterUltimos 3
```

O número no exemplo é fictício. Para automatizar no futuro, configure o
[Agendador de Tarefas do Windows](https://learn.microsoft.com/windows/win32/taskschd/task-scheduler-start-page)
com o executável `pwsh.exe`, `-NoProfile -NonInteractive -File`, caminhos
absolutos, opções de conexão, cofre, área privada e chave pública. Use a
mesma conta executora nas repetições, consulte o código de saída e os
eventos JSONL e configure o intervalo e o limite de execução conforme a
política aprovada. Use uma tarefa de retenção separada apenas se for aprovada.

## Segurança e limites

- Logs registram ID, horário UTC, operação, etapa e estado. Saídas brutas
  das ferramentas não são copiadas para os logs. Uma execução encerrada à
  força pode deixar somente o evento de início.
- Dumps descriptografados ficam na área de trabalho protegida por ACL.
  A limpeza ocorre ao concluir ou falhar e é retomada no próximo uso da
  mesma área após interrupção. Se algum processo ainda estiver usando um
  arquivo, a rotina pode recusar a execução até o processo terminar.
  Exclusão comum não equivale a apagamento seguro. Para uso real, proteja
  também o volume de trabalho com criptografia de disco e cuide de
  snapshots, arquivos de paginação e privilégios administrativos.
- As travas coordenam processos locais que usam a mesma pasta de trabalho
  ou o mesmo cofre. Não cobrem outras máquinas nem programas que ignorem a
  trava. Mantenha controle de escrita no cofre e nos diretórios pai.
- O `age` protege a integridade da cifra, mas qualquer pessoa com a chave
  pública pode cifrar outro arquivo para o mesmo destinatário. Restaure
  apenas cópias de procedência confiável. O hash da publicação confirma que
  os bytes chegaram ao cofre, sem substituir autenticação do produtor.
- O protótipo usa uma identidade X25519 em arquivo local no momento da
  restauração. Guarde-a em local separado e protegido. Se a identidade for
  perdida, os backups antigos podem ficar irrecuperáveis. Ao trocar a chave,
  mantenha as identidades antigas elegíveis para as cópias retidas.
- Exclusividade e acesso direto ao PostgreSQL de teste continuam obrigatórios:
  a inspeção do destino e a restauração usam conexões diferentes. A cópia
  lógica não é recuperação ponto a ponto nem uma cópia do cluster inteiro.

## Reproduzir os testes

Escolha uma pasta nova fora do Git, uma porta local livre e instale ou indique
os binários oficiais de `age`. O ensaio cria um cluster que escuta somente
em loopback e para esse mesmo cluster ao terminar. A autenticação `trust`
é usada apenas nesse cluster com dados fictícios. As identidades de ensaio
são excluídas ao final.

```powershell
./scripts/testar-backup-prototipo.ps1 -PastaTeste C:\CasaEnsaio\teste-novo -Porta 55533
```

O teste cobre geração, cópia, comparação do hash, falha de conexão e
de geração, falha de publicação, identidade incorreta, corrupção da cifra,
interrupção, exclusão mútua, preservação de cópia anterior, recuperação,
retenção e limpeza. Confere os dados e vínculos fictícios e o valor da
sequência restaurada. Os logs e os arquivos cifrados restantes ficam na
pasta do ensaio.

Em 28/11/2026, o ensaio passou no Windows com PowerShell 7.6.9,
PostgreSQL 18.6 e age 1.3.2. Foram comparados os 400 registros fictícios,
dois vínculos, valor e estado da sequência e definições das restrições.
O cofre reteve somente a cópia cifrada ao final da retenção. Os logs
registraram três sucessos, sete falhas esperadas e uma execução encerrada
à força sem resultado final. O cluster foi desligado, e a inspeção final
não encontrou arquivos de identidade, dumps em claro ou arquivos parciais
na pasta do ensaio.

A ONG ainda precisa decidir arquitetura, provedor, conta institucional,
orçamento, frequência, retenção, custódia de chaves e responsáveis pela
recuperação. A recuperação em outro computador, a integração com o
Agendador e o armazenamento remoto permanecem por validar.
