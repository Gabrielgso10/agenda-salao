# Agenda do Salão

App Android para a dona do salão controlar agenda, clientes e recebimentos. Funciona sem internet; os dados ficam só no celular.

**Versão atual:** 0.10.3 (cópias de backup separadas por data, configurações no backup e reconexão sem planilha duplicada)

## O que já faz
- Cadastro de clientes com busca que ignora acentos e a pontuação do telefone; exclusão só para quem não tem pedidos.
- Importar clientes dos contatos do celular: a pessoa escolhe quem entra ou importa todos de uma vez, quem já está cadastrada aparece marcada e números sem DDD recebem o DDD indicado. O app só lê os contatos, e a permissão é pedida no primeiro uso.
- Foto da cliente vinda do contato do celular, inclusive para quem já estava cadastrada, ou escolhida na galeria. O WhatsApp não permite que outros apps leiam a foto de perfil. As fotos não vão para a planilha de backup.
- Agenda por dia, com calendário para ir direto a qualquer data ao tocar no dia do cabeçalho e um ponto nos dias com atendimento, e com bloqueio de horários que se sobrepõem levando em conta a duração do atendimento.
- Tocar num horário livre da Agenda abre o agendamento já com o dia e a hora, e a cliente nova pode ser cadastrada ali mesmo.
- Observações na cliente e no atendimento, à vista ao abrir o pedido.
- Catálogo de serviços (aba Serviços) com duração e preço, que preenche o agendamento automaticamente.
- Editar agendamento (serviço, dia, horário, duração, valor) e cancelar mantendo o histórico.
- Editar clientes.
- Configurações: 8 temas de cores em versão escura, clara ou igual ao celular; avisos; textos do WhatsApp; tempo de bloqueio.
- Lembrete no celular antes de cada atendimento, 30 minutos por padrão (sem o nome da cliente na tela bloqueada); recriado após reiniciar o celular. Tocar nele abre o atendimento. O Android recebe só os avisos dos próximos 14 dias, renovados todo dia.
- Botão que abre o WhatsApp com a mensagem de confirmação pronta para a cliente.
- Pagamentos parciais (Pix, dinheiro, débito, crédito, outros) com controle de saldo e a data em que o dinheiro entrou, para lançar depois o que foi recebido em outro dia.
- Pedido com pagamento não pode ser excluído; o histórico financeiro fica protegido.
- Financeiro por mês: recebido, atendimentos, valor dos atendimentos, ticket médio, por forma de pagamento.
- Gráficos de recebido por dia e dos últimos 6 meses; fechamento do mês para compartilhar.
- Parcelamento do saldo com vencimentos mensais; pagamentos quitam as parcelas em ordem.
- Lista de cobranças atrasadas, aviso diário (às 9h por padrão) e mensagem de cobrança pronta no WhatsApp.
- Bloqueio do app com a digital, rosto ou senha do próprio celular. Pede de novo depois de 1 minuto fora do app, ou de 5 ou 15, como escolhido em Configurações.
- Aviso na Agenda e por notificação quando o backup está parado, e a folha **Está tudo funcionando?** em Configurações.
- Dados fora do backup automático do Android; o backup oficial é a planilha Google.
- Backup numa planilha Google (login com a conta Google, escopo `drive.file`: o app só vê a planilha que criou), manual ou automático diário, e restauração "tudo ou nada", com prévia do que será trazido antes de confirmar.
- Cópias por data: cada envio também guarda uma cópia separada do dia no Google Drive, numa planilha nova só com os dados do app. Ficam os últimos 7 dias com envio e a última cópia de cada um dos 12 meses mais recentes; as que passam disso vão para a lixeira do Drive. Cópia renomeada nunca é apagada pelo app.
- Configurações incluídas no backup, com a escolha de trazê-las ou não ao restaurar.
- Envio grande vai em partes para abas provisórias, e a planilha só é trocada quando todas chegaram.

## Configuração do Google (uma vez)
O login usa um cliente OAuth do tipo **Android** no Google Cloud, ligado ao pacote `br.com.salao.agenda` e ao SHA-1 da chave de assinatura do release. Nenhum segredo fica no app. Passos:
1. Criar um projeto em console.cloud.google.com e ativar a **Google Sheets API** e a **Google Drive API**.
2. Em *Google Auth Platform*: preencher o Branding (nome do app, e-mail de suporte), público **Externo**, e publicar o app (o escopo `drive.file` não exige verificação).
3. Em *Clients*: criar um cliente **Android** com o pacote acima e o SHA-1 do release.

## Estrutura do código
```
app/src/main/java/br/com/salao/agenda/
  backup/     planilha Google: formato das abas, cliente HTTP do Sheets, login e backup diário
  contatos/   leitura dos contatos do celular para importar clientes
  data/       entidades, DAO, banco Room, migrações e SalaoRepository (regras de negócio)
  domain/     dinheiro (centavos), horários e erros de regra de negócio
  fotos/      leitura, corte e cópia das fotos das clientes
  lembretes/  alarmes e notificações dos atendimentos
  security/   bloqueio por digital/PIN
  preferencias/ escolhas de Configurações, só neste celular (fora do banco; vão para o backup)
  ui/         telas em Jetpack Compose (agenda, financeiro, clientes, tema, componentes)
app/schemas/  esquemas exportados do banco, usados nos testes de migração
```

## Compilar
Requisitos: JDK 17+ e Android SDK 35 (o Android Studio instala tudo).

```
./gradlew testDebugUnitTest   # testes
./gradlew lintDebug           # análise estática
./gradlew assembleDebug       # APK de teste
./gradlew assembleRelease     # APK final, assinado se houver keystore.properties
```

### Assinatura
O APK final precisa ser sempre assinado com a **mesma chave**, senão o Android não aceita atualizar o app e seria preciso desinstalar (apagando os dados). A chave **não fica no repositório**. Coloque `keystore.properties` na raiz do projeto, ou aponte a variável `AGENDA_KEYSTORE_PROPS` para ele:

```
storeFile=/caminho/agenda-salao.jks
storePassword=...
keyAlias=agenda-salao
keyPassword=...
```

## Regras para mudar o banco
Toda alteração nas entidades sobe a `version` em `SalaoDatabase`, ganha uma `Migration` em `Migracoes.kt` e um teste em `MigracoesTest`. Nunca usar migração destrutiva.

### Restaurar em outro celular

Em Backup na planilha Google, antes de fazer um novo envio, toque em **Restaurar backup existente**.
Cole o link copiado no Google Drive ou o ID da planilha criada pelo app. Confirme a substituição
dos dados locais e autorize a mesma conta Google que criou a planilha. O link não concede acesso.
A conexão é salva após a importação. A restauração não envia dados nem liga o backup diário.
Para voltar a um dia específico, toque em **Procurar cópias por data** (ou **Ver cópias por data**, com a planilha conectada), sem precisar de link. Uma cópia por data nunca vira o destino dos próximos envios.
Para trocar a planilha conectada, desconecte a atual primeiro.
Ao reconectar, escolha **Retomar planilha anterior** para substituir a cópia pelos dados do celular ou **Criar nova planilha** para manter a anterior intacta. O envio diário fica desligado até você ativá-lo. O app verifica a propriedade no Drive antes de escrever, inclusive nos vínculos antigos. Acesso de edição por compartilhamento não basta. É necessário habilitar a API do Drive também em projetos existentes, mantendo o escopo drive.file.
Antes de criar, o app consulta o identificador da conta no Drive. Se o primeiro envio falhar depois da criação, use **Tentar envio pendente** para reutilizar o arquivo. Para voltar à cópia anterior, desconecte o arquivo pendente. Se a criação ficar sem confirmação, confira o Drive antes de tentar criar novamente.

Consulte o [checklist de instalação, validação e recuperação](docs/entrega-android.md).
